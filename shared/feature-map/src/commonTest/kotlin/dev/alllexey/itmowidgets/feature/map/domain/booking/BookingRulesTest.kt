package dev.alllexey.itmowidgets.feature.map.domain.booking

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

class BookingRulesTest {
    private val moscow = TimeZone.of("Europe/Moscow")
    private val today = LocalDate(2026, 12, 14)

    @Test
    fun theHorizonIsExclusive() {
        // Checked live on 2026-12-14: with max_days 7, today + 6 is the last bookable day.
        val window = BookableRoom(1, 1, minDays = 0, maxDays = 7).window(today)

        assertEquals(BookingWindow(today, LocalDate(2026, 12, 20)), window)
        assertEquals(7, window?.days?.size)
    }

    @Test
    fun aFirstDayLaterThanTodayShortensTheWindow() {
        assertEquals(
            BookingWindow(LocalDate(2026, 12, 17), LocalDate(2026, 12, 27)),
            BookableRoom(1, 1, minDays = 3, maxDays = 14).window(today),
        )
        assertNull(BookableRoom(1, 1, minDays = 3, maxDays = 3).window(today))
    }

    @Test
    fun withoutAnUpperBoundAWeekFromTheFirstDayIsOffered() {
        assertEquals(
            BookingWindow(LocalDate(2026, 12, 17), LocalDate(2026, 12, 23)),
            BookableRoom(1, 1, minDays = 3, maxDays = null).window(today),
        )
    }

    @Test
    fun aLongHorizonIsCutToTwoWeeks() {
        assertEquals(LocalDate(2026, 12, 27), BookableRoom(1, 1, maxDays = 60).window(today)?.last)
    }

    @Test
    fun theDayRunsFromEightToElevenInHalfHours() {
        val slots = DaySlots.of(today, emptyList(), at(today, 7, 0), moscow)

        assertEquals(30, slots.size)
        assertEquals(LocalTime(8, 0), slots.first().start)
        assertEquals(LocalTime(23, 0), slots.last().end)
        assertTrue(slots.all { it.state == SlotState.FREE })
        assertEquals(listOf(FreeRange(LocalTime(8, 0), LocalTime(23, 0))), DaySlots.freeRanges(slots))
    }

    @Test
    fun aSlotIsBusyWhenABookingTouchesAnyPartOfIt() {
        val busy = listOf(BusyInterval(at(today, 9, 15), at(today, 10, 0)))
        val slots = DaySlots.of(today, busy, at(today, 7, 0), moscow)

        assertEquals(
            listOf(SlotState.FREE, SlotState.FREE, SlotState.BUSY, SlotState.BUSY, SlotState.FREE),
            slots.take(5).map { it.state },
        )
        assertEquals(
            listOf(FreeRange(LocalTime(8, 0), LocalTime(9, 0)), FreeRange(LocalTime(10, 0), LocalTime(23, 0))),
            DaySlots.freeRanges(slots),
        )
    }

    @Test
    fun aBookingFromTheDayBeforeTakesOnlyItsMorningPart() {
        val yesterday = LocalDate(2026, 12, 13)
        val busy = listOf(BusyInterval(at(yesterday, 22, 0), at(today, 8, 30)))
        val slots = DaySlots.of(today, busy, at(today, 7, 0), moscow)

        assertEquals(SlotState.BUSY, slots[0].state)
        assertEquals(SlotState.FREE, slots[1].state)
    }

    @Test
    fun slotsOverByNowHaveGoneBy() {
        val slots = DaySlots.of(today, emptyList(), at(today, 12, 10), moscow)

        assertEquals(SlotState.PAST, slots.first { it.start == LocalTime(11, 30) }.state)
        assertEquals(SlotState.FREE, slots.first { it.start == LocalTime(12, 0) }.state)
        assertTrue(DaySlots.of(today, emptyList(), at(today, 23, 0), moscow).all { it.state == SlotState.PAST })
    }

    private fun at(date: LocalDate, hour: Int, minute: Int) = LocalDateTime(date, LocalTime(hour, minute)).toInstant(moscow)
}
