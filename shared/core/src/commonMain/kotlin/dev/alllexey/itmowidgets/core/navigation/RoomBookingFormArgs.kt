package dev.alllexey.itmowidgets.core.navigation

import kotlinx.serialization.Serializable

/**
 * What the booking form of the campus map opens with: the room by its booking id [isuRoomId] (the plan's
 * `isu:room_id`), its [title] as the room card shows it (`1419`), the [building] it is in (`Кронверкский пр., 49`)
 * and its plan [level] (0 is the first floor), and the [date] picked in the card (ISO `2026-12-16`). For a [seat] (`7`)
 * the id is the seat's own and the [title] is the room's.
 */
@Serializable
data class RoomBookingFormArgs(
    val isuRoomId: Long,
    val title: String,
    val building: String,
    val level: Int,
    val date: String,
    val seat: String? = null,
)
