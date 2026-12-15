package dev.alllexey.itmowidgets.core.testing

import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingGateway
import dev.alllexey.itmowidgets.core.booking.RoomBookingRequest
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.result.AppResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A [RoomBookingGateway] that writes nothing: it records every call and answers with [bookAnswer], [checkAnswer] and
 * [cancelAnswer]; [hold] keeps a write waiting until completed. A write that succeeds emits a [changes] tick.
 */
class FakeRoomBookingGateway(
    var phone: String? = "+7 (900) 000-00-00",
    var bookAnswer: RoomBookingWrite = RoomBookingWrite.Booked(1, OwnRoomBooking.AGREED),
    var checkAnswer: RoomBookingWrite = RoomBookingWrite.Unconfirmed,
    var cancelAnswer: RoomBookingWrite = RoomBookingWrite.Cancelled,
) : RoomBookingGateway {
    val own = MutableStateFlow<List<OwnRoomBooking>>(emptyList())
    val booked = mutableListOf<RoomBookingRequest>()
    val checked = mutableListOf<RoomBookingRequest>()
    val cancelled = mutableListOf<Long>()
    var ownRefreshes = 0
    var hold: CompletableDeferred<Unit>? = null
    private val ticks = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    override fun observeOwn(): Flow<List<OwnRoomBooking>> = own

    override suspend fun refreshOwn(): AppResult<Unit> {
        ownRefreshes++
        return AppResult.Success(Unit)
    }

    override suspend fun contactPhone(): AppResult<String?> = AppResult.Success(phone)

    override suspend fun book(request: RoomBookingRequest): RoomBookingWrite {
        booked += request
        hold?.await()
        return bookAnswer.also { if (it is RoomBookingWrite.Booked) ticks.tryEmit(Unit) }
    }

    override suspend fun check(request: RoomBookingRequest): RoomBookingWrite {
        checked += request
        return checkAnswer
    }

    override suspend fun cancel(bookingId: Long): RoomBookingWrite {
        cancelled += bookingId
        hold?.await()
        return cancelAnswer.also { if (it == RoomBookingWrite.Cancelled) ticks.tryEmit(Unit) }
    }

    override val changes: Flow<Unit> = ticks

    /** A tick as a write elsewhere sends it. */
    fun change() {
        ticks.tryEmit(Unit)
    }
}
