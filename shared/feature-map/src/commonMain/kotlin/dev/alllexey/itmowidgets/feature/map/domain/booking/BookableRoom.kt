package dev.alllexey.itmowidgets.feature.map.domain.booking

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * A plan room that MyITMO's booking service offers: [isuRoomId] is the booking `room_id` (the plan's `isu:room_id`),
 * [categoryId] the category whose occupancy holds it. [minDays] and [maxDays] are the booking horizon in days from
 * today (Moscow), the narrower of the category's and the room's own; [maxDays] is exclusive (7: today + 6 is the last
 * bookable day, checked live on 2026-12-14) and null when neither sets it. [groupId] is the room group (0 when
 * unknown). [competingRequests] is the group's `can_book_unconfirmed`: in such a room someone else's booking that is not
 * agreed does not take the time, so another person may still ask for it and staff choose ([takenBy]); it says nothing
 * about approval, which every booking goes through. [minCapacity] and [maxCapacity] bound the number of participants,
 * null when the room sets no bound.
 */
data class BookableRoom(
    val isuRoomId: Long,
    val categoryId: Long,
    val minDays: Int = 0,
    val maxDays: Int? = null,
    val groupId: Long = 0,
    val competingRequests: Boolean = false,
    val minCapacity: Int? = null,
    val maxCapacity: Int? = null,
) {
    /** The app offers its own form for it ([BookingScope]); otherwise it is booked on my.itmo.ru. */
    val formOffered: Boolean get() = BookingScope.offersForm(this)

    /**
     * Whether a booking in an occupying status ([statusId], null when MyITMO sent none) takes the room's time, as
     * my.itmo.ru decides it: always the student's [own] and an agreed one (status 1); someone else's in another status
     * only where the room takes no [competingRequests]. A booking without a status takes the time.
     */
    fun takenBy(statusId: Int?, own: Boolean): Boolean = !competingRequests || own || statusId == null || statusId == AGREED

    /** The fewest participants the room takes: [minCapacity], at least 1. */
    val fewestParticipants: Int get() = (minCapacity ?: 1).coerceAtLeast(1)

    /**
     * The days that can be booked from [today]: today + [minDays] to today + [maxDays] - 1. Without [maxDays] the
     * server's bound is unknown and [UNBOUNDED_DAYS] days from the first are offered; a long horizon is cut to
     * [MAX_DAYS] days. Null when the horizon holds no day.
     */
    fun window(today: LocalDate): BookingWindow? {
        val first = today.plus(DatePeriod(days = minDays.coerceAtLeast(0)))
        val last = maxDays?.let { today.plus(DatePeriod(days = it - 1)) } ?: first.plus(DatePeriod(days = UNBOUNDED_DAYS - 1))
        if (last < first) return null
        val capped = minOf(last, first.plus(DatePeriod(days = MAX_DAYS - 1)))
        return BookingWindow(first, capped)
    }

    companion object {
        /** Days offered when the service sets no upper bound. */
        const val UNBOUNDED_DAYS = 7

        /** The most days the date picker offers. */
        const val MAX_DAYS = 14

        /** MyITMO's status `Согласована`. */
        const val AGREED = 1
    }
}

/** The bookable days [first] to [last], both included. */
data class BookingWindow(val first: LocalDate, val last: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = date in first..last

    val days: List<LocalDate>
        get() = generateSequence(first) { it.plus(DatePeriod(days = 1)) }.takeWhile { it <= last }.toList()
}
