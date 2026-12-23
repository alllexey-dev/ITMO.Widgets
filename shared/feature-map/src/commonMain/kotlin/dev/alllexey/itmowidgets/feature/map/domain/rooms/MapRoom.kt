package dev.alllexey.itmowidgets.feature.map.domain.rooms

/**
 * A place of a building plan: [id] is its permanent id in the published plan, [level] the floor (`0` is the first),
 * [number] the room or seat number, [isuRoomId] the ISU id of the room (of the bookable seat for a seat), [category]
 * ITMO's `class` (`room`, `corridor`, `stairs`, `poi`, ...) and [kind] what it is for (`education`, `restroom.male`,
 * `entrance`, `seat`, ...). [typeName] is the editor's name of a kind of its own, [aliases] what else people call it,
 * [inRoom] the number (else the name) of the room a seat is in.
 */
data class MapRoom(
    val id: String,
    val buildingId: Int,
    val level: Int,
    val category: String,
    val kind: String?,
    val name: String?,
    val number: String?,
    val isuRoomId: Long?,
    val longitude: Double,
    val latitude: Double,
    val typeName: String? = null,
    val aliases: List<String> = emptyList(),
    val inRoom: String? = null,
) {
    val isEntrance: Boolean get() = kind == ENTRANCE

    companion object {
        const val POINT = "poi"
        const val SEAT = "seat"
        private const val ENTRANCE = "entrance"
    }
}
