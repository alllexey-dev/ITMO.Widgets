package dev.alllexey.itmowidgets.feature.map.domain.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class IndoorRouterTest {

    @Test
    fun theRouteLeavesTheStartRoomAndEndsAtTheFirstNodeOfTheTargetRoom() {
        val routes = IndoorRouter(graph).findRoutes(fromRoomId = "10", toRoomId = "30", NOW)

        assertEquals(listOf("3,4,5"), routes.map { it.key })
        assertEquals(setOf(RouteTrait.RECOMMENDED), routes.single().traits)
    }

    @Test
    fun stairsUpAndDownAreSeparatePartsOnTheirArrivalLevel() {
        val up = IndoorRouter(graph).findRoutes("10", "30", NOW).single().parts
        val down = IndoorRouter(graph).findRoutes("30", "10", NOW).single().parts

        assertEquals(listOf(RoutePartType.STAIRS_UP to 1, RoutePartType.FLOOR to 1), up.map { it.type to it.level })
        assertEquals(listOf(RoutePartType.STAIRS_DOWN to 0, RoutePartType.FLOOR to 0), down.map { it.type to it.level })
    }

    @Test
    fun aYardShortcutAddsTheIndoorAlternative() {
        val routes = IndoorRouter(graph).findRoutes("10", "40", NOW)

        assertEquals(2, routes.size)
        assertTrue(RouteTrait.RECOMMENDED in routes.first().traits)
        assertTrue(routes.first().parts.any { it.type == RoutePartType.OUTDOOR })
        assertEquals(setOf(RouteTrait.INDOOR), routes.last().traits)
    }

    @Test
    fun privateNodesAreNeverPassedAndUnknownRoomsHaveNoRoute() {
        assertTrue(IndoorRouter(graph).findRoutes("10", "50", NOW).isEmpty())
        assertTrue(IndoorRouter(graph).findRoutes("10", "999", NOW).isEmpty())
        assertTrue(IndoorRouter(graph).findRoutes("10", "10", NOW).isEmpty())
    }

    @Test
    fun aClosedPassageIsPassedOnlyAfterItOpens() {
        val opens = NOW + 1.hours
        val closed = IndoorGraph(listOf(node(1, 10, 0, walk(2)), node(2, 20, 0, walk(3, closedUntil = opens)), node(3, 30, 0)))

        assertTrue(IndoorRouter(closed).findRoutes("10", "30", NOW).isEmpty())
        assertEquals(1, IndoorRouter(closed).findRoutes("10", "30", opens).size)
    }

    @Test
    fun aLiftIsAPartOfItsOwn() {
        fun lift(to: Int) = Transition("$to", 4.0, TransitionType.LIFT, 1.0)
        val tower = IndoorGraph(listOf(node(1, 10, 0, walk(2)), node(2, 20, 0, lift(3)), node(3, 20, 5, walk(4)), node(4, 30, 5)))

        val parts = IndoorRouter(tower).findRoutes("10", "30", NOW).single().parts

        assertEquals(listOf(RoutePartType.LIFT to 5, RoutePartType.FLOOR to 5), parts.map { it.type to it.level })
    }

    private companion object {
        val NOW = Instant.parse("2026-12-15T09:00:00Z")

        fun node(id: Int, area: Int, level: Int, vararg links: Transition, private: Boolean = false) =
            GraphNode("$id", "$area", level, 30.0 + id * 1e-4, 60.0, private, links.toList())

        fun walk(to: Int, distance: Double = 3.0, closedUntil: Instant? = null) = Transition("$to", distance, TransitionType.STRAIGHT, 5.0, closedUntil)

        fun yard(to: Int) = Transition("$to", 1.0, TransitionType.YARD, 5.0)

        fun stairs(to: Int, weight: Double) = Transition("$to", 5.0, TransitionType.STAIRS, weight)

        // Room 10 (nodes 1, 2) - corridor 20 (3) - stairs up to 4 on level 1 - room 30 (5, 6); a yard 7-8 from 2 to
        // room 40 (9), which is also reachable along corridor 11 - 12; room 50 (13) only through a private node 14.
        val graph = IndoorGraph(
            listOf(
                node(1, 10, 0, walk(2, 1.0)),
                node(2, 10, 0, walk(1, 1.0), walk(3), yard(7), walk(11), walk(14)),
                node(3, 20, 0, walk(2), stairs(4, 20.0)),
                node(4, 20, 1, stairs(3, 1.0), walk(5)),
                node(5, 30, 1, walk(4), walk(6, 1.0)),
                node(6, 30, 1, walk(5, 1.0)),
                node(7, 60, 0, yard(2), yard(8)),
                node(8, 60, 0, yard(7), yard(9)),
                node(9, 40, 0, yard(8), walk(12)),
                node(11, 20, 0, walk(2), walk(12, 10.0)),
                node(12, 20, 0, walk(11, 10.0), walk(9)),
                node(13, 50, 0, walk(14)),
                node(14, 70, 0, walk(2), walk(13), private = true),
            ),
        )
    }
}
