package dev.alllexey.itmowidgets.feature.map.domain.graph

import kotlin.math.floor
import kotlin.time.Instant

/**
 * The router of the ITMO campus app (docs/features/map.md "Router"): Dijkstra over [graph] with costs
 * `round(weight * distance)`, free edges at both ends, no private points and no closed passages. Two candidates, the
 * plain route and one that stays out of the yard; duplicates dropped, cheapest first and recommended.
 */
class IndoorRouter(private val graph: IndoorGraph) {

    /** Routes from place [fromRoomId] to place [toRoomId], recommended first; empty when either has no node or no way. */
    fun findRoutes(fromRoomId: String, toRoomId: String, now: Instant): List<IndoorRoute> {
        val from = graph.nodeForRoom(fromRoomId)?.takeUnless { it.private } ?: return emptyList()
        val to = graph.nodeForRoom(toRoomId)?.takeUnless { it.private } ?: return emptyList()
        val candidates = listOf(
            emptySet<RouteTrait>() to path(from.id, to.id) { it.isOpen(now) },
            setOf(RouteTrait.INDOOR) to path(from.id, to.id) { it.isOpen(now) && it.type != TransitionType.YARD },
        )
        val routes = mutableListOf<IndoorRoute>()
        for ((traits, nodes) in candidates) {
            if (nodes.isEmpty()) continue
            val route = IndoorRoute(nodes.zipWithNext(::RouteEdge), traits).shrunk(fromRoomId, toRoomId)
            if (routes.none { it.key == route.key }) routes += route
        }
        return routes.sortedBy { it.weight }.mapIndexed { index, route ->
            if (index == 0) route.copy(traits = route.traits + RouteTrait.RECOMMENDED) else route
        }
    }

    /** The nodes from [start] to [end] over the transitions that pass [keep]; empty when there is no way. */
    private fun path(start: String, end: String, keep: (Transition) -> Boolean): List<GraphNode> {
        val nodes = graph.nodes
        val s = graph.indexOf(start)
        val d = graph.indexOf(end)
        if (s == d) return emptyList()
        val costs = LongArray(nodes.size) { Long.MAX_VALUE }
        val previous = IntArray(nodes.size) { -1 }
        val done = BooleanArray(nodes.size)
        val queue = StableQueue()
        costs[s] = 0
        queue.add(s, 0)
        while (true) {
            val u = queue.poll()
            if (u < 0 || u == d) break
            if (done[u]) continue
            done[u] = true
            for (t in nodes[u].transitions) {
                val v = graph.indexOf(t.to)
                if (v < 0 || nodes[v].private || !keep(t)) continue
                val touchesEnds = u == s || u == d || v == s || v == d
                val total = costs[u] + if (touchesEnds) 0L else jsRound(t.weight * t.distance)
                if (total < costs[v]) {
                    costs[v] = total
                    previous[v] = u
                    queue.add(v, total)
                }
            }
        }
        if (costs[d] == Long.MAX_VALUE) return emptyList()
        return generateSequence(d) { previous[it].takeIf { p -> p >= 0 } }.map(nodes::get).toList().reversed()
    }

    /** A binary heap that hands out equal costs in the order they came: ties resolve as in the campus app. */
    private class StableQueue {
        private var items = IntArray(64)
        private var costs = LongArray(64)
        private var orders = IntArray(64)
        private var size = 0
        private var added = 0

        fun add(item: Int, cost: Long) {
            if (size == items.size) {
                items = items.copyOf(size * 2)
                costs = costs.copyOf(size * 2)
                orders = orders.copyOf(size * 2)
            }
            var i = size++
            val order = added++
            while (i > 0) {
                val parent = (i - 1) / 2
                if (costs[parent] <= cost) break
                move(parent, i)
                i = parent
            }
            set(i, item, cost, order)
        }

        /** The cheapest item, -1 when there is none. */
        fun poll(): Int {
            if (size == 0) return -1
            val first = items[0]
            size--
            if (size > 0) {
                val item = items[size]
                val cost = costs[size]
                val order = orders[size]
                var i = 0
                while (i * 2 + 1 < size) {
                    var next = i * 2 + 1
                    if (next + 1 < size && isBefore(next + 1, costs[next], orders[next])) next++
                    if (!isBefore(next, cost, order)) break
                    move(next, i)
                    i = next
                }
                set(i, item, cost, order)
            }
            return first
        }

        private fun isBefore(i: Int, cost: Long, order: Int) = costs[i] < cost || costs[i] == cost && orders[i] < order

        private fun move(from: Int, to: Int) = set(to, items[from], costs[from], orders[from])

        private fun set(i: Int, item: Int, cost: Long, order: Int) {
            items[i] = item
            costs[i] = cost
            orders[i] = order
        }
    }

    private companion object {
        /** JavaScript's `Math.round` for the non-negative costs here. */
        fun jsRound(value: Double): Long = floor(value + 0.5).toLong()
    }
}
