package dev.alllexey.itmowidgets.feature.booking.domain

import kotlin.time.Instant

/**
 * One of the student's room bookings in my.itmo: one the student made ([organizer] null) or one where another student
 * added them as a co-booker ([organizer] that student's name). [start] and [end] are as my.itmo keeps them: the server
 * does not check them, so [end] may be before [start] ([hasValidEnd]). [coBookers] are the other co-bookers' names,
 * the student's own left out. Nothing else of the answer is kept: no phones, ISU numbers or room passwords.
 */
data class RoomBooking(
    val id: Long,
    val room: BookedRoom,
    val start: Instant,
    val end: Instant,
    val status: BookingStatus,
    /** my.itmo's own name of the status, for a status the app does not know. */
    val statusName: String,
    /** The event name the booking was made for; empty when none was given. */
    val eventName: String,
    val participants: Int,
    val organizer: String?,
    val coBookers: List<String>,
) {
    /** The student made it; otherwise they are a co-booker of [organizer]'s booking. */
    val isOwn: Boolean get() = organizer == null

    /** The end is after the start; when it is not, the booking is taken to last no time from its start. */
    val hasValidEnd: Boolean get() = end > start

    /** When the booking is over: its [end], or its [start] when the end is not after it. */
    val effectiveEnd: Instant get() = if (hasValidEnd) end else start
}

/**
 * The booked room: its name (a coworking, a meeting room, a seat), its number and where it is; [id] is MyITMO's
 * `room_id` (the plan's `isu:room_id`), 0 in an answer stored before it was kept.
 */
data class BookedRoom(val name: String, val number: String, val building: String, val address: String, val id: Long = 0)

/**
 * The status of a booking by my.itmo's ids (MyItmoApi `BookingStatus`). [isActive] ones may still take place: the
 * statuses in which my.itmo lets the owner cancel (1, 2, 4, 5, 6); [REJECTED], [CANCELLED] and [DONE] are over.
 * [UNKNOWN] is an id the app does not know yet; it counts as active, so a booking is never hidden for it.
 */
enum class BookingStatus(val id: Int?, val isActive: Boolean) {
    AGREED(1, true),
    SENT(2, true),
    REJECTED(3, false),
    DRAFT(4, true),
    NEEDS_EDITING(5, true),
    UNDER_REVIEW(6, true),
    CANCELLED(7, false),
    DONE(8, false),
    UNKNOWN(null, true),
    ;

    companion object {
        fun of(id: Int): BookingStatus = entries.firstOrNull { it.id == id } ?: UNKNOWN
    }
}
