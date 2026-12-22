package dev.alllexey.itmowidgets.feature.map.presentation.drawing

import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanBox
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanFrame
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanPoint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Where a map view looks: the point in its middle, MapLibre's zoom, the bearing and the pitch in degrees. */
data class MapCamera(val latitude: Double, val longitude: Double, val zoom: Double, val bearing: Double, val pitch: Double = 0.0)

/** A map view in points (dp): its size and what covers its edges (the search, the floors, the panel). */
data class MapWindow(
    val width: Double,
    val height: Double,
    val left: Double = 0.0,
    val top: Double = 0.0,
    val right: Double = 0.0,
    val bottom: Double = 0.0,
) {
    val freeWidth: Double get() = max(MIN_FREE, width - left - right)
    val freeHeight: Double get() = max(MIN_FREE, height - top - bottom)

    /** The middle of the uncovered part, from the middle of the view. */
    val offsetX: Double get() = (left - right) / 2
    val offsetY: Double get() = (top - bottom) / 2

    private companion object {
        const val MIN_FREE = 80.0
    }
}

/**
 * A request to move the camera once: a view that has served [id] leaves the camera to the student's fingers until the
 * next one. [box] is in upright metres.
 */
data class CameraMove(val id: Int, val kind: Kind, val box: PlanBox) {
    enum class Kind {
        /** The whole building. */
        BUILDING,

        /** A place found by the search or a lesson: the camera goes there when it is out of sight or tiny. */
        PLACE,

        /** A place tapped on the plan: the camera only makes room for it when the panel covers it. */
        TAPPED,

        /** A part of a route. */
        ROUTE,
    }
}

/** Camera positions over one building; both platforms share them, so a move looks the same on each. */
class PlanCameras internal constructor(private val frame: PlanFrame, private val extent: PlanBox) {
    private val scale = PlanScale(frame.origin.latitude)

    val bearing: Double get() = frame.bearing

    /** South-west and north-east of where the middle of the screen may be: the building and a little around it, for the panel. */
    val bounds: Pair<MapPoint, MapPoint> = run {
        val half = PlanPoint(extent.width / 2 + SPARE, extent.height / 2 + SPARE)
        val corners = listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1)
            .map { (x, y) -> frame.toMap(frame.fromUpright(PlanPoint(extent.x + x * half.x, extent.y + y * half.y))) }
        MapPoint(corners.minOf { it.longitude }, corners.minOf { it.latitude }) to
            MapPoint(corners.maxOf { it.longitude }, corners.maxOf { it.latitude })
    }

    fun building(window: MapWindow): MapCamera = fit(extent, window, margin = 14.0, least = 8.0)

    /** As far as the plan may be pinched away: a little more than the whole building. */
    fun minZoom(window: MapWindow): Double = building(window).zoom - MIN_ZOOM_SPARE

    val maxZoom: Double get() = scale.zoom(MAX_SCALE)

    /** Where [move] puts the camera from [current]; null when it may stay. */
    fun after(move: CameraMove, window: MapWindow, current: MapCamera): MapCamera? = when (move.kind) {
        CameraMove.Kind.BUILDING -> building(window)
        CameraMove.Kind.ROUTE -> fit(move.box, window, margin = 44.0, least = 21.0)
        CameraMove.Kind.TAPPED -> reveal(move.box, window, current)
        CameraMove.Kind.PLACE -> {
            val s = scale.pointsPerMetre(current.zoom)
            val seen = max(move.box.width, move.box.height) * s
            val isReadable = s >= READABLE_SCALE && seen <= max(window.freeWidth, window.freeHeight)
            if (isReadable && current.pitch < 1) reveal(move.box, window, current) else place(move.box, window)
        }
    }

    /** The same camera turned upright again: the compass. */
    fun upright(current: MapCamera): MapCamera = current.copy(bearing = bearing, pitch = 0.0)

    /** A room with enough around it to tell where it is. */
    private fun place(box: PlanBox, window: MapWindow): MapCamera = fit(box, window, margin = 26.0, least = 26.0)

    private fun fit(box: PlanBox, window: MapWindow, margin: Double, least: Double): MapCamera {
        val s = min(
            (window.freeWidth - 2 * margin) / max(least, box.width),
            (window.freeHeight - 2 * margin) / max(least, box.height),
        ).coerceIn(MIN_SCALE, MAX_SCALE)
        return at(PlanPoint(box.x - window.offsetX / s, box.y - window.offsetY / s), s)
    }

    private fun at(upright: PlanPoint, s: Double): MapCamera {
        val target = frame.toMap(frame.fromUpright(upright))
        return MapCamera(target.latitude, target.longitude, scale.zoom(s), bearing)
    }

    /** The shortest pan that brings [box] out from under what covers it; the zoom and the turn stay. */
    private fun reveal(box: PlanBox, window: MapWindow, current: MapCamera): MapCamera? {
        val s = scale.pointsPerMetre(current.zoom)
        val turn = current.bearing - bearing
        val target = frame.upright(frame.toPlan(MapPoint(current.longitude, current.latitude)))
        val at = (box.center - target).turned(-turn).let { PlanPoint(it.x * s, it.y * s) }
        val dx = over(at.x - window.offsetX, window.freeWidth / 2 - spare(box.width * s, window.freeWidth))
        val dy = over(at.y - window.offsetY, window.freeHeight / 2 - spare(box.height * s, window.freeHeight))
        if (abs(dx) < 1 && abs(dy) < 1) return null
        val moved = frame.toMap(frame.fromUpright(target + PlanPoint(dx / s, dy / s).turned(turn)))
        return current.copy(latitude = moved.latitude, longitude = moved.longitude)
    }

    /** How much of a box keeps clear of an edge: half of it, but never so much that a large room moves the plan. */
    private fun spare(size: Double, free: Double): Double = min(size / 2 + EDGE, free / 4)

    private fun over(value: Double, limit: Double): Double = value - value.coerceIn(-limit, limit)

    override fun equals(other: Any?): Boolean = other is PlanCameras && other.frame == frame && other.extent == extent

    override fun hashCode(): Int = frame.hashCode() * 31 + extent.hashCode()

    private companion object {
        const val MIN_SCALE = 0.05
        const val MAX_SCALE = 160.0
        const val READABLE_SCALE = 6.0
        const val EDGE = 20.0

        /** Metres. */
        const val SPARE = 25.0
        const val MIN_ZOOM_SPARE = 0.6
    }
}
