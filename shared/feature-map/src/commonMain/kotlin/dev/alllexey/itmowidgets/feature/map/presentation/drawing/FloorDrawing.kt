package dev.alllexey.itmowidgets.feature.map.presentation.drawing

import dev.alllexey.itmowidgets.feature.map.domain.catalog.LoadedPlan
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanBox
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanObject
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanPoint
import dev.alllexey.itmowidgets.feature.map.domain.plan.WallOutlines
import dev.alllexey.itmowidgets.feature.map.presentation.PlaceLook
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One floor ready to draw: a GeoJSON text for each source of `CampusMapStyle`. Equal [key]s are the same drawing, so a
 * map view hands the sources over only when it changes.
 */
class FloorDrawing(
    val key: String,
    /** The floors of rooms and corridors, `c` their colour. */
    val areas: String,
    /** Solid walls with doorways. */
    val walls: String,
    /** Desks, chairs and doors, `t` what it is. */
    val things: String,
    /** Names, marks and seat numbers, `t` which of them and `z` the zoom it shows up from; `g` is the turn a mark's name comes in. */
    val labels: String,
)

/** Draws floors of a plan, each once. Heavy: off the main thread, one call at a time. */
internal class FloorDrawer(private val plan: LoadedPlan) {
    private val frame = plan.building.frame
    private val scale = PlanScale(plan.building.center.latitude)

    private val drawn = HashMap<Int, FloorDrawing>()

    fun draw(level: Int): FloorDrawing = drawn.getOrPut(level) {
        val objects = plan.floor(level)
        FloorDrawing(
            key = "${plan.key}/$level",
            areas = areas(objects),
            walls = walls(objects),
            things = things(objects),
            labels = labels(objects),
        )
    }

    private fun map(points: List<PlanPoint>): List<MapPoint> = points.map(frame::toMap)

    private fun areas(objects: List<PlanObject>) = GeoJson().apply {
        // Corridors under the rooms they reach into.
        objects.filter { it.isArea }.sortedBy { it.kind == PlanObject.ROOM }.forEach { o ->
            polygon(listOf(map(o.corners())), "id" to o.id, "c" to PlaceLook.floor(o))
        }
    }.build()

    private fun walls(objects: List<PlanObject>) = GeoJson().apply {
        WallOutlines.of(objects).forEach { wall -> polygon((listOf(wall.outline) + wall.holes).map(::map)) }
    }.build()

    private fun things(objects: List<PlanObject>) = GeoJson().apply {
        objects.forEach { o ->
            when (o.kind) {
                PlanObject.DESK -> polygon(listOf(map(o.rounded(0.075))), "t" to "desk")
                PlanObject.CHAIR -> polygon(listOf(map(o.rounded(0.16))), "t" to "chair")
                PlanObject.SEAT -> chair(o).forEach { polygon(listOf(map(it)), "t" to "chair") }
                PlanObject.DOOR -> {
                    val width = o.width ?: 0.9
                    fun at(x: Double, y: Double) = frame.toMap(PlanPoint(if (o.isRight) -x else x, y).turned(o.angle) + o.at)
                    polygon(listOf(listOf(at(-width / 2, -0.12), at(width / 2, -0.12), at(width / 2, 0.12), at(-width / 2, 0.12))), "t" to "door")
                    // The leaf and the quarter circle it sweeps.
                    val sweep = (0..ARC_STEPS).map { step ->
                        val angle = PI / 2 * step / ARC_STEPS
                        at(-width / 2 + width * sin(angle), -width * cos(angle))
                    }
                    line(listOf(at(-width / 2, 0.0)) + sweep, "t" to "swing")
                }
            }
        }
    }.build()

    /** The chair of a seat stands off its place at the desk: the cushion and the back. */
    private fun chair(o: PlanObject): List<List<PlanPoint>> {
        val sign = if (o.isRight) 1 else -1
        val edge = (o.width ?: 0.6) / 2 + 0.11
        fun part(left: Double, top: Double, width: Double, height: Double, radius: Double) =
            roundedBox(left + width / 2, top + height / 2, width, height, radius)
                .map { PlanPoint(sign * (it.x + edge), it.y).turned(o.angle) + o.at }
        return listOf(part(-0.12, -0.22, 0.36, 0.44, 0.1), part(0.18, -0.21, 0.095, 0.42, 0.045))
    }

    private fun PlanObject.rounded(radius: Double): List<PlanPoint> =
        if (polygon.isNotEmpty()) polygon else roundedBox(0.0, 0.0, width ?: 0.6, height ?: 0.6, radius).map { it.turned(angle) + at }

    private fun roundedBox(x: Double, y: Double, width: Double, height: Double, radius: Double): List<PlanPoint> {
        val r = min(radius, min(width, height) / 2)
        return listOf(1 to 1, -1 to 1, -1 to -1, 1 to -1).flatMapIndexed { quarter, (sx, sy) ->
            (0..CORNER_STEPS).map { step ->
                val angle = PI / 2 * (quarter + step.toDouble() / CORNER_STEPS)
                PlanPoint(x + sx * (width / 2 - r) + r * cos(angle), y + sy * (height / 2 - r) + r * sin(angle))
            }
        }
    }

