package dev.alllexey.itmowidgets.feature.map.data.booking

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.booking.BookingRoom
import dev.alllexey.itmoapi.myitmo.booking.BookingRoomCategory
import dev.alllexey.itmoapi.myitmo.booking.BookingRoomGroup
import dev.alllexey.itmoapi.myitmo.booking.RoomOccupancy
import dev.alllexey.itmowidgets.core.booking.RoomBookingGateway
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.toMyItmoAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.map.data.demo.DemoRoomAvailability
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.booking.RoomAvailabilityRepository
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/**
 * One instance per process (the `campusMapModule` single). MyITMO's booking service through MyItmoApi
 * (`itmo.booking`), its reads retried on a server error ([retryingRead]); the demo answers from
 * [DemoRoomAvailability] and sends nothing.
 *
 * The catalog of bookable rooms (groups -> categories -> `roomsInCategory`) holds no one's data: it is kept in memory
 * for the process, a part that failed is asked again on the next call; a session change forgets it, since what the
 * service offers may depend on the account. The occupancy (`roomBookings`) names the
 * people who booked: it is read anew on every call and turned into [BusyInterval]s at once, keeping only the bookings
 * that take the time ([BookableRoom.takenBy]); which of them are the student's own is told by [gateway]'s own
 * bookings, matched by booking id. Names, ISU numbers, event names and booking ids are dropped here, never logged,
 * stored or passed on.
 */
