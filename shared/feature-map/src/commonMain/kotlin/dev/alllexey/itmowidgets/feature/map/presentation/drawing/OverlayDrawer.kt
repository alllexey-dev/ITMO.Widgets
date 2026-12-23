package dev.alllexey.itmowidgets.feature.map.presentation.drawing

import dev.alllexey.itmowidgets.feature.map.domain.catalog.LoadedPlan
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.graph.GraphNode
import dev.alllexey.itmowidgets.feature.map.domain.graph.IndoorRoute
import dev.alllexey.itmowidgets.feature.map.domain.graph.RoutePart
import dev.alllexey.itmowidgets.feature.map.domain.graph.RoutePartType
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanObject
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.feature.map.presentation.PlaceLook
import dev.alllexey.itmowidgets.feature.map.presentation.RoomTexts.label

/** What lies over a floor: the chosen place, the places of a category and the route. */
internal object OverlayDrawer {
    /** The outline of the [room] and its mark with a name; a seat is only its number. */
    fun selection(plan: LoadedPlan, room: MapRoom?, level: Int): String {
        if (room == null || room.level != level) return GeoJson.EMPTY
        return GeoJson().apply { place(plan, room, name = true) }.build()
    }

    fun matches(plan: LoadedPlan, rooms: List<MapRoom>, level: Int): String {
        val shown = rooms.filter { it.level == level }
        if (shown.isEmpty()) return GeoJson.EMPTY
        return GeoJson().apply { shown.forEach { place(plan, it, name = false) } }.build()
    }

    private fun GeoJson.place(plan: LoadedPlan, room: MapRoom, name: Boolean) {
        val o = plan.find(room.id) ?: return
        val at = MapPoint(room.longitude, room.latitude)
        if (o.kind == PlanObject.SEAT) return point(at, "t" to "seat", "n" to LabelText.clean(room.number ?: o.name))
        if (o.polygon.size > 2) polygon(listOf(o.polygon.map(plan.building.frame::toMap)), "t" to "area")
        val look = PlaceLook.ofObject(o)
        val text = room.label()?.let { LabelText.wrap(LabelText.clean(it), LINE) }.orEmpty()
        when {
            look != null -> point(at, "t" to "mark", "m" to look.mark, "n" to text.takeIf { name })
            // A room to book has a number, not a mark: it is told apart by its outline.
            name -> point(at, "t" to "name", "n" to text)
        }
    }

    /**
     * The parts of [route] on [level]: the [current] one bold (`cur`), the start (`А`), where to leave the floor with
     * the floor it leads to, and the target (`Б`). A part belongs to the floor it arrives at, a stair included.
     */
    fun route(route: IndoorRoute?, level: Int, current: RoutePart?): String {
        val parts = route?.parts?.takeIf { it.isNotEmpty() } ?: return GeoJson.EMPTY
        return GeoJson().apply {
            parts.forEachIndexed { index, part ->
                if (part.level != level) return@forEachIndexed
                line(part.nodes.map(::at), "cur" to (part == current))
                val next = parts.getOrNull(index + 1)
                if (index == 0) point(at(part.nodes.first()), "t" to "start", "n" to "А")
                when {
                    next == null -> point(at(part.nodes.last()), "t" to "end", "n" to "Б")
                    part.type == RoutePartType.FLOOR && next.level != level ->
                        point(at(part.nodes.last()), "t" to "exit", "n" to (if (next.level > level) "↑ " else "↓ ") + floorNumber(next.level))
                }
            }
        }.build()
    }

    private fun at(node: GraphNode) = MapPoint(node.longitude, node.latitude)

    private const val LINE = 18
}

/** Floors count from one, basements down from minus one. */
internal fun floorNumber(level: Int): Int = if (level >= 0) level + 1 else level
