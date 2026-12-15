package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.booking.DaySlots
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

class BookingTextsTest {
    private val moscow = TimeZone.of("Europe/Moscow")
    private val today = LocalDate(2026, 12, 15)

    @Test
    fun aFreeDayIsFreeAllDay() {
        assertEquals(UiText.Res(MapStrings.map_booking_free_all_day), summary(hour = 7))
    }

    @Test
    fun freeTimeIsListedInRanges() {
        val busy = listOf(BusyInterval(at(10, 0), at(11, 30)))

        assertEquals(
            UiText.Res(
                MapStrings.map_booking_free,
                listOf(UiText.Joined(listOf(range("08:00", "10:00"), range("11:30", "23:00")), ", ")),
            ),
            summary(hour = 7, busy = busy),
        )
    }

    @Test
    fun aDayThatHasGoneBySaysSo() {
        assertEquals(UiText.Res(MapStrings.map_booking_day_over), summary(hour = 23))
    }

    @Test
    fun theTitleNamesTheLastDayOnlyWhenTheServiceSetsIt() {
        val bounded = BookableRoom(1, 1, maxDays = 7)
        val unbounded = BookableRoom(1, 1, maxDays = null)
        val long = BookableRoom(1, 1, maxDays = 60)

        assertEquals(MapStrings.map_booking_until, (BookingTexts.title(bounded, bounded.window(today)!!, today) as UiText.Res).key)
        assertEquals(UiText.Res(MapStrings.map_booking_bookable), BookingTexts.title(unbounded, unbounded.window(today)!!, today))
        assertEquals(UiText.Res(MapStrings.map_booking_bookable), BookingTexts.title(long, long.window(today)!!, today))
    }

    private fun summary(hour: Int, busy: List<BusyInterval> = emptyList()): UiText =
        BookingTexts.summary(DaySlots.of(today, busy, at(hour, 0), moscow))

    private fun range(from: String, to: String) = UiText.Res(MapStrings.map_booking_range, listOf(from, to))

    private fun at(hour: Int, minute: Int) = LocalDateTime(today, LocalTime(hour, minute)).toInstant(moscow)
}
