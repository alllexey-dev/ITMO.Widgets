package dev.alllexey.itmowidgets.feature.map.domain.booking

import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import kotlinx.datetime.LocalDate

/** Which plan rooms MyITMO lets the student book, and when they are taken (docs/features/map.md "Booking"). */
interface RoomAvailabilityRepository {
    /**
     * The rooms of [rooms] the booking service offers, by their [MapRoom.isuRoomId]; a room without an ISU id or
     * unknown to the service is not in the answer.
     */
    suspend fun bookable(rooms: List<MapRoom>): AppResult<Map<Long, BookableRoom>>

    /** The bookable room [isuRoomId] (the booking form's), null when the service does not list it. */
    suspend fun room(isuRoomId: Long): AppResult<BookableRoom?>

    /** When [room] is taken on [date] (Moscow), in any status that occupies it. Read anew on every call. */
    suspend fun busy(room: BookableRoom, date: LocalDate): AppResult<List<BusyInterval>>
}
