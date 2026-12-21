package dev.alllexey.itmowidgets.feature.booking.data

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.toMyItmoAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.booking.data.demo.DemoRoomBookings
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingRepository
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingsAnswer
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One instance per process (the `bookingModule` single): the student's room bookings through MyItmoApi's
 * `booking.getMyBookings()`, the last successful answer in [store] with its time, so the screen and Профиль read it
 * offline. The demo answers from [DemoRoomBookings] around the academic day of [time] and sends nothing. Sign-out
 * removes the file; an answer that lands after it is dropped. Nothing here is logged: the bookings carry other
 * students' names.
 */
@OptIn(ExperimentalAtomicApi::class)
class RoomBookingRepositoryImpl internal constructor(
    private val client: MyItmoClient,
    private val demo: DemoMode,
    private val store: RoomBookingFileStore,
    private val currentUser: CurrentUserProvider,
    private val clock: Clock,
    private val time: AcademicTimeProvider,
    private val dispatchers: AppDispatchers,
) : RoomBookingRepository, SessionDataCleaner {

    private val state = MutableStateFlow<Loaded?>(null)
    private val lock = Mutex()
    private val generation = AtomicLong(0L)

    /** Recheck the organizer at the write boundary: MyITMO accepts an owner among their own co-bookers. */
    internal suspend fun acceptsCoBookers(isus: List<Long>): Boolean {
        if (isus.isEmpty()) return true
        val owner = currentUser.getCurrentUser()?.isu?.takeIf { it > 0 }?.toLong() ?: return false
        return isus.all { it > 0 && it != owner }
    }

    override fun observe(): Flow<RoomBookingsAnswer?> = state
        .onStart { loaded() }
        .filterNotNull()
        .map { it.answer }

    override suspend fun refresh(): AppResult<RoomBookingsAnswer> {
        if (demo.isActive()) {
            return AppResult.Success(DemoRoomBookings.answer(time.now(), time.timeZone).also { state.value = Loaded(it) })
        }
        loaded()
        val started = generation.load()
        val fetchedAt = clock.now()
        val result = appResultOf({ it.toMyItmoAppError() }) {
            withContext(dispatchers.io) {
                val isu = currentUser.getCurrentUser()?.isu
                StoredRoomBookings(
                    owner = isu,
                    fetchedAt = fetchedAt.toEpochMilliseconds(),
                    bookings = client.booking.getMyBookings().bookings.map { it.toStored(isu) },
                )
            }
        }
        return when (result) {
            is AppResult.Failure -> result
            is AppResult.Success -> lock.withLock {
                // Signed out while the answer was on its way: nothing of it stays.
                if (generation.load() != started) return@withLock AppResult.Success(result.value.toAnswer())
                val written = appResultOf({ AppError.Unknown(it) }) { withContext(dispatchers.io) { store.write(result.value) } }
                if (written is AppResult.Failure) return@withLock written
                val answer = result.value.toAnswer()
                state.value = Loaded(answer)
                AppResult.Success(answer)
            }
        }
    }

    override suspend fun clearSessionData() = lock.withLock {
        generation.addAndFetch(1L)
        withContext(dispatchers.io) { store.clear() }
        state.value = Loaded(null)
    }

    /** The stored answer once per process; a corrupt file or another account's file is removed. */
    private suspend fun loaded() {
        if (state.value != null) return
        lock.withLock {
            if (state.value != null) return
            val owner = currentUser.getCurrentUser()?.isu
            val stored = withContext(dispatchers.io) {
                val read = try {
                    store.read()
                } catch (_: Exception) {
                    store.clear()
                    null
                }
                if (read?.owner != null && read.owner != owner) {
                    store.clear()
                    null
                } else {
                    read
                }
            }
            state.value = Loaded(stored?.toAnswer())
        }
    }

    /** The answer in memory: [answer] null before the first successful one. */
    private class Loaded(val answer: RoomBookingsAnswer?)
}
