package dev.alllexey.itmowidgets.feature.map.presentation.drawing

import dev.alllexey.itmowidgets.feature.map.domain.catalog.LoadedPlan
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanObject
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanPoint
import dev.alllexey.itmowidgets.feature.map.domain.plan.holds
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.feature.map.presentation.PlaceLook
import kotlin.math.hypot

/**
 * What a finger meant. Marks and seats are smaller than a fingertip, so a near one counts as hit; then the room the
 * point is in, then a small room right next to it.
 */
internal class PlanTap(private val plan: LoadedPlan) {
    private val frame = plan.building.frame
    private val scale = PlanScale(plan.building.center.latitude)

    fun roomAt(level: Int, at: MapPoint, zoom: Double): MapRoom? {
        val s = scale.pointsPerMetre(zoom)
        val point = frame.toPlan(at)
        val objects = plan.floor(level)
        val reach = REACH / s
        if (s >= SEATS_SCALE) nearest(objects.filter { it.kind == PlanObject.SEAT }, point, reach)?.let { return it }
        nearest(objects.filter { it.isPoint && isShown(it, s) }, point, reach)?.let { return it }
        objects.lastOrNull { it.kind == PlanObject.ROOM && it.corners().holds(point) }?.let { return place(it) }
        val small = objects.filter { it.kind == PlanObject.ROOM && it.at.distanceTo(point) < SEARCH_METRES && place(it) != null }
            .map { it to it.corners().distanceTo(point) }
            .filter { (_, distance) -> distance * s <= NEAR }
            .minByOrNull { (_, distance) -> distance }
        return small?.let { (room, _) -> place(room) }
    }

    private fun nearest(objects: List<PlanObject>, point: PlanPoint, reach: Double): MapRoom? =
        objects.map { it to it.at.distanceTo(point) }.filter { (_, distance) -> distance <= reach }
            .sortedBy { (_, distance) -> distance }
            .firstNotNullOfOrNull { (o, _) -> place(o) }

    private val PlanObject.isPoint: Boolean get() = polygon.isEmpty() && kind != PlanObject.SEAT && PlaceLook.ofObject(this) != null

    private fun isShown(o: PlanObject, s: Double) = (PlaceLook.ofObject(o)?.scale ?: 0.0) <= s

    /** The place of an object; a seat nobody numbered stands for its room. */
    private fun place(o: PlanObject): MapRoom? = plan.plan.room(o.id) ?: o.room?.let(plan.plan::room)

    private fun List<PlanPoint>.distanceTo(point: PlanPoint): Double = indices.minOf { index ->
        val a = this[index]
        val b = this[(index + 1) % size]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val length = dx * dx + dy * dy
        val t = if (length == 0.0) 0.0 else (((point.x - a.x) * dx + (point.y - a.y) * dy) / length).coerceIn(0.0, 1.0)
        hypot(point.x - a.x - t * dx, point.y - a.y - t * dy)
    }

    companion object {
        /** Seats are drawn from this scale on (points per metre). */
        const val SEATS_SCALE = 15.0
        private const val REACH = 22.0
        private const val NEAR = 12.0
        private const val SEARCH_METRES = 30.0
    }
}
