package dev.alllexey.itmowidgets.feature.map.data.plan

import dev.alllexey.itmowidgets.feature.map.domain.catalog.LoadedPlan
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapBuilding
import dev.alllexey.itmowidgets.feature.map.domain.graph.GraphNode
import dev.alllexey.itmowidgets.feature.map.domain.graph.IndoorGraph
import dev.alllexey.itmowidgets.feature.map.domain.graph.Transition
import dev.alllexey.itmowidgets.feature.map.domain.graph.TransitionType
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanObject
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanPoint
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.feature.map.domain.trip.BuildingPlan
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/**
 * Reads the published files of a building (itmo-map `schema/README.md`). Unknown fields and kinds are kept out of the
 * way, not refused: the editor may publish a new kind of object without an app release. An object shown only for a
 * while (`visibleFrom`, `visibleUntil`) is dropped outside of it.
 */
internal object PlanReader {
    private val json = Json { ignoreUnknownKeys = true }

    /** The objects of the `plan` and `objects` files, without the ones not shown at [now]. */
    suspend fun objects(plan: String, objects: String, types: String, now: Instant): List<PlanObject> = coroutineScope {
        val kinds = kinds(types)
        listOf(plan, objects).map { text ->
            async { json.decodeFromString<List<ObjectJson>>(text).filter { it.isShown(now) }.map { it.toModel(kinds[it.kind]) } }
        }.awaitAll().flatten()
    }

    fun plan(building: MapBuilding, key: String, objects: List<PlanObject>, types: String, graph: String): LoadedPlan =
        LoadedPlan(building, key, objects, BuildingPlan(building.id, rooms(building, objects, types), lazy { graph(building, graph) }))

    /** The places a student may look for, open or go to: named rooms, amenities, seats. */
    fun rooms(building: MapBuilding, objects: List<PlanObject>, types: String): List<MapRoom> {
        val kinds = kinds(types)
        val names = objects.filter { it.kind == PlanObject.ROOM }.associate { it.id to (it.name.takeIf(String::isNotBlank) ?: it.title) }
        return objects.filter(::isPlace).map { o ->
            o.toRoom(building, kinds[o.kind]?.name?.takeIf(String::isNotBlank), inRoom = o.room?.takeIf { o.kind == PlanObject.SEAT }?.let(names::get))
        }
    }

    private fun isPlace(o: PlanObject): Boolean = when {
        o.kind in NEVER_PLACES || o.isVoid -> false
        o.name.isNotBlank() || o.title != null || o.isuRoomId != null -> true
        o.kind == PlanObject.ROOM || o.kind == PlanObject.CORRIDOR -> o.use != null && o.use !in PLAIN_USES
        else -> o.kind !in NAMED_ONLY
    }

    private fun PlanObject.toRoom(building: MapBuilding, typeName: String?, inRoom: String?): MapRoom {
        val at = building.frame.toMap(at)
        val numbered = title != null || NUMBER.matches(name.trim())
        return MapRoom(
            id = id,
            buildingId = building.id,
            level = level,
            category = category ?: if (kind == PlanObject.ROOM || kind == PlanObject.CORRIDOR) kind else MapRoom.POINT,
            kind = use ?: KIND_USES[kind] ?: kind,
            name = title ?: name.takeIf(String::isNotBlank),
            number = name.takeIf { numbered && it.isNotBlank() },
            isuRoomId = isuRoomId,
            longitude = at.longitude,
            latitude = at.latitude,
            typeName = typeName,
            aliases = aliases,
            inRoom = inRoom,
        )
    }

    /** The ways between the places, the largest file: a map nobody asks for a route never reads it. Unreadable, it has none. */
    private fun graph(building: MapBuilding, text: String): IndoorGraph {
        val file = try {
            json.decodeFromString<GraphJson>(text)
        } catch (error: SerializationException) {
            return IndoorGraph(emptyList())
        }
        val edges = file.edges.groupBy { it.from }
        return IndoorGraph(
            file.nodes.map { node ->
                val at = building.frame.toMap(PlanPoint(node.x, node.y))
                GraphNode(
                    id = node.id,
                    areaId = node.`object`,
                    level = node.level,
                    longitude = at.longitude,
                    latitude = at.latitude,
                    private = node.private,
                    transitions = edges[node.id].orEmpty().map { it.toModel() },
                )
            },
        )
    }

