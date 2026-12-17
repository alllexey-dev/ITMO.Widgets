package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingWindow
import dev.alllexey.itmowidgets.feature.map.domain.booking.DaySlot
import dev.alllexey.itmowidgets.feature.map.domain.booking.DaySlots
import dev.alllexey.itmowidgets.feature.map.domain.booking.SlotState
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format
import kotlinx.datetime.plus

/** How the room card says when a room can be booked and when it is free. */
internal object BookingTexts {

    /** The booking part of the card for [room] over [window] with [date] picked; `Забронировать` opens [form]. */
    fun view(room: BookableRoom, window: BookingWindow, date: LocalDate, today: LocalDate, availability: RoomAvailability, form: RoomBookingFormArgs) =
        RoomBookingView(
            title = title(room, window, today),
            days = window.days.map { BookingDayChip(it, day(it, today), it == date) },
            availability = availability,
            form = form,
        )

    /** The day's [slots] with the ticks under the strip and the free time in words. */
    fun ready(slots: List<DaySlot>) = RoomAvailability.Ready(slots, TICKS, summary(slots))

    /** `Бронь до 21 декабря` when the service sets the last day, else `Можно забронировать`. */
    fun title(room: BookableRoom, window: BookingWindow, today: LocalDate): UiText {
        val bound = room.maxDays?.let { today.plus(DatePeriod(days = it - 1)) }
        return if (bound == window.last) {
            UiText.Res(MapStrings.map_booking_until, listOf(window.last.format(DateTexts.DAY_MONTH)))
        } else {
            UiText.Res(MapStrings.map_booking_bookable)
        }
    }

    /** `Сегодня`, `Завтра`, then `чт, 17`. */
    fun day(date: LocalDate, today: LocalDate): UiText = when (date) {
        today -> UiText.Res(MapStrings.map_booking_today)
        today.plus(DatePeriod(days = 1)) -> UiText.Res(MapStrings.map_booking_tomorrow)
        else -> UiText.Res(MapStrings.map_booking_day, listOf(DateTexts.shortWeekday(date.dayOfWeek), date.day))
    }

    /** `Свободна 08:00-10:00, 12:30-23:00`, `Свободна весь день`, `Свободного времени нет`, `На сегодня время вышло`. */
    fun summary(slots: List<DaySlot>): UiText {
        val ranges = DaySlots.freeRanges(slots)
        val whole = ranges.singleOrNull()?.let { it.start == DaySlots.OPENS && it.end == DaySlots.CLOSES } == true
        return when {
            whole -> UiText.Res(MapStrings.map_booking_free_all_day)
            ranges.isNotEmpty() -> UiText.Res(
                MapStrings.map_booking_free,
                listOf(UiText.Joined(ranges.map { UiText.Res(MapStrings.map_booking_range, listOf(time(it.start), time(it.end))) }, ", ")),
            )
            slots.all { it.state == SlotState.PAST } -> UiText.Res(MapStrings.map_booking_day_over)
            else -> UiText.Res(MapStrings.map_booking_no_free)
        }
    }

    private fun time(time: LocalTime) = time.format(DateTexts.TIME)

    /** Every five hours from the opening to the closing: `08:00`, `13:00`, `18:00`, `23:00`. */
    private val TICKS = (DaySlots.OPENS.hour..DaySlots.CLOSES.hour step TICK_HOURS).map { time(LocalTime(it, 0)) }

    private const val TICK_HOURS = 5
}
