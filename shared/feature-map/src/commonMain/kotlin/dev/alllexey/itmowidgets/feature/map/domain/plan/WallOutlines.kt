package dev.alllexey.itmowidgets.feature.map.domain.plan

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sign

/** A solid piece of wall: its [outline] and the rooms and other [holes] in it. */
data class WallShape(val outline: List<PlanPoint>, val holes: List<List<PlanPoint>>)

/**
 * The solid walls of a floor with openings at the doors, the same as itmo-map's `walls.ts` draws them. A wall with a
 * thickness (`height`) is a centre line; one without it is a side of a wall, and sides that follow each other close an
 * outline. Walking along a side, the wall is always on the same hand, so the direction of an outline tells a wall from
 * the hole in it.
 */
object WallOutlines {
    /** Of a wall that is neither closed nor says its own thickness. */
    private const val THICKNESS = 0.1
    /** How far apart the ends of one outline may be. */
    private const val JOINT = 0.4
    private const val CLOSING = 0.6
    private const val REACH = 0.16
    private const val DOOR_WIDTH = 0.9

    private class Face(val a: PlanPoint, val b: PlanPoint)
    private class Line(val points: MutableList<PlanPoint>, val thickness: Double)
    private class Ring(val points: List<PlanPoint>, val gap: Double)

    fun of(objects: List<PlanObject>): List<WallShape> = shapes(rings(objects))

    /** The closed outlines, each ending where it starts. */
    internal fun rings(objects: List<PlanObject>): List<List<PlanPoint>> {
        val walls = objects.filter { it.kind == PlanObject.WALL && it.polygon.size > 1 }
        val (drawn, sides) = walls.partition { (it.height ?: 0.0) > 0 }
        val solid = mutableListOf<Face>()
        val lines = joined(drawn)
        for (ring in outlines(sides.flatMap { faces(it.polygon) })) {
            // A side without the rest of its outline is all there is of that wall, a very short one is its lost end.
            if (ring.points.size > 3 && ring.gap < CLOSING) {
                solid += faces(ring.points)
            } else if (ring.gap > JOINT) {
                lines += Line(ring.points.dropLast(1).toMutableList(), THICKNESS)
            }
        }
        val doors = objects.filter { it.kind == PlanObject.DOOR }
        fun cut(faces: List<Face>, reach: Double): List<Face> = doors.fold(faces) { left, door ->
            left.flatMap { without(it, door.at, door.angle, door.width ?: DOOR_WIDTH, reach) }
        }
        return outlines(cut(solid, REACH) + lines.flatMap { cut(sidesOf(it), max(REACH, it.thickness * 0.6)) }).map { it.points }
    }

    /** Puts every hole into the smallest outline around it. */
    private fun shapes(rings: List<List<PlanPoint>>): List<WallShape> {
        val open = rings.map { it.dropLast(1) }.filter { it.size > 2 }
        val (outer, inner) = open.partition { it.signedArea() < 0 }
        val holes = outer.map { mutableListOf<List<PlanPoint>>() }
        val sizes = outer.map { it.area() }
        val boxes = outer.map { PlanBox.of(it) }
        for (hole in inner) {
            val point = hole.first()
            val around = outer.indices.filter { i ->
                val box = boxes[i]
                sizes[i] > hole.area() && abs(point.x - box.x) <= box.width / 2 && abs(point.y - box.y) <= box.height / 2 &&
                    outer[i].holds(point)
            }.minByOrNull { sizes[it] }
            if (around != null) holes[around] += hole
        }
        return outer.mapIndexed { index, outline -> WallShape(outline, holes[index]) }
    }

    private fun same(a: PlanPoint, b: PlanPoint) = a.distanceTo(b) < 0.002

    /** Ends that meet have equal keys: a cell of a centimetre. */
    private fun key(p: PlanPoint): Long = (round(p.x * 100).toLong() shl 32) xor (round(p.y * 100).toLong() and 0xffffffffL)

    private fun faces(points: List<PlanPoint>): List<Face> = points.zipWithNext(::Face)

    /** Both sides of a drawn line, with mitred corners. */
    private fun sidesOf(line: Line): List<Face> {
        val points = line.points.filterIndexed { i, p -> i == 0 || !same(p, line.points[i - 1]) }.toMutableList()
        if (points.size < 2) return emptyList()
        val closed = points.size > 3 && same(points.first(), points.last())
        if (closed) points.removeAt(points.lastIndex)
        val n = points.size
        fun normal(i: Int): PlanPoint {
            val a = points[i]
            val b = points[(i + 1) % n]
            val length = a.distanceTo(b)
            return PlanPoint(-(b.y - a.y) / length, (b.x - a.x) / length)
        }
        fun side(sign: Int): List<PlanPoint> = points.mapIndexed { i, p ->
            val after = if (closed || i < n - 1) normal(i) else normal(i - 1)
            val before = if (closed || i > 0) normal((i - 1 + n) % n) else after
            val x = before.x + after.x
            val y = before.y + after.y
            // Sharp corners: the mitre is no longer than two thicknesses.
            val k = sign * line.thickness / max(0.5, (x * x + y * y) / 2)
            PlanPoint(p.x + x * k / 2, p.y + y * k / 2)
        }
        val left = side(1)
        val right = side(-1).reversed()
        fun ring(all: List<PlanPoint>) = faces(all + all.first())
        return if (closed) ring(left) + ring(right) else ring(left + right)
    }

