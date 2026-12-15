package dev.alllexey.itmowidgets.feature.booking.data

import dev.alllexey.itmowidgets.core.text.shortPersonName
import dev.alllexey.itmowidgets.feature.booking.domain.BookedRoom
import dev.alllexey.itmowidgets.feature.booking.domain.BookingStatus
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBooking
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingsAnswer
import kotlin.time.Instant
import dev.alllexey.itmoapi.myitmo.booking.RoomBooking as ApiRoomBooking

/**
 * One booking of `bookings/my` as the device keeps it. [ownIsu] is the signed-in student: a booking whose owner is
 * someone else is one they co-book, with the owner's short name as the organizer (an empty one when my.itmo sends no
 * name); without a known ISU every booking counts as the student's own. The student is left out of the co-bookers.
 * The phone, the ISU numbers, the comment, the equipment and the room passwords are dropped here.
 */
internal fun ApiRoomBooking.toStored(ownIsu: Int?): StoredRoomBooking {
    val coBooked = ownIsu != null && ownerIsu != ownIsu.toLong()
    return StoredRoomBooking(
        id = bookingId,
        roomId = room.roomId,
        roomName = room.roomName.trim(),
        roomNumber = room.roomNumber.trim(),
        building = category.categoryName.trim(),
        address = room.address.trim(),
        start = start.toEpochMilliseconds(),
        end = end.toEpochMilliseconds(),
        statusId = status.statusId,
        statusName = status.statusName.trim(),
        eventName = name.trim(),
        participants = participants,
        organizer = if (coBooked) ownerFio.trim().let { if (it.isEmpty()) it else shortPersonName(it) } else null,
        coBookers = coBookers
            .filter { ownIsu == null || it.isu != ownIsu.toLong() }
            .map { it.fio.trim() }
            .filter { it.isNotEmpty() }
            .map(::shortPersonName),
    )
}

internal fun StoredRoomBookings.toAnswer() = RoomBookingsAnswer(
    bookings = bookings.map { it.toDomain() },
    fetchedAt = Instant.fromEpochMilliseconds(fetchedAt),
)

internal fun StoredRoomBooking.toDomain() = RoomBooking(
    id = id,
    room = BookedRoom(name = roomName, number = roomNumber, building = building, address = address, id = roomId),
    start = Instant.fromEpochMilliseconds(start),
    end = Instant.fromEpochMilliseconds(end),
    status = BookingStatus.of(statusId),
    statusName = statusName,
    eventName = eventName,
    participants = participants,
    organizer = organizer,
    coBookers = coBookers,
)
