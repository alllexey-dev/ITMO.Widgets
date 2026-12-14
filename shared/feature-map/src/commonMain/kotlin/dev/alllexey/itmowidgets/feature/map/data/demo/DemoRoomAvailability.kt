package dev.alllexey.itmowidgets.feature.map.data.demo

import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * The demo's booking service, made up on the device: the plan's coworkings, meeting rooms and conference halls that
 * have an ISU id can be booked a week ahead, and each day has a few busy hours that depend only on the room and the
 * date, so a room looks the same every time. Nobody's booking is behind them.
 */
internal object DemoRoomAvailability {
    private val BOOKABLE_KINDS = setOf("coworking", "meetingroom", "conferenceroom")
    private const val CATEGORY = 9_001L
    private const val HORIZON_DAYS = 7

    fun bookable(rooms: List<MapRoom>): Map<Long, BookableRoom> = rooms
        .filter { it.kind in BOOKABLE_KINDS }
        .mapNotNull { it.isuRoomId }
        .associateWith { BookableRoom(it, CATEGORY, minDays = 0, maxDays = HORIZON_DAYS) }

    /** One of four day patterns, picked by the room and the date; the last is a free day. */
    fun busy(room: BookableRoom, date: LocalDate, zone: TimeZone): List<BusyInterval> {
        val pattern = PATTERNS[(room.isuRoomId + date.toEpochDays()).mod(PATTERNS.size)]
        return pattern.map { (from, to) -> BusyInterval(LocalDateTime(date, from).toInstant(zone), LocalDateTime(date, to).toInstant(zone)) }
    }

    private val PATTERNS: List<List<Pair<LocalTime, LocalTime>>> = listOf(
        listOf(LocalTime(10, 0) to LocalTime(11, 30), LocalTime(14, 0) to LocalTime(15, 30), LocalTime(18, 30) to LocalTime(20, 0)),
        listOf(LocalTime(9, 0) to LocalTime(12, 0), LocalTime(16, 0) to LocalTime(17, 0)),
        listOf(LocalTime(12, 30) to LocalTime(14, 0), LocalTime(19, 0) to LocalTime(21, 30)),
        emptyList(),
    )
}
