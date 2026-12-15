package dev.alllexey.itmowidgets.feature.booking.data.demo

import dev.alllexey.itmowidgets.core.demo.DemoPeople
import dev.alllexey.itmowidgets.core.text.shortPersonName
import dev.alllexey.itmowidgets.feature.booking.domain.BookedRoom
import dev.alllexey.itmowidgets.feature.booking.domain.BookingStatus
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBooking
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingsAnswer
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * The demo session's room bookings around its day: an agreed meeting room tomorrow with two demo friends as
 * co-bookers, a seat of the quiet coworking under review, a booking a friend made with Anna as a co-booker, a
 * finished one and a cancelled one. Fictional rooms, people and events.
 */
internal object DemoRoomBookings {

    /** The phone the demo's booking form starts with: a made-up number. */
    const val PHONE = "+7 (900) 000-00-00"

    private val meetingRoom = BookedRoom("Переговорная", "1410", "Кронверкский пр., 49", "Кронверкский пр., 49")
    private val quietSeat = BookedRoom("Рабочее место 05", "1302", "Тихий коворкинг в аудитории 1302", "Кронверкский пр., 49")
    private val coworking = BookedRoom("Коворкинг", "2304", "Ломоносова ул., 9", "Ломоносова ул., 9")

    fun answer(now: Instant, zone: TimeZone): RoomBookingsAnswer {
        val today = now.toLocalDateTime(zone).date
        fun at(days: Int, hour: Int, minute: Int = 0): Instant =
            LocalDateTime(today.plus(DatePeriod(days = days)), LocalTime(hour, minute)).toInstant(zone)

        return RoomBookingsAnswer(
            bookings = listOf(
                booking(
                    900001, meetingRoom, at(1, 12), at(1, 14), BookingStatus.AGREED, "Подготовка к хакатону", 3,
                    coBookers = listOf(DemoPeople.IVAN.name, DemoPeople.MARIA.name),
                ),
                booking(900002, quietSeat, at(3, 10), at(3, 11, 30), BookingStatus.UNDER_REVIEW, "Курсовая работа", 1),
                booking(
                    900003, coworking, at(5, 16), at(5, 18), BookingStatus.SENT, "Репетиция доклада", 4,
                    organizer = DemoPeople.DMITRY.name,
                    coBookers = listOf(DemoPeople.POLINA.name),
                ),
                booking(900004, meetingRoom, at(-6, 15), at(-6, 17), BookingStatus.DONE, "Встреча проектной команды", 5),
                booking(900005, coworking, at(-2, 9), at(-2, 10), BookingStatus.CANCELLED, "Консультация", 2),
            ),
            fetchedAt = now,
        )
    }

    private fun booking(
        id: Long,
        room: BookedRoom,
        start: Instant,
        end: Instant,
        status: BookingStatus,
        event: String,
        participants: Int,
        organizer: String? = null,
        coBookers: List<String> = emptyList(),
    ) = RoomBooking(
        id = id,
        room = room,
        start = start,
        end = end,
        status = status,
        statusName = "",
        eventName = event,
        participants = participants,
        organizer = organizer?.let(::shortPersonName),
        coBookers = coBookers.map(::shortPersonName),
    )
}
