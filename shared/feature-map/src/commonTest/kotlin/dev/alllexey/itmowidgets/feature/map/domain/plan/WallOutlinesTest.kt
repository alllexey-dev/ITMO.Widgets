package dev.alllexey.itmowidgets.feature.map.domain.plan

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WallOutlinesTest {
    private fun wall(id: String, vararg points: Pair<Double, Double>, thickness: Double? = 0.2) = PlanObject(
        id, PlanObject.WALL, 0, "", PlanPoint(points[0].first, points[0].second), height = thickness,
        polygon = points.map { (x, y) -> PlanPoint(x, y) },
    )

    private fun door(x: Double, y: Double, angle: Double = 0.0) = PlanObject("door", PlanObject.DOOR, 0, "", PlanPoint(x, y), width = 1.0, angle = angle)

    private fun List<WallShape>.solid(): Double = sumOf { shape -> shape.outline.area() - shape.holes.sumOf { it.area() } }

    @Test
    fun aDrawnLineGetsItsThickness() {
        val shape = WallOutlines.of(listOf(wall("a", 0.0 to 0.0, 10.0 to 0.0))).single()

        assertEquals(4, shape.outline.size)
        assertEquals(2.0, shape.outline.area(), 1e-6)
    }

    @Test
    fun aDoorCutsAnOpening() {
        val shapes = WallOutlines.of(listOf(wall("a", 0.0 to 0.0, 10.0 to 0.0), door(5.0, 0.0)))

        assertEquals(2, shapes.size)
        assertEquals(1.8, shapes.solid(), 1e-6)
        assertTrue(shapes.flatMap { it.outline }.none { it.x > 4.51 && it.x < 5.49 })
    }

    @Test
    fun aDoorBesideAWallCutsNothing() {
        assertEquals(1, WallOutlines.of(listOf(wall("a", 0.0 to 0.0, 10.0 to 0.0), door(5.0, 1.0))).size)
    }

    @Test
    fun wallsThatMeetBecomeOneWithACorner() {
        val shape = WallOutlines.of(listOf(wall("a", 0.0 to 0.0, 10.0 to 0.0), wall("b", 10.0 to 0.0, 10.0 to 10.0))).single()

        assertEquals(6, shape.outline.size)
        assertEquals(4.0, shape.outline.area(), 1e-6)
    }

    @Test
    fun aClosedLineHasTheRoomAsItsHole() {
        val shape = WallOutlines.of(listOf(wall("a", 0.0 to 0.0, 10.0 to 0.0, 10.0 to 5.0, 0.0 to 5.0, 0.0 to 0.0))).single()

        assertEquals(9.8 * 4.8, shape.holes.single().area(), 1e-6)
        assertEquals(10.2 * 5.2, shape.outline.area(), 1e-6)
    }

    @Test
    fun sidesThatFollowEachOtherCloseAWall() {
        // ITMO's plans: the four sides of a wall 10 by 0.3 m, each an object without a thickness.
        val sides = listOf(
            wall("n", 0.0 to 0.0, 10.0 to 0.0, thickness = null), wall("e", 10.0 to 0.0, 10.0 to -0.3, thickness = null),
            wall("s", 10.0 to -0.3, 0.0 to -0.3, thickness = null), wall("w", 0.0 to -0.3, 0.0 to 0.0, thickness = null),
        )

        assertEquals(3.0, WallOutlines.of(sides).solid(), 1e-6)
    }
}
