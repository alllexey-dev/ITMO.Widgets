package dev.alllexey.itmowidgets.feature.map.domain.plan

/**
 * An object of a building's plan (itmo-map `schema/README.md`): a room, a corridor, a wall, a door, a desk, a seat or
 * anything else an editor put there. [id] is its permanent id; [kind] what it is and [use] what it is for (a room of
 * the kind `room` used as `restroom.male`). [name] is a room's number or an object's name, [title] the name of a
 * numbered room. [at] is its centre and [width], [height], [angle] its size, unless it has a [polygon].
 */
data class PlanObject(
    val id: String,
    val kind: String,
    val level: Int,
    val name: String,
    val at: PlanPoint,
    val title: String? = null,
    val category: String? = null,
    val use: String? = null,
    val aliases: List<String> = emptyList(),
    val isuRoomId: Long? = null,
    /** The room this object stands in. */
    val room: String? = null,
    val width: Double? = null,
    val height: Double? = null,
    val angle: Double = 0.0,
    val polygon: List<PlanPoint> = emptyList(),
    /** The side of a desk a seat is on, the way a door opens. */
    val isRight: Boolean = false,
) {
    /** The outline in the plan's metres. */
    fun corners(): List<PlanPoint> = polygon.ifEmpty {
        val w = (width ?: DEFAULT_SIZE) / 2
        val h = (height ?: DEFAULT_SIZE) / 2
        listOf(PlanPoint(-w, -h), PlanPoint(w, -h), PlanPoint(w, h), PlanPoint(-w, h)).map { it.turned(angle) + at }
    }

    /** A void over the floor below: neither a place nor a floor to stand on. */
    val isVoid: Boolean get() = use == "opentobelow"

    companion object {
        const val ROOM = "room"
        const val CORRIDOR = "corridor"
        const val WALL = "wall"
        const val DOOR = "door"
        const val DESK = "desk"
        const val SEAT = "seat"
        const val CHAIR = "chair"
        private const val DEFAULT_SIZE = 0.5
    }
}
