package dev.alllexey.itmowidgets.feature.map.data.demo

import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingScope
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
 * date, so a room looks the same every time. Nobody's booking is behind them. Coworkings and meeting rooms are in
 * MyITMO's group of coworkings and meeting rooms ([BookingScope.COWORKINGS_AND_MEETING_ROOMS]), so the form offers
 * them; conference halls are in a made-up group of their own and are booked on my.itmo.ru.
 */
internal object DemoRoomAvailability {
    private const val CATEGORY = 9_001L
    private const val HALLS = 9_002L
    private const val HALLS_GROUP = 9_102L
    private const val HORIZON_DAYS = 7

    /** The group, category and participants of each bookable kind. */
    private val KINDS = mapOf(
        "coworking" to Kind(group = BookingScope.COWORKINGS_AND_MEETING_ROOMS, category = CATEGORY, capacity = 1..20),
        "meetingroom" to Kind(group = BookingScope.COWORKINGS_AND_MEETING_ROOMS, category = CATEGORY, capacity = 2..8),
        "conferenceroom" to Kind(group = HALLS_GROUP, category = HALLS, capacity = 10..120),
    )

    fun bookable(rooms: List<MapRoom>): Map<Long, BookableRoom> = rooms
        .mapNotNull { room -> KINDS[room.kind]?.let { kind -> room.isuRoomId?.let { it to kind } } }
        .associate { (id, kind) ->
            id to BookableRoom(
                isuRoomId = id,
                categoryId = kind.category,
                minDays = 0,
                maxDays = HORIZON_DAYS,
                groupId = kind.group,
                minCapacity = kind.capacity.first,
                maxCapacity = kind.capacity.last,
            )
        }

    private class Kind(val group: Long, val category: Long, val capacity: IntRange)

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
