package dev.alllexey.itmowidgets.feature.map.domain.plan

import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A point of a plan: metres east ([x]) and south ([y]) of the building's origin. */
data class PlanPoint(val x: Double, val y: Double) {
    /** This point turned about the origin by [degrees], clockwise on the screen. */
    fun turned(degrees: Double): PlanPoint {
        if (degrees == 0.0) return this
        val angle = degrees * PI / 180
        val cosine = cos(angle)
        val sine = sin(angle)
        return PlanPoint(x * cosine - y * sine, x * sine + y * cosine)
    }

    operator fun plus(other: PlanPoint) = PlanPoint(x + other.x, y + other.y)

    operator fun minus(other: PlanPoint) = PlanPoint(x - other.x, y - other.y)

    fun distanceTo(other: PlanPoint): Double = hypot(x - other.x, y - other.y)
}

/** An upright box of [width] by [height] metres about ([x], [y]). */
data class PlanBox(val x: Double, val y: Double, val width: Double, val height: Double) {
    val center: PlanPoint get() = PlanPoint(x, y)

    companion object {
        /** The box of [points]; an empty one at the origin without any. */
        fun of(points: Iterable<PlanPoint>): PlanBox {
            var left = Double.POSITIVE_INFINITY
            var top = Double.POSITIVE_INFINITY
            var right = Double.NEGATIVE_INFINITY
            var bottom = Double.NEGATIVE_INFINITY
            for (p in points) {
                left = minOf(left, p.x)
                right = maxOf(right, p.x)
                top = minOf(top, p.y)
                bottom = maxOf(bottom, p.y)
            }
            if (left > right) return PlanBox(0.0, 0.0, 0.0, 0.0)
            return PlanBox((left + right) / 2, (top + bottom) / 2, right - left, bottom - top)
        }
    }
}

/**
 * Where a building stands: its [origin] and the [bearing] the plan is shown at. "Upright" coordinates are the plan's
 * turned by that bearing, so their axes are the screen's.
 */
data class PlanFrame(val origin: MapPoint, val bearing: Double) {
    private val metresPerDegree = EARTH_RADIUS * PI / 180
    private val shrink = cos(origin.latitude * PI / 180)

    fun toMap(point: PlanPoint) = MapPoint(
        longitude = origin.longitude + point.x / (metresPerDegree * shrink),
        latitude = origin.latitude - point.y / metresPerDegree,
    )

    fun toPlan(point: MapPoint) = PlanPoint(
        x = (point.longitude - origin.longitude) * metresPerDegree * shrink,
        y = (origin.latitude - point.latitude) * metresPerDegree,
    )

    fun upright(point: PlanPoint): PlanPoint = point.turned(-bearing)

    fun fromUpright(point: PlanPoint): PlanPoint = point.turned(bearing)

    private companion object {
        const val EARTH_RADIUS = 6_378_137.0
    }
}

/** Whether this closed outline holds [point]. */
internal fun List<PlanPoint>.holds(point: PlanPoint): Boolean {
    var inside = false
    var previous = lastOrNull() ?: return false
    for (current in this) {
        if ((current.y > point.y) != (previous.y > point.y) &&
            point.x < (previous.x - current.x) * (point.y - current.y) / (previous.y - current.y) + current.x
        ) {
            inside = !inside
        }
        previous = current
    }
    return inside
}

/** The signed area of this closed outline: its sign tells which way it runs. */
internal fun List<PlanPoint>.signedArea(): Double {
    var sum = 0.0
    var previous = lastOrNull() ?: return 0.0
    for (current in this) {
        sum += previous.x * current.y - current.x * previous.y
        previous = current
    }
    return sum / 2
}

internal fun List<PlanPoint>.area(): Double = abs(signedArea())
