package dev.alllexey.itmowidgets.feature.map.domain.graph

import java.io.File
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The Kotlin router against itmo-map-web's `router.js` (`scripts/map/router-fixtures.mjs`): the same routes node by
 * node, the same traits, parts and lengths. The synthetic graph always runs; ITMO's real graphs run when
 * `CAMPUS_MAP_GRAPHS` (a directory of `<id>.json`) and `CAMPUS_MAP_EXPECTED` (the script's `--graphs` output) are set,
 * since the plans are not committed here. The graphs are in the campus app's format, read the way itmo-map imports them.
 */
class RouterParityTest {

    @Test
    fun `synthetic graph routes match router js`() {
        val cases = json.decodeFromString<List<Case>>(resource("synthetic-routes.json"))
        assertParity(campusGraph(resource("synthetic-graph.json")), cases)
    }

    @Test
    fun `real graphs match router js`() {
        val graphs = System.getenv("CAMPUS_MAP_GRAPHS")
        val expected = System.getenv("CAMPUS_MAP_EXPECTED")
        assumeTrue("CAMPUS_MAP_GRAPHS and CAMPUS_MAP_EXPECTED are not set", graphs != null && expected != null)
        val all = json.decodeFromString<Map<String, List<Case>>>(File(expected!!).readText())
        all.forEach { (building, cases) -> assertParity(campusGraph(File(graphs, "$building.json").readText()), cases) }
    }

    private fun assertParity(graph: IndoorGraph, cases: List<Case>) {
        val router = IndoorRouter(graph)
        // To a place in the yard `router.js` also offers a way that "stays indoors"; the app does not.
        fun isYard(place: Long) = graph.nodeForRoom("$place")?.transitions.orEmpty().let { ways -> ways.isNotEmpty() && ways.all { it.type == TransitionType.YARD } }
        cases.filterNot { isYard(it.from) || isYard(it.to) }.forEach { case ->
            val actual = router.findRoutes("${case.from}", "${case.to}", Instant.DISTANT_PAST).map { route ->
                Expected(
                    key = route.key,
                    characteristics = route.traits.map { TRAIT_NAMES.getValue(it) },
                    parts = route.parts.map { Part(PART_NAMES.getValue(it.type), it.level, it.edges.size) },
                    distance = kotlin.math.floor(route.distance * 1000 + 0.5) / 1000,
                )
            }
            assertEquals("${case.from} -> ${case.to}", case.routes.map { it.sorted() }, actual.map { it.sorted() })
        }
    }

    /** itmo-map `internal/importer/graph.go`: a walk that touches the yard is a way through the yard. */
    private fun campusGraph(text: String): IndoorGraph {
        val features = json.decodeFromString<Collection>(text).features
        val outdoor = features.filter { it.properties.outdoor }.mapTo(HashSet()) { it.properties.id }
        return IndoorGraph(
            features.map { feature ->
                val node = feature.properties
                GraphNode(
                    id = "${node.id}",
                    areaId = "${node.area}",
                    level = node.level,
                    longitude = feature.geometry.coordinates[0],
                    latitude = feature.geometry.coordinates[1],
                    private = node.access == "private",
                    transitions = node.transitions.map {
                        val type = when {
                            it.type == "stairs" -> TransitionType.STAIRS
                            node.id in outdoor || it.id in outdoor -> TransitionType.YARD
                            else -> TransitionType.STRAIGHT
                        }
                        Transition("${it.id}", it.distance, type, it.weight)
                    },
                )
            },
        )
    }

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("router/$name")) { "router/$name" }.reader().readText()

    @Serializable
    private data class Case(val from: Long, val to: Long, val routes: List<Expected>)

    @Serializable
    private data class Expected(val key: String, val characteristics: List<String>, val parts: List<Part>, val distance: Double) {
        /** Where the yard begins differs by a step (the door belongs to it in the published plans), so only that it is crossed counts. */
        fun sorted() = copy(
            characteristics = characteristics.sorted(),
            parts = if (parts.any { it.type == "outdoor" }) listOf(Part("outdoor", 0, 0)) else parts,
        )
    }

    @Serializable
    private data class Part(val type: String, val level: Int, val edges: Int)

    @Serializable
    private class Collection(val features: List<Feature>)

    @Serializable
    private class Feature(val geometry: Geometry, val properties: Node)

    @Serializable
    private class Geometry(val coordinates: List<Double>)

    @Serializable
    private class Node(
        val id: Long,
        @SerialName("area_id") val area: Long,
        val level: Int = 0,
        val outdoor: Boolean = false,
        val access: String? = null,
        val transitions: List<Way> = emptyList(),
    )

    @Serializable
    private class Way(val id: Long, val distance: Double, val type: String, val weight: Double = 1.0)

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val TRAIT_NAMES = mapOf(RouteTrait.INDOOR to "indoor", RouteTrait.RECOMMENDED to "recommended")
        val PART_NAMES = mapOf(
            RoutePartType.FLOOR to "floor",
            RoutePartType.STAIRS_UP to "stairsUp",
            RoutePartType.STAIRS_DOWN to "stairsDown",
            RoutePartType.OUTDOOR to "outdoor",
        )
    }
}