    private fun kinds(text: String): Map<String, KindJson> = json.decodeFromString(text)

    @Serializable
    private class PointJson(val x: Double, val y: Double) {
        fun toModel() = PlanPoint(x, y)
    }

    @Serializable
    private class BookingJson(val target: Long, val confirmed: Boolean = false)

    @Serializable
    private class ObjectJson(
        val id: String,
        val kind: String,
        val level: Int,
        val name: String = "",
        val isu: String? = null,
        val room: String? = null,
        val x: Double,
        val y: Double,
        val w: Double? = null,
        val h: Double? = null,
        val angle: Double = 0.0,
        val polygon: List<PointJson> = emptyList(),
        val booking: BookingJson? = null,
        val props: Map<String, String> = emptyMap(),
    ) {
        fun isShown(now: Instant): Boolean {
            val from = props["visibleFrom"]?.let(Instant::parseOrNull)
            val until = props["visibleUntil"]?.let(Instant::parseOrNull)
            return (from == null || from <= now) && (until == null || until > now)
        }

        fun toModel(type: KindJson?) = PlanObject(
            id = id,
            kind = kind,
            level = level,
            name = name.trim(),
            at = PlanPoint(x, y),
            title = props["title"]?.trim()?.takeIf { it.isNotEmpty() && it != name.trim() },
            category = props["class"],
            use = props["subclass"],
            aliases = listOfNotNull(props["aliases"], props["name:en"]) + type?.aliases.orEmpty(),
            // A seat is booked as a room of its own; until an editor confirms which one, it is only furniture.
            isuRoomId = booking?.takeIf { it.confirmed }?.target ?: isu?.toLongOrNull(),
            room = room,
            width = w,
            height = h,
            angle = angle,
            polygon = polygon.map { it.toModel() },
            isRight = props["side"] == "right" || props["swing"] == "right",
        )
    }

    @Serializable
    private class KindJson(val name: String = "", val aliases: List<String> = emptyList())

    @Serializable
    private class GraphJson(val nodes: List<NodeJson>, val edges: List<EdgeJson>)

    @Serializable
    private class NodeJson(
        val id: String,
        val level: Int,
        val x: Double,
        val y: Double,
        val `object`: String? = null,
        val private: Boolean = false,
    )

    @Serializable
    private class EdgeJson(
        val from: String,
        val to: String,
        val kind: String,
        val distance: Double,
        val weight: Double = 1.0,
        val until: String? = null,
    ) {
        fun toModel() = Transition(
            to = to,
            distance = distance,
            type = when (kind) {
                "stairs" -> TransitionType.STAIRS
                "yard" -> TransitionType.YARD
                "lift" -> TransitionType.LIFT
                else -> TransitionType.STRAIGHT
            },
            weight = weight,
            // A closure that cannot be read must not make a passage walkable.
            closedUntil = until?.let { Instant.parseOrNull(it) ?: Instant.DISTANT_FUTURE },
        )
    }

    private val NEVER_PLACES = setOf(PlanObject.WALL, PlanObject.DOOR, PlanObject.CHAIR, PlanObject.DESK)
    /** Say nothing without a name of their own. */
    private val NAMED_ONLY = setOf(PlanObject.SEAT, "poi")
    private val PLAIN_USES = setOf("unspecified", "education", "office", "corridor", "meetingroom")
    /** Kinds of the editor that ITMO's plans know as a use of a room or a point. */
    private val KIND_USES = mapOf("cooler" to "drinking_water", "aid" to "first_aid_kit", "toilet" to "restroom", "lift" to "elevator", "food" to "food")
    /** `2403`, `1503/3`, `1216/0 (усл)`, `201 (составное)`. */
    private val NUMBER = Regex("""\d\S{0,12}(\s*\(.*\))?""")
}
