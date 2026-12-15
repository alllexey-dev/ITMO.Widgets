package dev.alllexey.itmowidgets.feature.map.domain.booking

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Instant

/** What a half hour of a room's day is: free to book, taken, or already over. */
enum class SlotState { FREE, BUSY, PAST }

/** A half hour of the bookable day, from [start] to [end] (Moscow). */
data class DaySlot(val start: LocalTime, val end: LocalTime, val state: SlotState)

/** Free time in one piece, from [start] to [end]. */
data class FreeRange(val start: LocalTime, val end: LocalTime)

/**
 * A room's day as my.itmo.ru offers it for booking: [OPENS] to [CLOSES] in half hours ([SLOT_MINUTES], the shortest
 * booking the site allows). The server does not enforce these hours (checked live on 2026-12-14); the app shows and
 * will book only inside them, as the site does.
 */
object DaySlots {
    val OPENS = LocalTime(8, 0)
    val CLOSES = LocalTime(23, 0)
    const val SLOT_MINUTES = 30

    /**
     * The half hours of [date] in [zone]: [SlotState.PAST] once a slot has ended by [now], else [SlotState.BUSY] when
     * any of [busy] overlaps it, else [SlotState.FREE]. A booking that crosses midnight takes only its part of [date].
     */
    fun of(date: LocalDate, busy: List<BusyInterval>, now: Instant, zone: TimeZone): List<DaySlot> {
        val opens = OPENS.toSecondOfDay() / SECONDS_PER_MINUTE
        val closes = CLOSES.toSecondOfDay() / SECONDS_PER_MINUTE
        return (opens until closes step SLOT_MINUTES).map { minute ->
            val start = time(minute)
            val end = time(minute + SLOT_MINUTES)
            val from = LocalDateTime(date, start).toInstant(zone)
            val to = LocalDateTime(date, end).toInstant(zone)
            val state = when {
                to <= now -> SlotState.PAST
                busy.any { it.start < to && it.end > from } -> SlotState.BUSY
                else -> SlotState.FREE
            }
            DaySlot(start, end, state)
        }
    }

    /** The free slots of [slots] joined into ranges, in order. */
    fun freeRanges(slots: List<DaySlot>): List<FreeRange> {
        val ranges = mutableListOf<FreeRange>()
        slots.filter { it.state == SlotState.FREE }.forEach { slot ->
            val last = ranges.lastOrNull()
            if (last != null && last.end == slot.start) ranges[ranges.lastIndex] = last.copy(end = slot.end) else ranges += FreeRange(slot.start, slot.end)
        }
        return ranges
    }

    private fun time(minuteOfDay: Int) = LocalTime.fromSecondOfDay(minuteOfDay * SECONDS_PER_MINUTE)

    private const val SECONDS_PER_MINUTE = 60
}
