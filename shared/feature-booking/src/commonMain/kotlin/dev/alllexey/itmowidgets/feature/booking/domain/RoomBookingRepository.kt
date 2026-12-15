package dev.alllexey.itmowidgets.feature.booking.domain

import dev.alllexey.itmowidgets.core.result.AppResult
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * The last successful answer from my.itmo and when it came: [bookings] are every booking the student made or
 * co-books, of every status, cancelled and past ones included, in no particular order.
 */
data class RoomBookingsAnswer(val bookings: List<RoomBooking>, val fetchedAt: Instant) {
    /** Something to show: at least one booking. */
    val hasAnything: Boolean get() = bookings.isNotEmpty()
}

/**
 * The student's room bookings from my.itmo. [observe] is the last successful answer kept on the device (null before
 * the first one), so the screen and Профиль read it offline; [refresh] asks my.itmo again and keeps the answer.
 * Read-only: booking and cancelling come with the campus map.
 */
interface RoomBookingRepository {
    fun observe(): Flow<RoomBookingsAnswer?>

    suspend fun refresh(): AppResult<RoomBookingsAnswer>
}