    private fun labels(objects: List<PlanObject>) = GeoJson().apply {
        objects.forEach { o ->
            val look = PlaceLook.ofObject(o)
            when {
                o.isVoid || o.kind in SILENT -> Unit
                o.kind == PlanObject.SEAT ->
                    if (o.name.isNotBlank()) point(frame.toMap(o.at), "id" to o.id, "t" to "seat", "n" to LabelText.clean(o.name))
                look != null -> mark(o, look)
                else -> name(o)
            }
        }
    }.build()

    private fun GeoJson.mark(o: PlanObject, look: PlaceLook) {
        val number = o.title != null || LabelText.isNumber(o.name)
        val name = LabelText.wrap(LabelText.clean((if (number) o.title ?: o.name.takeUnless { look.isToilet } else o.name).orEmpty()), MARK_LINE)
        // Next to a mark that says it all a name is noise until there is room for it.
        val tier = when {
            look.isToilet -> 2
            look.isLandmark -> 0
            else -> 1
        }
        point(
            frame.toMap(o.at),
            "id" to o.id,
            "t" to "mark",
            "m" to look.mark,
            "n" to name,
            "z" to bucket(look.scale, MARK_ZOOMS),
            "g" to tier,
            "k" to -look.priority - min(18.0, sqrt(size(o).let { it.width * it.height })),
        )
    }

    private val PlaceLook.isToilet: Boolean get() = floor == "wc"

    private fun GeoJson.name(o: PlanObject) {
        val name = LabelText.clean(o.name.ifBlank { o.title.orEmpty() })
        if (name.isEmpty() || o.kind == PlanObject.CORRIDOR && LabelText.isCorridor(name)) return
        val box = size(o)
        // A corridor known only by its point has nothing to fit into.
        val isLoose = o.polygon.isEmpty()
        val fitted = if (isLoose) LabelText.wrap(name, MARK_LINE) to 7.0 else fit(name, box, 0.0, if (LabelText.isNumber(name)) 0.0 else 6.0)
        val (text, needed) = fitted ?: return
        point(frame.toMap(o.at), "id" to o.id, "t" to "name", "n" to text, "z" to bucket(needed, NAME_ZOOMS), "k" to -box.width)
        val title = o.title?.let(LabelText::clean)?.takeIf { it.isNotEmpty() && it != name } ?: return
        val (sub, subNeeded) = fit(title, box, SUB_SPACE, 10.0) ?: return
        point(frame.toMap(o.at), "id" to o.id, "t" to "sub", "n" to sub, "z" to bucket(maxOf(needed, subNeeded), NAME_ZOOMS), "k" to -box.width)
    }

    private fun size(o: PlanObject): PlanBox = PlanBox.of(o.corners().map(frame::upright))

    /** The text broken into the lines that fit [box] from the smallest scale, and that scale; null when none does. */
    private fun fit(text: String, box: PlanBox, reserved: Double, least: Double): Pair<String, Double>? =
        LINE_LENGTHS.map { LabelText.wrap(text, it) }.distinct().mapNotNull { lines ->
            val count = lines.count { it == '\n' } + 1
            val longest = lines.split('\n').maxOf { it.length }
            SCALES.firstOrNull { s ->
                val font = LabelText.size(s)
                s >= least && longest * font * LETTER + 4 <= box.width * s && count * font * 1.25 + 2 + reserved <= box.height * s
            }?.let { lines to it }
        }.minByOrNull { it.second }

    /** The first zoom of the style's layers that is close enough. */
    private fun bucket(pointsPerMetre: Double, zooms: List<Double>): Double {
        val zoom = if (pointsPerMetre <= 0) 0.0 else scale.zoom(pointsPerMetre)
        return zooms.firstOrNull { it >= zoom - 0.05 } ?: zooms.last()
    }

    private val PlanObject.isArea: Boolean get() = (kind == PlanObject.ROOM || kind == PlanObject.CORRIDOR) && polygon.size > 2

    companion object {
        /** The zooms names show up from; a layer each (`CampusMapStyle`). */
        val NAME_ZOOMS: List<Double> = listOf(16.0, 16.5, 17.0, 17.5, 18.0, 18.5, 19.0, 19.5, 20.0, 20.5, 21.0)
        val MARK_ZOOMS: List<Double> = listOf(0.0, 15.6, 17.1, 18.1)
        private val SILENT = setOf(PlanObject.WALL, PlanObject.DOOR, PlanObject.DESK, PlanObject.CHAIR)
        private val LINE_LENGTHS = listOf(100, 18, 13, 9)
        private val SCALES = generateSequence(1.5) { it * 1.12 }.takeWhile { it < 70 }.toList()
        private const val LETTER = 0.62
        private const val SUB_SPACE = 30.0
        private const val MARK_LINE = 16
        private const val ARC_STEPS = 6
        private const val CORNER_STEPS = 3
    }
}
