package dev.alllexey.itmowidgets.feature.booking.domain

import kotlin.time.Instant

/**
 * The student's bookings in the two groups the screen shows (docs/features/booking.md#order). [upcoming]: an active
 * status ([BookingStatus.isActive]) and not over yet (its [RoomBooking.effectiveEnd] after [now]), the nearest first,
 * so one going on right now leads. [past]: everything else, over or no longer active (rejected, cancelled, done), the
 * latest first. my.itmo's own order is not relied on: it is not newest first. Ties keep the higher booking id first in
 * [past] and the lower in [upcoming], so the order never depends on the answer's.
 */
data class RoomBookingAgenda(val upcoming: List<RoomBooking>, val past: List<RoomBooking>) {

    /** The nearest booking that is not over, or null. */
    val next: RoomBooking? get() = upcoming.firstOrNull()

    companion object {
        fun of(bookings: List<RoomBooking>, now: Instant): RoomBookingAgenda {
            val (upcoming, past) = bookings.partition { it.status.isActive && it.effectiveEnd > now }
            return RoomBookingAgenda(
                upcoming = upcoming.sortedWith(compareBy<RoomBooking> { it.start }.thenBy { it.id }),
                past = past.sortedWith(compareByDescending<RoomBooking> { it.start }.thenByDescending { it.id }),
            )
        }
    }
}
