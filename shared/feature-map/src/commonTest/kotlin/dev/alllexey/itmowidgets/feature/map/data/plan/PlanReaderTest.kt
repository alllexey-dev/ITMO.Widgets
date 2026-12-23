package dev.alllexey.itmowidgets.feature.map.data.plan

import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapBuilding
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.graph.TransitionType
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanFrame
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class PlanReaderTest {
    private val now = Instant.parse("2026-12-15T09:00:00Z")
    private val building = MapBuilding(13, "Корпус", PlanFrame(MapPoint(30.3, 59.95), 160.0))

    private suspend fun rooms(vararg objects: String, types: String = "{}"): List<MapRoom> =
        PlanReader.rooms(building, PlanReader.objects("[]", objects.joinToString(",", "[", "]"), types, now), types)

    private fun o(id: String, kind: String, more: String = "") = """{"id":"$id","kind":"$kind","level":0,"x":0,"y":0$more}"""

    @Test
    fun aRoomKeepsItsNumberItsNameAndItsIsuId() = runTest {
        val room = rooms(o("a", "room", ""","name":"1419 ","isu":"77","props":{"class":"room","subclass":"education","title":"Lemon Classroom","aliases":"лимон"}""")).single()

        assertEquals(listOf("1419", "Lemon Classroom", "education"), listOf(room.number, room.name, room.kind))
        assertEquals(77L, room.isuRoomId)
        assertEquals(listOf("лимон"), room.aliases)
    }

    @Test
    fun onlyWhatAStudentMayLookForIsAPlace() = runTest {
        val ids = rooms(
            o("plain", "room", ""","props":{"subclass":"education"}"""),
            o("wc", "room", ""","props":{"subclass":"restroom.male"}"""),
            o("void", "room", ""","name":"Атриум","props":{"subclass":"opentobelow"}"""),
            o("wall", "wall", ""","name":"стена""""),
            o("desk", "desk", ""","name":"1""""),
            o("cooler", "cooler"),
            o("seat", "seat"),
            o("seat7", "seat", ""","name":"7""""),
        ).map { it.id }

        assertEquals(listOf("wc", "cooler", "seat7"), ids)
    }

    @Test
    fun anUnknownKindIsReadWithTheEditorsNameForIt() = runTest {
        val place = rooms(o("x", "vending", ""","colour":"red""""), types = """{"vending":{"name":"Автомат","aliases":["снеки"]}}""").single()

        assertEquals("Автомат", place.typeName)
        assertEquals(listOf("снеки"), place.aliases)
    }

    @Test
    fun aSeatIsBookedOnlyOnceItsRoomIsConfirmed() = runTest {
        val seats = rooms(
            o("a", "seat", ""","name":"1","booking":{"target":501,"confirmed":true}"""),
            o("b", "seat", ""","name":"2","booking":{"target":502}"""),
        )

        assertEquals(listOf(501L, null), seats.map { it.isuRoomId })
    }

    @Test
    fun aSeatKnowsTheRoomItIsIn() = runTest {
        val places = rooms(
            o("quiet", "room", ""","name":"1302""""),
            o("a", "seat", ""","name":"7","room":"quiet""""),
            o("b", "seat", ""","name":"1""""),
        )

        assertEquals(mapOf("quiet" to null, "a" to "1302", "b" to null), places.associate { it.id to it.inRoom })
    }

    @Test
    fun anObjectIsShownOnlyInItsTime() = runTest {
        val ids = rooms(
            o("later", "cooler", ""","props":{"visibleFrom":"2026-12-16T00:00:00Z"}"""),
            o("gone", "cooler", ""","props":{"visibleUntil":"2026-12-15T09:00:00Z"}"""),
            o("today", "cooler", ""","props":{"visibleFrom":"2026-12-15T09:00:00Z","visibleUntil":"2026-12-16T00:00:00Z"}"""),
        ).map { it.id }

        assertEquals(listOf("today"), ids)
    }

    @Test
    fun theGraphIsReadOnlyWhenARouteAsksAndABrokenOneHasNoWays() = runTest {
        val plan = PlanReader.plan(building, "k", emptyList(), "{}", "not json").plan

        assertTrue(plan.graph.nodes.isEmpty())
    }

    @Test
    fun aClosureNobodyCanReadStaysClosed() {
        val graph = """
            {"nodes":[{"id":"a","level":0,"x":0,"y":0},{"id":"b","level":0,"x":1,"y":0,"private":true}],
             "edges":[{"from":"a","to":"b","kind":"yard","distance":1,"until":"2026-12-20T00:00:00Z"},
                      {"from":"a","to":"b","kind":"lift","distance":1,"until":"soon"},{"from":"a","to":"b","kind":"walk","distance":1}]}
        """.trimIndent()
        val read = PlanReader.plan(building, "k", emptyList(), "{}", graph).plan.graph
        val ways = read["a"]!!.transitions

        assertEquals(listOf(TransitionType.YARD, TransitionType.LIFT, TransitionType.STRAIGHT), ways.map { it.type })
        assertEquals(listOf(false, false, true), ways.map { it.isOpen(now) })
        assertTrue(ways[0].isOpen(Instant.parse("2026-12-20T00:00:00Z")))
        assertFalse(ways[1].isOpen(Instant.parse("2099-01-01T00:00:00Z")))
        assertTrue(read["b"]!!.private)
        assertNull(read["b"]!!.areaId)
    }

    @Test
    fun aBuildingTheAppDoesNotKnowGetsANumberOfItsOwn() {
        assertEquals(13, planBuildingId("kron"))
        assertTrue(planBuildingId("new") < 0)
        assertEquals(planBuildingId("new"), planBuildingId("new"))
    }

    @Test
    fun onlyFilesOfThePublishedFolderAreAskedFor() {
        assertTrue(PlanFile("files/${"a1".repeat(32)}.json", "").isValid)
        listOf("../manifest.json", "files/../x.json", "files/abc.json", "https://example.com/x.json").forEach { assertFalse(PlanFile(it, "").isValid, it) }
    }
}
