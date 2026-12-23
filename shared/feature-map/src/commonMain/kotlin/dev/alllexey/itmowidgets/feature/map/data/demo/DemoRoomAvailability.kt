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
 * The demo's booking service, made up on the device: the plan's coworkings, their seats, meeting rooms and conference
 * halls that have an ISU id, and every third classroom by ISU id, can be booked in the form, and each day has a few
 * busy hours that depend only on the room and the date, so a room looks the same every time. Nobody's booking is
 * behind them. Each kind has a made-up category and horizon: a week for coworkings, seats, meeting rooms and halls,
 * three days (today included) for classrooms, as MyITMO's classroom categories have.
 */
internal object DemoRoomAvailability {
    /** The category, horizon and participants of each bookable kind; [Kind.every] picks every n-th room by ISU id. */
    private val KINDS = mapOf(
        "coworking" to Kind(category = 9_001L, maxDays = 7, capacity = 1..20),
        "seat" to Kind(category = 9_004L, maxDays = 7, capacity = 1..1),
        "meetingroom" to Kind(category = 9_001L, maxDays = 7, capacity = 2..8),
        "conferenceroom" to Kind(category = 9_002L, maxDays = 7, capacity = 10..120),
        "education" to Kind(category = 9_003L, maxDays = 3, capacity = 5..60, every = 3),
    )

    fun bookable(rooms: List<MapRoom>): Map<Long, BookableRoom> = rooms
        .mapNotNull { room -> KINDS[room.kind]?.let { kind -> room.isuRoomId?.let { it to kind } } }
        .filter { (id, kind) -> id % kind.every == 0L }
        .associate { (id, kind) ->
            id to BookableRoom(
                isuRoomId = id,
                categoryId = kind.category,
                minDays = 0,
                maxDays = kind.maxDays,
                minCapacity = kind.capacity.first,
                maxCapacity = kind.capacity.last,
            )
        }

    private class Kind(val category: Long, val maxDays: Int, val capacity: IntRange, val every: Int = 1)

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
