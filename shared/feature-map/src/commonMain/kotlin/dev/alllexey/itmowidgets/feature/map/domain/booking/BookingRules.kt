package dev.alllexey.itmowidgets.feature.map.domain.booking

import dev.alllexey.itmowidgets.core.booking.RoomBookingPhone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * A booking as the form holds it before it is sent: the Moscow [date] from [start] to [end], the event [title], the
 * [participants] (null when the field holds no number) and the contact [phone] as typed.
 */
data class BookingDraft(
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val title: String,
    val participants: Int?,
    val phone: String,
) {
    /** Personal data stays out of logs: the phone and the title are left out. */
    override fun toString(): String = "BookingDraft(date=$date, start=$start, end=$end, participants=$participants, details=[redacted])"
}

/** A rule of [BookingRules] the draft breaks. */
sealed interface BookingProblem {
    /** Outside `DaySlots.OPENS`-`DaySlots.CLOSES` (08:00-23:00). */
    data object OutsideHours : BookingProblem

    /** The end is not after the start. */
    data object EndNotAfterStart : BookingProblem

    /** Shorter than [BookingRules.MIN_MINUTES]. */
    data object TooShort : BookingProblem

    /** The start has passed. */
    data object Past : BookingProblem

    /** The day is outside the room's booking horizon. */
    data object OutsideHorizon : BookingProblem

    /** The time overlaps someone's booking, the first one from [start] to [end] (its part of the day). */
    data class Overlap(val start: LocalTime, val end: LocalTime) : BookingProblem

    /** No event name. */
    data object NoTitle : BookingProblem

    /** The participants are not a number from [min] to [max] (no upper bound when null). */
    data class Participants(val min: Int, val max: Int?) : BookingProblem

    /** The phone does not fit `+7 (XXX) XXX-XX-XX` (`RoomBookingPhone`). */
    data object Phone : BookingProblem
}

/**
 * The rules my.itmo.ru checks before it sends a booking, which MyITMO's server does not check (MyItmoApi
 * `NewRoomBooking`, checked live on 2026-12-14): 08:00-23:00, at least 30 minutes, not in the past, inside the
 * horizon, no overlap with the busy statuses, the participants within the room's `min_cap..max_cap`, a phone in the
 * form `+7 (XXX) XXX-XX-XX`; and an event name.
 */
object BookingRules {
    /** The shortest booking, as the site allows. */
    const val MIN_MINUTES = 30

    /**
     * Every rule [draft] breaks for [room] at [now] in [zone], in the order the form shows them. [busy] is the day's
     * occupancy; null while it is not known, and then no overlap is reported (the form does not send without it).
     */
    fun check(
        draft: BookingDraft,
        room: BookableRoom,
        busy: List<BusyInterval>?,
        now: Instant,
        zone: TimeZone,
    ): List<BookingProblem> {
        val problems = mutableListOf<BookingProblem>()
        val today = now.toLocalDateTime(zone).date
        val window = room.window(today)
        if (window == null || draft.date !in window) problems += BookingProblem.OutsideHorizon
        problems += timeProblems(draft, now, zone)
        if (BookingProblem.EndNotAfterStart !in problems && busy != null) overlap(draft, busy, zone)?.let { problems += it }
        if (draft.title.isBlank()) problems += BookingProblem.NoTitle
        val count = draft.participants
        val min = room.fewestParticipants
        val max = room.maxCapacity
        if (count == null || count < min || (max != null && count > max)) problems += BookingProblem.Participants(min, max)
        if (RoomBookingPhone.format(draft.phone) == null) problems += BookingProblem.Phone
        return problems
    }

    /** The hours, the order, the length and the past. */
    private fun timeProblems(draft: BookingDraft, now: Instant, zone: TimeZone): List<BookingProblem> {
        val problems = mutableListOf<BookingProblem>()
        val start = draft.start.toSecondOfDay()
        val end = draft.end.toSecondOfDay()
        if (draft.start < DaySlots.OPENS || draft.end > DaySlots.CLOSES || draft.start >= DaySlots.CLOSES) {
            problems += BookingProblem.OutsideHours
        }
        if (end <= start) {
            problems += BookingProblem.EndNotAfterStart
        } else if (end - start < MIN_MINUTES * SECONDS_PER_MINUTE) {
            problems += BookingProblem.TooShort
        }
        if (LocalDateTime(draft.date, draft.start).toInstant(zone) <= now) problems += BookingProblem.Past
        return problems
    }

    /** The first busy interval that overlaps the draft, as its part of the draft's day. */
    private fun overlap(draft: BookingDraft, busy: List<BusyInterval>, zone: TimeZone): BookingProblem.Overlap? {
        val from = LocalDateTime(draft.date, draft.start).toInstant(zone)
        val to = LocalDateTime(draft.date, draft.end).toInstant(zone)
        val hit = busy.filter { it.start < to && it.end > from }.minByOrNull { it.start } ?: return null
        return BookingProblem.Overlap(clip(hit.start, draft.date, zone, DaySlots.OPENS), clip(hit.end, draft.date, zone, DaySlots.CLOSES))
    }

    /** [instant]'s time on [date], or [outside] when it falls on another day. */
    private fun clip(instant: Instant, date: LocalDate, zone: TimeZone, outside: LocalTime): LocalTime {
        val local = instant.toLocalDateTime(zone)
        return if (local.date == date) local.time else outside
    }

    private const val SECONDS_PER_MINUTE = 60
}