    /** Walls drawn one by one become one line where exactly two of them meet; a junction is covered by all. */
    private fun joined(walls: List<PlanObject>): MutableList<Line> {
        val lines = walls.map { Line(it.polygon.toMutableList(), it.height ?: THICKNESS) }.toMutableList()
        val ends = LinkedHashMap<Long, MutableSet<Line>>()
        for (line in lines) for (p in listOf(line.points.first(), line.points.last())) ends.getOrPut(key(p), ::linkedSetOf) += line
        for ((at, two) in ends) {
            if (two.size != 2) continue
            val (a, b) = two.toList()
            if (a.thickness != b.thickness) continue
            if (key(a.points.last()) != at) a.points.reverse()
            if (key(b.points.first()) != at) b.points.reverse()
            if (key(a.points.last()) != at || key(b.points.first()) != at) continue
            a.points += b.points.drop(1)
            ends[key(b.points.last())]?.let { far ->
                far -= b
                far += a
            }
            two.clear()
            lines -= b
        }
        for (line in lines) {
            for ((end, next) in listOf(0 to 1, line.points.lastIndex to line.points.lastIndex - 1)) {
                val p = line.points[end]
                val q = line.points[next]
                val length = p.distanceTo(q)
                if ((ends[key(p)]?.size ?: 0) < 2 || length == 0.0 || same(line.points.first(), line.points.last())) continue
                val k = line.thickness / 2 / length
                line.points[end] = PlanPoint(p.x + (p.x - q.x) * k, p.y + (p.y - q.y) * k)
            }
        }
        return lines
    }

    /** What is left of a side when a stretch of wall [width] long around [at] is taken away. */
    private fun without(face: Face, at: PlanPoint, angle: Double, width: Double, reach: Double): List<Face> {
        val half = width / 2
        // Most doors are far from most sides.
        val far = half + reach
        if (min(face.a.x, face.b.x) > at.x + far || max(face.a.x, face.b.x) < at.x - far ||
            min(face.a.y, face.b.y) > at.y + far || max(face.a.y, face.b.y) < at.y - far
        ) {
            return listOf(face)
        }
        val a = (face.a - at).turned(-angle)
        val b = (face.b - at).turned(-angle)
        val lo = min(a.x, b.x)
        val hi = max(a.x, b.x)
        if (abs(a.y) > reach || abs(b.y) > reach) return listOf(face)
        if (hi <= -half + 0.002 || lo >= half - 0.002) return listOf(face)
        if (hi - lo < 0.02) return emptyList()
        fun point(x: Double): PlanPoint {
            val t = (x - a.x) / (b.x - a.x)
            return PlanPoint(face.a.x + (face.b.x - face.a.x) * t, face.a.y + (face.b.y - face.a.y) * t)
        }
        val first = if (a.x < b.x) -half else half
        val forward = sign(b.x - a.x)
        return buildList {
            if ((first - a.x) * forward > 0.002) add(Face(face.a, point(first)))
            if ((b.x + first) * forward > 0.002) add(Face(point(-first), face.b))
        }
    }

    /** Joins sides into outlines. Two loose ends across a removed stretch get a flat end. */
    private fun outlines(faces: List<Face>): List<Ring> {
        val starts = HashMap<Long, MutableList<Int>>()
        faces.forEachIndexed { i, face -> starts.getOrPut(key(face.a), ::mutableListOf) += i }
        val used = BooleanArray(faces.size)
        val ended = faces.mapTo(HashSet()) { key(it.b) }
        // A chain with a loose start goes from it, not from its middle.
        val loose = faces.indices.filter { key(faces[it].a) !in ended }
        val rings = mutableListOf<Ring>()
        val open = mutableListOf<List<PlanPoint>>()
        for (first in loose + faces.indices) {
            if (used[first]) continue
            val chain = mutableListOf(faces[first].a)
            var i: Int? = first
            while (i != null) {
                used[i] = true
                chain += faces[i].b
                i = starts[key(faces[i].b)]?.firstOrNull { !used[it] }
            }
            if (key(chain.first()) == key(chain.last())) rings += Ring(chain, 0.0) else open += chain
        }
        while (open.isNotEmpty()) {
            val ring = open.removeAt(open.lastIndex).toMutableList()
            while (true) {
                val next = open.minByOrNull { it.first().distanceTo(ring.last()) } ?: break
                val gap = next.first().distanceTo(ring.last())
                if (gap >= JOINT || gap >= ring.first().distanceTo(ring.last())) break
                open -= next
                ring += next
            }
            val gap = ring.first().distanceTo(ring.last())
            rings += Ring(ring + ring.first(), gap)
        }
        return rings
    }
}
