package dev.alllexey.itmowidgets.feature.booking.data

import dev.alllexey.itmoapi.core.MyItmoException
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.booking.CancelBookingResult
import dev.alllexey.itmoapi.myitmo.booking.CreateBookingResult
import dev.alllexey.itmoapi.myitmo.booking.NewRoomBooking
import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingGateway
import dev.alllexey.itmowidgets.core.booking.RoomBookingPhone
import dev.alllexey.itmowidgets.core.booking.RoomBookingRefusal
import dev.alllexey.itmowidgets.core.booking.RoomBookingRequest
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.asAppError
import dev.alllexey.itmowidgets.core.network.toMyItmoAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.schedule.ScheduleWidgetRefreshRequester
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.booking.data.demo.DemoRoomBookings
import dev.alllexey.itmowidgets.feature.booking.domain.BookingStatus
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBooking
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.toInstant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * One instance per process (the `bookingModule` single): the campus map's booking writes through MyItmoApi
 * (`booking.createBooking`, `cancelBooking`, `getUserStatus`), over the bookings of [repository]. Nothing is retried:
 * a booking whose answer is lost is looked for in `bookings/my` instead. After a write the bookings are read again at
 * once and after [followUp] in [scope], which outlives the screen, since MyITMO often answers the first read with the
 * state from before the write; after each read [changes] ticks and the schedule widgets, which show the own bookings
 * as rows, are asked for a new snapshot through [widgets].
 *
 * The demo refuses every write with [AppError.DemoUnavailable] and sends nothing. The phone is never logged or stored
 * here: it goes from the form to MyITMO.
 */
