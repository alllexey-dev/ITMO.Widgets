package dev.alllexey.itmowidgets.feature.schedule.domain

import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.lesson.DayLesson
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.lesson.RoomBookingMark
import dev.alllexey.itmowidgets.core.navigation.LessonDetailsArgs
import dev.alllexey.itmowidgets.core.schedule.ROOM_BOOKING_TYPE_ID
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The day an own room booking's row belongs to: the day it starts in [zone]. */
fun OwnRoomBooking.scheduleDate(zone: TimeZone): LocalDate = start.toLocalDateTime(zone).date

/**
 * An own room booking as a row of its start's day ([scheduleDate]): the room's name (else its number, the event,
 * `#id`), the event as the note, the room and the address (MyITMO's category without one); it ends at its end, or at
 * the day's last minute when it runs past midnight, or at its start when MyITMO keeps an end that is not after it. A
 * tap opens the room on the map.
 */
fun OwnRoomBooking.toScheduleRow(zone: TimeZone): DayLesson {
    val date = scheduleDate(zone)
    val startTime = start.toLocalDateTime(zone).time
    val endAt = end.toLocalDateTime(zone)
    val endTime = when {
        end <= start -> startTime
        endAt.date != date -> LAST_MINUTE
        else -> endAt.time
    }
    val subject = listOf(roomName, roomNumber, title).map(String::trim).firstOrNull(String::isNotEmpty) ?: "#$id"
    val room = roomNumber.trim().takeIf(String::isNotEmpty)
    val building = address.trim().ifEmpty { building.trim() }.takeIf(String::isNotEmpty)
    return DayLesson(
        start = startTime,
        end = endTime,
        subject = subject,
        typeId = ROOM_BOOKING_TYPE_ID,
        teacher = null,
        room = room,
        building = building,
        online = false,
        target = LessonTarget.RoomBooking(
            LessonDetailsArgs(
                // Negative: never the pair id of a lesson.
                pairId = -id,
                date = date.toString(),
                subjectName = subject,
                typeId = ROOM_BOOKING_TYPE_ID,
                format = "",
                start = startTime.toString(),
                end = endTime.toString(),
                teacherFio = null,
                teacherIsu = null,
                room = room,
                building = building,
                buildingId = null,
                mainBuildingId = null,
                note = null,
                zoomUrl = null,
                zoomPassword = null,
                zoomInfo = null,
            ),
        ),
        note = title.trim().takeIf { it.isNotEmpty() && it != subject },
        roomBooking = if (isAgreed) RoomBookingMark.AGREED else RoomBookingMark.UNCONFIRMED,
    )
}

private val LAST_MINUTE = LocalTime(23, 59)
