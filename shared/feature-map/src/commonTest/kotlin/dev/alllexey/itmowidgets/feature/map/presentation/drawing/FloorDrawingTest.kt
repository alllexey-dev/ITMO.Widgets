package dev.alllexey.itmowidgets.feature.map.presentation.drawing

import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanObject
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanPoint
import dev.alllexey.itmowidgets.feature.map.presentation.PlaceLook
import dev.alllexey.itmowidgets.feature.map.presentation.PlanSamples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class FloorDrawingTest {
    private val plan = PlanSamples.plan
    private val floor = FloorDrawer(plan).draw(3)

    private fun properties(geoJson: String): List<JsonObject> =
        Json.parseToJsonElement(geoJson).jsonObject.getValue("features").jsonArray.map { it.jsonObject.getValue("properties").jsonObject }

    private fun JsonObject.text(key: String): String? = get(key)?.jsonPrimitive?.content

    @Test
    fun roomsAreColouredByWhatTheyAreForOverTheCorridors() {
        val areas = properties(floor.areas)

        assertEquals("hall", areas.first().text("c"))
        assertEquals(setOf("hall", "study", "wc", "room", "food"), areas.mapNotNull { it.text("c") }.toSet())
    }

    @Test
    fun anAmenityIsAMarkAndARoomIsItsNumber() {
        val labels = properties(floor.labels)

        assertEquals("toilet_female", labels.single { it.text("id") == "bottom-0" }.text("m"))
        val room = labels.single { it.text("id") == "top-0" }
        assertEquals(listOf("name", "2401"), listOf(room.text("t"), room.text("n")))
        assertEquals((1..6).map { "$it" }, labels.filter { it.text("t") == "seat" }.map { it.text("n") })
    }

    @Test
    fun everyLabelHasALayerAndEveryMarkAnImage() {
        properties(floor.labels).filter { it.text("t") != "seat" }.forEach { label ->
            val zooms = if (label.text("t") == "mark") FloorDrawer.MARK_ZOOMS else FloorDrawer.NAME_ZOOMS
            assertTrue(label.text("z")!!.toDouble() in zooms, "$label")
            label.text("m")?.let { assertTrue(it in PlaceLook.MARKS, it) }
        }
    }

    @Test
    fun aFloorIsDrawnOnce() {
        val drawer = FloorDrawer(plan)

        assertTrue(drawer.draw(3) === drawer.draw(3))
        assertEquals("sample/3", drawer.draw(3).key)
    }

    @Test
    fun aFingerHitsAMarkARoomOrNothing() {
        val tap = PlanTap(plan)
        fun at(x: Double, y: Double, zoom: Double = 20.0) = tap.roomAt(3, plan.building.frame.toMap(PlanPoint(x, y)), zoom)?.id

        assertEquals("top-0", at(4.0, -5.0))
        assertEquals("seat-0", at(18.1, -6.2, zoom = 21.0))
        // Seats are not drawn from afar, so a finger means the room.
        assertEquals("top-2", at(18.1, -6.2, zoom = 18.0))
        assertNull(at(18.0, 0.0), "a plain corridor is no place")
        assertNull(tap.roomAt(3, MapPoint(31.0, 60.0), 20.0))
        assertNull(tap.roomAt(0, plan.building.frame.toMap(PlanPoint(4.0, -5.0)), 20.0), "another floor")
    }

    @Test
    fun theChosenPlaceIsOutlinedOnItsFloorOnly() {
        val room = plan.plan.room("top-0")

        assertEquals(listOf("area", "name"), properties(OverlayDrawer.selection(plan, room, 3)).map { it.text("t") })
        assertEquals(GeoJson.EMPTY, OverlayDrawer.selection(plan, room, 0))
        assertEquals(GeoJson.EMPTY, OverlayDrawer.selection(plan, null, 3))
        assertEquals(GeoJson.EMPTY, OverlayDrawer.route(null, 3, null))
    }

    @Test
    fun textIsEscapedAndCoordinatesArePlainNumbers() {
        val json = GeoJson().apply { point(MapPoint(30.3, -0.5), "n" to "a\"b\\c\nd", "x" to null) }.build()

        assertTrue("[30.30000000,-0.50000000]" in json)
        assertEquals("a\"b\\c\nd", properties(json).single().text("n"))
        assertEquals(setOf("n"), properties(json).single().keys)
    }

    @Test
    fun namesLoseTheServiceMarksAndBreakAtSpaces() {
        assertEquals("1216/0", LabelText.clean("1216/0 (усл)"))
        assertEquals("Lemon\nClassroom", LabelText.wrap("Lemon Classroom", 9))
        assertTrue(LabelText.isCorridor("2 этаж"))
        assertEquals(listOf(1, 4, -1), listOf(0, 3, -1).map(::floorNumber))
    }

    @Test
    fun aVoidIsNoFloorToStandOn() {
        val hole = PlanObject("v", PlanObject.ROOM, 0, "Атриум", PlanPoint(0.0, 0.0), use = "opentobelow")

        assertEquals(PlaceLook.VOID_FLOOR, PlaceLook.floor(hole))
    }
}