class RoomBookingGatewayImpl internal constructor(
    private val client: MyItmoClient,
    private val demo: DemoMode,
    private val repository: RoomBookingRepositoryImpl,
    private val time: AcademicTimeProvider,
    private val dispatchers: AppDispatchers,
    private val scope: CoroutineScope,
    private val followUp: Duration,
    private val widgets: ScheduleWidgetRefreshRequester = ScheduleWidgetRefreshRequester {},
) : RoomBookingGateway {

    constructor(
        client: MyItmoClient,
        demo: DemoMode,
        repository: RoomBookingRepositoryImpl,
        time: AcademicTimeProvider,
        dispatchers: AppDispatchers,
        scope: CoroutineScope,
        widgets: ScheduleWidgetRefreshRequester,
    ) : this(client, demo, repository, time, dispatchers, scope, FOLLOW_UP_DELAY, widgets)

    private val ticks = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    override val changes: SharedFlow<Unit> = ticks.asSharedFlow()

    override fun observeOwn(): Flow<List<OwnRoomBooking>> = repository.observe().map { answer ->
        answer?.bookings.orEmpty().filter { it.isOwn }.map { it.toOwn() }
    }

    override suspend fun refreshOwn(): AppResult<Unit> = when (val result = repository.refresh()) {
        is AppResult.Success -> AppResult.Success(Unit)
        is AppResult.Failure -> result
    }

    override suspend fun contactPhone(): AppResult<String?> {
        if (demo.isActive()) return AppResult.Success(DemoRoomBookings.PHONE)
        return appResultOf({ it.toMyItmoAppError() }) {
            withContext(dispatchers.io) { client.booking.getUserStatus()?.phoneNumber?.let(RoomBookingPhone::format) }
        }
    }

    override suspend fun book(request: RoomBookingRequest): RoomBookingWrite {
        if (demo.isActive()) return RoomBookingWrite.Failed(AppError.DemoUnavailable)
        val answer = try {
            withContext(dispatchers.io) {
                if (repository.acceptsCoBookers(request.coBookers)) client.booking.createBooking(request.toNewRoomBooking()) else null
            } ?: return RoomBookingWrite.Failed(AppError.Forbidden)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            return when (val outcome = failure.outcome()) {
                Outcome.Uncertain -> check(request)
                is Outcome.Write -> outcome.write
            }
        }
        return when (answer) {
            is CreateBookingResult.Created -> {
                afterWrite()
                RoomBookingWrite.Booked(answer.bookingId, answer.statusId)
            }
            CreateBookingResult.TooLate -> RoomBookingWrite.Refused(RoomBookingRefusal.TooLate)
            CreateBookingResult.TooEarly -> RoomBookingWrite.Refused(RoomBookingRefusal.TooEarly)
        }
    }

    override suspend fun check(request: RoomBookingRequest): RoomBookingWrite {
        if (demo.isActive()) return RoomBookingWrite.Failed(AppError.DemoUnavailable)
        val answer = repository.refresh()
        val found = (answer as? AppResult.Success)?.value?.bookings?.firstOrNull { it.matches(request) }
            ?: return RoomBookingWrite.Unconfirmed
        afterWrite(readNow = false)
        return RoomBookingWrite.Booked(found.id, found.status.id ?: OwnRoomBooking.SENT)
    }

    override suspend fun cancel(bookingId: Long): RoomBookingWrite {
        if (demo.isActive()) return RoomBookingWrite.Failed(AppError.DemoUnavailable)
        try {
            when (withContext(dispatchers.io) { client.booking.cancelBooking(bookingId) }) {
                CancelBookingResult.Cancelled, CancelBookingResult.AlreadyCancelled -> Unit
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            return when (val outcome = failure.outcome()) {
                is Outcome.Write -> outcome.write
                // A lost answer: the booking is cancelled when `bookings/my` says so; asking again is safe.
                Outcome.Uncertain -> {
                    val answer = repository.refresh()
                    val cancelled = (answer as? AppResult.Success)?.value?.bookings
                        ?.any { it.id == bookingId && it.status == BookingStatus.CANCELLED } == true
                    if (cancelled) {
                        afterWrite(readNow = false)
                        RoomBookingWrite.Cancelled
                    } else {
                        RoomBookingWrite.Failed(failure.toMyItmoAppError())
                    }
                }
            }
        }
        afterWrite()
        return RoomBookingWrite.Cancelled
    }

    /** Reads the bookings now (unless [readNow] is false: just read) and once more after [followUp], ticking after each. */
    private suspend fun afterWrite(readNow: Boolean = true) {
        if (readNow) repository.refresh()
        ticks.tryEmit(Unit)
        widgets.refreshScheduleWidgets()
        scope.launch {
            delay(followUp)
            repository.refresh()
            ticks.tryEmit(Unit)
            widgets.refreshScheduleWidgets()
        }
    }

    /** An own active booking of the request's room from its start to its end. */
    private fun RoomBooking.matches(request: RoomBookingRequest): Boolean =
        isOwn && room.id == request.roomId && status.isActive &&
            start == request.start.toInstant(time.timeZone) && end == request.end.toInstant(time.timeZone)

    /**
     * What a failed write means. MyITMO's own words (an error with a message) are a refusal; a rejected session or
     * access and a 4xx are failures that changed nothing; anything else (no connection, a timeout, a server error, an
     * answer that cannot be read) may have reached MyITMO, so the outcome is uncertain.
     */
    private fun Exception.outcome(): Outcome {
        val error = toMyItmoAppError()
        if (error == AppError.Unauthorized || error == AppError.Forbidden) return Outcome.Write(RoomBookingWrite.Failed(error))
        val myItmo = myItmoCause()
        val said = (myItmo as? MyItmoException.Api)?.serverMessage?.trim()?.takeIf { it.isNotEmpty() }
        if (said != null) return Outcome.Write(RoomBookingWrite.Refused(RoomBookingRefusal.Said(said)))
        val status = when (myItmo) {
            is MyItmoException.Http -> myItmo.status
            is MyItmoException.Api -> myItmo.status
            else -> null
        }
        if (status != null && status in CLIENT_ERRORS) return Outcome.Write(RoomBookingWrite.Failed(myItmo!!.asAppError()))
        return Outcome.Uncertain
    }

    private fun Throwable.myItmoCause(): MyItmoException? {
        val seen = mutableSetOf<Throwable>()
        var current: Throwable? = this
        while (current != null && seen.add(current)) {
            if (current is MyItmoException) return current
            current = current.cause
        }
        return null
    }

    private sealed interface Outcome {
        data object Uncertain : Outcome

        class Write(val write: RoomBookingWrite) : Outcome
    }

    private companion object {
        /** MyITMO often answers the first read after a write with the state from before it. */
        val FOLLOW_UP_DELAY: Duration = 1.seconds
        val CLIENT_ERRORS = 400..499
    }
}

/** The request as MyItmoApi sends it: only the selected ISU numbers, no names, comment or equipment. */
internal fun RoomBookingRequest.toNewRoomBooking() = NewRoomBooking(
    roomId = roomId,
    name = title,
    participants = participants,
    contactPhone = phone,
    coBookers = coBookers,
    start = start,
    end = end,
)

internal fun RoomBooking.toOwn() = OwnRoomBooking(
    id = id,
    roomId = room.id,
    start = start,
    end = end,
    statusId = status.id ?: 0,
    title = eventName,
    roomName = room.name,
    roomNumber = room.number,
    building = room.building,
    address = room.address,
)
