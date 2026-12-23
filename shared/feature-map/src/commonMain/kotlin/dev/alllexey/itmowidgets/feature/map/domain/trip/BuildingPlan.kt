package dev.alllexey.itmowidgets.feature.map.domain.trip

import dev.alllexey.itmowidgets.feature.map.domain.graph.IndoorGraph
import dev.alllexey.itmowidgets.feature.map.domain.graph.IndoorRouter
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import kotlin.math.PI
import kotlin.math.cos

/** A building that has a plan: its [rooms] and its routing [graph], which is read when a route first asks for it. */
class BuildingPlan(val buildingId: Int, val rooms: List<MapRoom>, graph: Lazy<IndoorGraph>) {
    constructor(buildingId: Int, rooms: List<MapRoom>, graph: IndoorGraph) : this(buildingId, rooms, lazyOf(graph))

    val graph: IndoorGraph by graph
    private val byId: Map<String, MapRoom> = rooms.associateBy { it.id }

    val router: IndoorRouter by lazy { IndoorRouter(this.graph) }

    /** The entrance that has a graph node; every published building has exactly one. */
    val entrance: MapRoom? by lazy { rooms.firstOrNull { it.isEntrance && this.graph.nodeForRoom(it.id) != null } }

    fun room(id: String): MapRoom? = byId[id]

    /** The areas whose graph points on [room]'s floor lie closest to its label: where to go when it has no way in. */
    fun areasNear(room: MapRoom, limit: Int): List<String> {
        val scale = cos(room.latitude * PI / 180)
        return this.graph.nodes.asSequence()
            .filter { it.level == room.level && !it.private && it.areaId != room.id }
            .sortedBy { node ->
                val dx = (node.longitude - room.longitude) * scale
                val dy = node.latitude - room.latitude
                dx * dx + dy * dy
            }
            .mapNotNull { it.areaId }
            .distinct()
            .take(limit)
            .toList()
    }
}