class RoomAvailabilityRepositoryImpl(
    private val client: MyItmoClient,
    private val demo: DemoMode,
    private val time: AcademicTimeProvider,
    private val dispatchers: AppDispatchers,
    private val gateway: RoomBookingGateway,
) : RoomAvailabilityRepository, SessionDataCleaner {

    private val lock = Mutex()
    private var groups: List<BookingRoomGroup>? = null
    private val categoriesOfGroup = LinkedHashMap<Long, List<BookingRoomCategory>>()
    private val roomsOfCategory = HashMap<Long, List<BookableRoom>>()

    /** The demo's rooms the map has asked about, for the booking form, which knows a room by its id only. */
    private val demoRooms = HashMap<Long, BookableRoom>()

    override suspend fun bookable(rooms: List<MapRoom>): AppResult<Map<Long, BookableRoom>> {
        if (demo.isActive()) {
            return AppResult.Success(DemoRoomAvailability.bookable(rooms).also { lock.withLock { demoRooms.putAll(it) } })
        }
        val ids = rooms.mapNotNullTo(HashSet()) { it.isuRoomId }
        if (ids.isEmpty()) return AppResult.Success(emptyMap())
        return appResultOf({ it.toMyItmoAppError() }) {
            withContext(dispatchers.io) { catalog() }.filterKeys { it in ids }
        }
    }

    override suspend fun room(isuRoomId: Long): AppResult<BookableRoom?> {
        if (demo.isActive()) return AppResult.Success(lock.withLock { demoRooms[isuRoomId] })
        return appResultOf({ it.toMyItmoAppError() }) { withContext(dispatchers.io) { catalog()[isuRoomId] } }
    }

    override suspend fun busy(room: BookableRoom, date: LocalDate): AppResult<List<BusyInterval>> {
        if (demo.isActive()) return AppResult.Success(DemoRoomAvailability.busy(room, date, time.timeZone))
        return appResultOf({ if (it is RoomNotInAnswer) AppError.NotFound else it.toMyItmoAppError() }) {
            withContext(dispatchers.io) {
                val occupancy = retryingRead { client.booking.getRoomBookings(room.categoryId, date, OCCUPYING_STATUSES) }
                val slots = occupancy.firstOrNull { it.roomId == room.isuRoomId } ?: throw RoomNotInAnswer()
                // Only a room that takes competing requests needs to know which bookings are own.
                val own = if (room.competingRequests) gateway.observeOwn().first().mapTo(HashSet()) { it.id } else emptySet()
                slots.busy(room, own)
            }
        }
    }

    override suspend fun clearSessionData() = lock.withLock {
        groups = null
        categoriesOfGroup.clear()
        roomsOfCategory.clear()
        demoRooms.clear()
    }

    /**
     * Every bookable room by its ISU id, the first category listing it winning. A group or a category that still
     * fails after the retries is left out and asked again next time; with nothing loaded at all the failure is thrown.
     */
    private suspend fun catalog(): Map<Long, BookableRoom> = lock.withLock {
        val known = groups ?: retryingRead { client.booking.getRoomGroups() }.also { groups = it }
        val groupIds = known.map { it.groupId }
        var failure: Exception? = null
        coroutineScope {
            val gate = Semaphore(PARALLEL_READS)
            groupIds.filter { it !in categoriesOfGroup }
                .map { id -> async { id to attempt(gate) { client.booking.getRoomCategories(id) } } }
                .awaitAll()
                .forEach { (id, result) ->
                    result.fold({ categoriesOfGroup[id] = it }, { failure = failure ?: it })
                }
            categories().filter { (category, _) -> category.categoryId !in roomsOfCategory }
                .map { (category, groupId) -> async { Triple(category, groupId, attempt(gate) { client.booking.getRoomsInCategory(category.categoryId) }) } }
                .awaitAll()
                .forEach { (category, groupId, result) ->
                    val group = known.firstOrNull { it.groupId == groupId }
                    result.fold(
                        { rooms -> roomsOfCategory[category.categoryId] = rooms.mapNotNull { it.toBookable(category, group) } },
                        { failure = failure ?: it },
                    )
                }
        }
        val index = LinkedHashMap<Long, BookableRoom>()
        categories().forEach { (category, _) -> roomsOfCategory[category.categoryId].orEmpty().forEach { index.getOrPut(it.isuRoomId) { it } } }
        if (index.isEmpty()) failure?.let { throw it }
        index
    }

    /** Every category with the group that lists it first. */
    private fun categories(): List<Pair<BookingRoomCategory, Long>> =
        categoriesOfGroup.flatMap { (groupId, categories) -> categories.map { it to groupId } }.distinctBy { it.first.categoryId }

    /** [block] through [retryingRead] under [gate], its failure kept as a value; cancellation still cancels. */
    private suspend fun <T> attempt(gate: Semaphore, block: suspend () -> T): Outcome<T> = try {
        Outcome.Done(gate.withPermit { retryingRead { block() } })
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (failure: Exception) {
        Outcome.Failed(failure)
    }

    private sealed interface Outcome<out T> {
        class Done<T>(val value: T) : Outcome<T>
        class Failed(val error: Exception) : Outcome<Nothing>

        fun fold(done: (T) -> Unit, failed: (Exception) -> Unit) = when (this) {
            is Done -> done(value)
            is Failed -> failed(error)
        }
    }

    /** The booking service listed every room of the category but this one. */
    private class RoomNotInAnswer : Exception("The room is not in the occupancy answer")

    private companion object {
        /** The statuses that occupy a room, as my.itmo.ru asks for them: approved, sent, needs editing, under review, done. */
        val OCCUPYING_STATUSES = listOf(1, 2, 5, 6, 8)
        const val PARALLEL_READS = 4
    }
}

/**
 * The bookable room with the horizon that applies: the later first day and the earlier last day of [category]'s and
 * the room's own (which of them the server applies is unknown); [group]'s `can_book_unconfirmed` is
 * [BookableRoom.competingRequests] (false for an unknown group: everything busy takes the time). Null without a room id.
 */
internal fun BookingRoom.toBookable(category: BookingRoomCategory, group: BookingRoomGroup?): BookableRoom? {
    if (roomId <= 0) return null
    return BookableRoom(
        isuRoomId = roomId,
        categoryId = category.categoryId,
        minDays = listOfNotNull(category.minDays, minBookingDays).maxOrNull()?.coerceAtLeast(0) ?: 0,
        maxDays = listOfNotNull(category.maxDays, maxBookingDays).minOrNull(),
        groupId = group?.groupId ?: 0,
        competingRequests = group?.canBookUnconfirmed == true,
        minCapacity = minCapacity?.takeIf { it > 0 },
        maxCapacity = maxCapacity?.takeIf { it > 0 },
    )
}

/**
 * Only the times of the bookings that take [room]'s time ([BookableRoom.takenBy]; [own] are the student's booking ids):
 * who booked, what for and the booking ids are dropped here.
 */
internal fun RoomOccupancy.busy(room: BookableRoom, own: Set<Long>): List<BusyInterval> = bookings
    .filter { room.takenBy(it.status?.statusId, it.bookingId in own) }
    .map { BusyInterval(it.start, it.end) }
    .filter { it.end > it.start }
