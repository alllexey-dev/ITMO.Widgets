package dev.alllexey.itmowidgets.feature.booking.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.shortPersonName
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.booking.domain.BookedRoom
import dev.alllexey.itmowidgets.feature.booking.domain.BookingStatus
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBooking
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingsAnswer
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * Synthetic `Брони аудиторий` screens for the Android previews and the iOS snapshot tests, built by the same presenter
 * as the app. Fictional rooms, events and people.
 */
object RoomBookingsSamples {
    private val zone = TimeZone.of("Europe/Moscow")

    /** Tuesday 15 December 2026, 12:00 in Moscow. */
    private val now = Instant.parse("2026-12-15T09:00:00Z")

    /** The academic time standing at [now]. */
    private val time = object : AcademicTimeProvider {
        override val timeZone: TimeZone = zone

        override fun today(): LocalDate = now.toLocalDateTime(timeZone).date

        override fun now(): Instant = now
    }

    private val meetingRoom = BookedRoom("Переговорная", "1410", "Кронверкский пр., 49", "Кронверкский пр., 49")
    private val quietSeat = BookedRoom("Рабочее место 05", "1302", "Тихий коворкинг в аудитории 1302", "Кронверкский пр., 49")
    private val longRoom = BookedRoom(
        "Коворкинг для проектной работы студенческих команд",
        "2304",
        "Коворкинги и переговорные на Ломоносова",
        "Ломоносова ул., 9",
    )

    private fun at(month: Int, day: Int, hour: Int, minute: Int = 0, year: Int = 2026): Instant =
        LocalDateTime(year, month, day, hour, minute).toInstant(zone)

    private fun booking(
        id: Long,
        room: BookedRoom,
        start: Instant,
        end: Instant,
        status: BookingStatus,
        event: String = "",
        participants: Int = 0,
        organizer: String? = null,
        coBookers: List<String> = emptyList(),
        statusName: String = "",
    ) = RoomBooking(id, room, start, end, status, statusName, event, participants, organizer, coBookers)

    private val upcomingBookings = listOf(
        booking(
            1, meetingRoom, at(12, 16, 12), at(12, 16, 14), BookingStatus.AGREED, "Подготовка к хакатону", 3,
            coBookers = listOf("Тестов Иван Петрович", "Примерова Мария Сергеевна").map(::shortPersonName),
        ),
        booking(2, quietSeat, at(12, 17, 10), at(12, 17, 11, 30), BookingStatus.NEEDS_EDITING, "Курсовая работа", 1),
        booking(
            3, longRoom, at(12, 19, 16), at(12, 19, 18), BookingStatus.SENT, "Репетиция доклада", 4,
            organizer = shortPersonName("Образцов Денис Андреевич"),
        ),
    )

    /** my.itmo accepted an end before the start: shown from its start only. */
    private val endBeforeStartBooking =
        booking(4, meetingRoom, at(12, 18, 15), at(12, 18, 13), BookingStatus.UNDER_REVIEW, "Консультация", 2)

    private val pastBookings = listOf(
        booking(5, meetingRoom, at(12, 9, 15), at(12, 9, 17), BookingStatus.DONE, "Встреча проектной команды", 5),
        booking(6, longRoom, at(12, 21, 9), at(12, 21, 10), BookingStatus.CANCELLED, "Консультация", 2),
        booking(7, quietSeat, at(12, 22, 10), at(12, 22, 12), BookingStatus.REJECTED, "Подготовка к экзамену", 1),
        booking(
            8, meetingRoom, at(11, 20, 18), at(11, 20, 20), BookingStatus.UNKNOWN, "Собрание клуба", 6,
            statusName = "Архивная",
        ),
        // A year earlier, so its date carries the year, and over midnight, so it names both days.
        booking(
            9, meetingRoom, at(12, 1, 23, year = 2025), at(12, 2, 1, year = 2025), BookingStatus.DONE, "Ночной хакатон", 4,
        ),
    )

    private fun shown(bookings: List<RoomBooking>, failure: AppError? = null, age: Int = 0, pastExpanded: Boolean = false) =
        RoomBookingsPresenter.present(
            RoomBookingsAnswer(bookings, now - age.hours), failure, refreshing = false, time = time, pastExpanded = pastExpanded,
        )

    /** Three upcoming bookings (agreed with co-bookers, one to fix, one the student co-books) and the past folded. */
    val upcoming: RoomBookingsUiState = shown(upcomingBookings + pastBookings)

    /** The past unfolded: done, cancelled, rejected, a status the app does not know, one of another year. */
    val pastUnfolded: RoomBookingsUiState = shown(upcomingBookings + pastBookings, pastExpanded = true)

    /** A booking whose end my.itmo keeps before its start. */
    val endBeforeStart: RoomBookingsUiState = shown(listOf(endBeforeStartBooking) + pastBookings.take(1))

    /** Nothing upcoming, the past folded. */
    val pastOnly: RoomBookingsUiState = shown(pastBookings)

    /** Offline: the stored answer from 2 hours ago. */
    val offline: RoomBookingsUiState = shown(upcomingBookings + pastBookings, AppError.Network, age = 2)

    val none: RoomBookingsUiState = shown(emptyList())

    val failed: RoomBookingsUiState = RoomBookingsPresenter.present(null, AppError.Network, refreshing = false, time = time)

    val loading: RoomBookingsUiState = RoomBookingsUiState()
}
