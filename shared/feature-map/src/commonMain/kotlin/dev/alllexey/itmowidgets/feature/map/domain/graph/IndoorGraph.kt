package dev.alllexey.itmowidgets.feature.map.domain.graph

import kotlin.time.Instant

/**
 * A building's routing graph: points on floors linked to their neighbours. [nodes] keep the file order, which decides
 * ties the same way as the campus app.
 */
class IndoorGraph(val nodes: List<GraphNode>) {
    private val indexes: Map<String, Int> = HashMap<String, Int>(nodes.size * 2).also { map -> nodes.forEachIndexed { i, node -> map[node.id] = i } }

    /** The first node of every place, as the campus app picks it. */
    private val byArea: Map<String, GraphNode> = HashMap<String, GraphNode>().also { map ->
        for (node in nodes) if (node.areaId != null && node.areaId !in map) map[node.areaId] = node
    }

    operator fun get(id: String): GraphNode? = indexes[id]?.let(nodes::get)

    internal fun indexOf(id: String): Int = indexes[id] ?: -1

    /** The node a route to or from a place (its plan id) starts at. */
    fun nodeForRoom(roomId: String): GraphNode? = byArea[roomId]
}

/**
 * A point of the graph: [areaId] is the place it lies in, [level] the floor (`0` is the first), [private] a point
 * routes never pass.
 */
data class GraphNode(
    val id: String,
    val areaId: String?,
    val level: Int,
    val longitude: Double,
    val latitude: Double,
    val private: Boolean,
    val transitions: List<Transition>,
)

/**
 * A link to the node [to]: [distance] in metres, [weight] the cost per metre (stairs up cost more than down). Nobody
 * passes it before [closedUntil].
 */
data class Transition(
    val to: String,
    val distance: Double,
    val type: TransitionType,
    val weight: Double,
    val closedUntil: Instant? = null,
) {
    fun isOpen(now: Instant): Boolean = closedUntil == null || closedUntil <= now
}

enum class TransitionType { STRAIGHT, STAIRS, LIFT, YARD }
