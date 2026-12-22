package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.feature.map.domain.catalog.LoadedPlan
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapBuilding
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.graph.IndoorGraph
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanFrame
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanObject
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanPoint
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.feature.map.domain.trip.BuildingPlan

/** A made-up floor for the previews and the tests: a corridor between two rows of rooms, one of them with desks. */
internal object PlanSamples {
    private const val LEVEL = 3
    private const val DEPTH = 7.0

    private val frame = PlanFrame(MapPoint(30.31, 59.95), bearing = 0.0)

    val plan: LoadedPlan by lazy {
        val top = row("top", y = -1.5 - DEPTH, listOf(9.0 to "2401", 7.0 to "2403", 12.0 to "Lemon Classroom", 8.0 to "2405"), door = -1.5)
        val bottom = row("bottom", y = 1.5, listOf(5.0 to "restroom.female", 5.0 to "stairs", 8.0 to "2402", 10.0 to "2404", 8.0 to "canteen"), door = 1.5)
        val corridor = PlanObject("corridor", PlanObject.CORRIDOR, LEVEL, "", PlanPoint(18.0, 0.0), polygon = box(0.0, -1.5, 36.0, 3.0))
        val objects = top + bottom + corridor + wall("west", 0.0, -1.5, 0.0, 1.5) + wall("east", 36.0, -1.5, 36.0, 1.5) + desks()
        val rooms = objects.filter { (it.kind == PlanObject.ROOM || it.kind == PlanObject.SEAT) }.map { o ->
            val at = frame.toMap(o.at)
            MapRoom(o.id, BUILDING, o.level, o.kind, o.use ?: o.kind, o.title, o.name.takeIf(String::isNotEmpty), null, at.longitude, at.latitude)
        }
        val building = MapBuilding(BUILDING, "Кронверкский пр., 49", frame)
        LoadedPlan(building, "sample", objects, BuildingPlan(BUILDING, rooms, IndoorGraph(emptyList())))
    }

    private fun row(id: String, y: Double, rooms: List<Pair<Double, String>>, door: Double): List<PlanObject> {
        var x = 0.0
        return rooms.flatMapIndexed { index, (width, what) ->
            val left = x
            x += width
            val number = what.first().isDigit() || what.first().isUpperCase()
            listOf(
                PlanObject(
                    "$id-$index", PlanObject.ROOM, LEVEL, if (number) what else "", PlanPoint(left + width / 2, y + DEPTH / 2),
                    use = if (number) "education" else what, polygon = box(left, y, width, DEPTH),
                ),
                PlanObject("$id-door-$index", PlanObject.DOOR, LEVEL, "", PlanPoint(left + 1.5, door), width = 0.9),
            )
        } + rooms.runningFold(0.0) { sum, (width, _) -> sum + width }.map { wall("$id-$it", it, y, it, y + DEPTH) } +
            wall("$id-near", 0.0, door, 36.0, door) + wall("$id-far", 0.0, if (door < 0) y else y + DEPTH, 36.0, if (door < 0) y else y + DEPTH)
    }

    private fun desks(): List<PlanObject> = (0 until 6).flatMap { index ->
        val at = PlanPoint(18.0 + index % 3 * 3.6, -7.0 + index / 3 * 3.0)
        listOf(
            PlanObject("desk-$index", PlanObject.DESK, LEVEL, "", at, width = 1.6, height = 0.8, room = "top-2"),
            PlanObject("seat-$index", PlanObject.SEAT, LEVEL, "${index + 1}", at + PlanPoint(0.0, 0.7), room = "top-2", width = 0.6, height = 0.6, angle = 90.0),
        )
    }

    private fun wall(id: String, x1: Double, y1: Double, x2: Double, y2: Double) =
        PlanObject("wall-$id", PlanObject.WALL, LEVEL, "", PlanPoint(x1, y1), height = 0.25, polygon = listOf(PlanPoint(x1, y1), PlanPoint(x2, y2)))

    private fun box(x: Double, y: Double, width: Double, height: Double) =
        listOf(PlanPoint(x, y), PlanPoint(x + width, y), PlanPoint(x + width, y + height), PlanPoint(x, y + height))

    private const val BUILDING = 13
}
