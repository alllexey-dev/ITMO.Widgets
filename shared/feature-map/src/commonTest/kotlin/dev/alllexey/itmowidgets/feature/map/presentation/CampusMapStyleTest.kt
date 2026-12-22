package dev.alllexey.itmowidgets.feature.map.presentation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class CampusMapStyleTest {
    private fun style(dark: Boolean) = Json.parseToJsonElement(CampusMapStyle.json(dark, GLYPHS)).jsonObject

    private fun layers(dark: Boolean) = style(dark).getValue("layers").jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.content

    @Test
    fun theStyleKnowsNoBuildingAndReadsTheBundledFont() {
        val style = style(dark = false)
        val sources = style.getValue("sources").jsonObject

        assertEquals(GLYPHS, style.text("glyphs"))
        assertTrue(sources.values.all { it.jsonObject.getValue("data").jsonObject.getValue("features").jsonArray.isEmpty() })
        assertTrue(layers(dark = false).mapNotNull { it.text("source") }.all { it in sources })
        val fonts = layers(dark = false).mapNotNull { it["layout"]?.jsonObject?.get("text-font") }.map(JsonElement::toString).toSet()
        assertEquals(1, fonts.size)
    }

    @Test
    fun bothThemesDrawTheSameLayers() {
        assertEquals(layers(dark = false).map { it["id"] to it["filter"] }, layers(dark = true).map { it["id"] to it["filter"] })
        val ids = layers(dark = false).map { it.text("id") }
        assertEquals(ids.distinct(), ids)
        assertTrue(CampusMapStyle.background(dark = false) != CampusMapStyle.background(dark = true))
    }

    @Test
    fun wallsStandUpOnlyCloseBy() {
        val side = layers(dark = false).single { it.text("id") == "wall_side" }
        val height = side.getValue("paint").jsonObject.getValue("fill-extrusion-height").jsonArray

        assertEquals("fill-extrusion", side.text("type"))
        assertEquals(side.text("minzoom"), height[3].jsonPrimitive.content, "they start to rise where they start to be drawn")
        assertEquals("0", height[4].jsonPrimitive.content)
    }

    @Test
    fun theRouteLiesOverTheWallsAndUnderTheChosenPlace() {
        val ids = layers(dark = false).mapNotNull { it.text("id") }

        assertTrue(ids.indexOf("wall_top") < ids.indexOf("route_casing"))
        assertTrue(ids.indexOf("route_casing") < ids.indexOf("route_line"))
        assertTrue(ids.indexOf("route_line") < ids.indexOf("chosen_mark"))
    }

    @Test
    fun everyImageTheStyleNamesIsBundled() {
        listOf(false, true).forEach { dark ->
            val named = layers(dark).mapNotNull { it["layout"]?.jsonObject?.get("icon-image") }
                .mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
            assertTrue(CampusMapStyle.IMAGES.containsAll(named), "$named")
        }
    }

    private companion object {
        const val GLYPHS = "asset://map_glyphs/{fontstack}/{range}.pbf"
    }
}
