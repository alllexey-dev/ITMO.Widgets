package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.feature.map.presentation.drawing.FloorDrawer
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.LabelText
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.PlanScale
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.PlanTap
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * The MapLibre style of both platforms (docs/features/map.md "Drawing"), the look of the web map: calm rooms, colour
 * only for places of interest, solid walls that stand up when the plan is close. It knows no building: the sources
 * start empty and a view fills them from a [MapScene], so a floor or a building changes without loading a style.
 */
object CampusMapStyle {
    const val AREAS = "areas"
    const val WALLS = "walls"
    const val THINGS = "things"
    const val LABELS = "labels"
    const val MATCHES = "matches"
    const val ROUTE = "route"
    const val SELECTION = "selection"

    /** The PNGs of both platforms, `map_marks/<name>.png`, drawn at [IMAGE_PIXEL_RATIO]. */
    val IMAGES: List<String> = PlaceLook.MARKS + listOf(
        ROUTE_ARROW, ROUTE_EXIT, ROUTE_EXIT + DARK, ROUTE_END, ROUTE_END + DARK,
    )
    const val IMAGE_PIXEL_RATIO: Int = 4

    /** How long labels take to fade, in milliseconds: enough to be soft, too short to see a floor change twice. */
    const val FADE_MILLIS: Int = 120

    /** The colour behind the plan, for the first frame before the style. */
    fun background(dark: Boolean): String = Colors(dark).base

    /** The style for the light or the [dark] theme; [glyphs] is where the bundled `map_glyphs` are, as a MapLibre URL. */
    fun json(dark: Boolean, glyphs: String): String {
        val colors = Colors(dark)
        return buildJsonObject {
            put("version", 8)
            put("name", "ITMO.Widgets")
            put("glyphs", glyphs)
            putJsonObject("transition") {
                put("duration", FADE_MILLIS)
                put("delay", 0)
            }
            putJsonObject("light") {
                put("anchor", "map")
                put("color", "#ffffff")
                put("intensity", if (dark) 0.35 else 0.22)
                put("position", list(1.4, 200, 28))
            }
            putJsonObject("sources") {
                listOf(AREAS, WALLS, THINGS, LABELS, MATCHES, ROUTE, SELECTION).forEach { id ->
                    putJsonObject(id) {
                        put("type", "geojson")
                        put("data", buildJsonObject {
                            put("type", "FeatureCollection")
                            put("features", JsonArray(emptyList()))
                        })
                        // Metres matter here: the default simplification rounds the corners of doorways.
                        put("maxzoom", 20)
                        put("tolerance", 0.1)
                        put("buffer", if (id == LABELS || id == MATCHES || id == SELECTION) 64 else 16)
                    }
                }
            }
            put("layers", JsonArray(layers(colors, dark)))
        }.toString()
    }

    private fun layers(c: Colors, dark: Boolean): List<JsonObject> = buildList {
        add(layer("base", "background", paint = mapOf("background-color" to c.base)))
        add(layer("floor", "fill", AREAS, paint = mapOf("fill-color" to c.floor())))
        add(layer("match_area", "fill", MATCHES, kind("area"), paint = mapOf("fill-color" to c.route, "fill-opacity" to 0.13)))
        add(layer("chosen_area", "fill", SELECTION, kind("area"), paint = mapOf("fill-color" to c.route, "fill-opacity" to 0.1)))
        things(c)
        walls(c)
        add(
            layer(
                "match_rim", "line", MATCHES, kind("area"), layout = ROUND,
                paint = mapOf("line-color" to c.route, "line-width" to 1.8, "line-opacity" to 0.75),
            ),
        )
        add(layer("chosen_rim", "line", SELECTION, kind("area"), layout = ROUND, paint = mapOf("line-color" to c.route, "line-width" to 2.75)))
        routeLines(c)
        names(c)
        seats(c)
        marks(c)
        routePoints(c, dark)
        chosen(c)
    }

    private fun MutableList<JsonObject>.things(c: Colors) {
        add(layer("door", "fill", THINGS, kind("door"), minZoom = zoomAt(3.5), paint = mapOf("fill-color" to c.hall)))
        add(
            layer(
                "swing", "line", THINGS, kind("swing"), minZoom = zoomAt(12.0),
                paint = mapOf("line-color" to c.edge, "line-width" to metres(0.025, least = 0.6)),
            ),
        )
        val furniture = zoomAt(PlanTap.SEATS_SCALE)
        add(layer("chair", "fill", THINGS, kind("chair"), minZoom = furniture, paint = mapOf("fill-color" to c.chair, "fill-outline-color" to c.chairLine)))
        add(layer("desk", "fill", THINGS, kind("desk"), minZoom = furniture, paint = mapOf("fill-color" to c.desk)))
        add(layer("desk_line", "line", THINGS, kind("desk"), minZoom = furniture, paint = mapOf("line-color" to c.deskLine, "line-width" to 1)))
    }

    /** Flat from afar, 1.2 m high close by: a cap over sides of their own colour, so the plan stays readable. */
    private fun MutableList<JsonObject>.walls(c: Colors) {
        val low = zoomAt(WALLS_FLAT_SCALE)
        val high = zoomAt(WALLS_HIGH_SCALE)
        fun rise(height: Double) = list("interpolate", list("linear"), list("zoom"), low, 0, high, height)
        add(layer("wall", "fill", WALLS, paint = mapOf("fill-color" to byZoom(low - 0.5, c.edge, low, c.wallTop))))
        // Thin walls keep a visible line on the overview.
        add(
            layer(
                "wall_line", "line", WALLS, maxZoom = low,
                paint = mapOf("line-color" to byZoom(low - 0.5, c.edge, low, c.wallTop), "line-width" to byZoom(zoomAt(4.0), 0.9, low, 0.1)),
            ),
        )
        add(
            layer(
                "wall_side", "fill-extrusion", WALLS, minZoom = low,
                paint = mapOf("fill-extrusion-color" to c.wallSide, "fill-extrusion-height" to rise(WALL_HEIGHT - CAP), "fill-extrusion-vertical-gradient" to false),
            ),
        )
        add(
            layer(
                "wall_top", "fill-extrusion", WALLS, minZoom = low,
                paint = mapOf(
                    "fill-extrusion-color" to c.wallTop,
                    "fill-extrusion-base" to rise(WALL_HEIGHT - CAP),
                    "fill-extrusion-height" to rise(WALL_HEIGHT),
                    "fill-extrusion-vertical-gradient" to false,
                ),
            ),
        )
    }

    private fun MutableList<JsonObject>.routeLines(c: Colors) {
        val line = list("==", list("geometry-type"), "LineString")
        fun part(id: String, current: Boolean, color: String, width: Double, opacity: Double) = layer(
            id, "line", ROUTE, list("all", line, list("==", list("get", "cur"), current)), layout = ROUND,
            paint = mapOf("line-color" to color, "line-width" to width, "line-opacity" to opacity),
        )
        add(part("route_rest_casing", current = false, c.keyline, 7.0, 0.7))
        add(part("route_rest", current = false, c.route, 4.0, 0.4))
        add(part("route_casing", current = true, c.keyline, 9.0, 1.0))
        add(part("route_line", current = true, c.route, 5.5, 1.0))
        add(
            layer(
                "route_arrows", "symbol", ROUTE, list("all", line, list("==", list("get", "cur"), true)),
                layout = mapOf(
                    "symbol-placement" to "line", "symbol-spacing" to 64, "icon-image" to ROUTE_ARROW,
                    "icon-allow-overlap" to true, "icon-ignore-placement" to true, "icon-rotation-alignment" to "map",
                ),
            ),
        )
    }

    /** Names of rooms: a layer for every zoom one starts to fit its room at, the title of a numbered room under it. */
    private fun MutableList<JsonObject>.names(c: Colors) {
        FloorDrawer.NAME_ZOOMS.forEach { zoom ->
            add(
                label(
                    "sub_$zoom", LABELS, list("all", kind("sub"), list("==", list("get", "z"), zoom)), zoom, c, color = c.muted,
                    layout = mapOf("text-size" to 12, "text-offset" to list(0, 0.75), "text-anchor" to "top"),
                ),
            )
        }
        FloorDrawer.NAME_ZOOMS.forEach { zoom ->
            add(label("name_$zoom", LABELS, list("all", kind("name"), list("==", list("get", "z"), zoom)), zoom, c, layout = mapOf("text-size" to TEXT_SIZE)))
        }
    }

    private fun MutableList<JsonObject>.seats(c: Colors) {
        val from = zoomAt(PlanTap.SEATS_SCALE)
        fun seat(id: String, source: String, color: String, line: String, text: String, extra: Double) {
            add(
                layer(
                    id, "circle", source, kind("seat"), minZoom = if (source == LABELS) from else null,
                    paint = mapOf("circle-color" to color, "circle-radius" to seatRadius(extra), "circle-stroke-color" to line, "circle-stroke-width" to 1.4),
                ),
            )
            add(
                layer(
                    "${id}_number", "symbol", source, kind("seat"), minZoom = if (source == LABELS) from else null,
                    layout = mapOf(
                        "text-field" to list("get", "n"), "text-font" to list(FONT), "text-size" to byZoom(from, 9, zoomAt(45.0), 14),
                        "text-allow-overlap" to true, "text-ignore-placement" to true,
                    ),
                    paint = mapOf("text-color" to text),
                ),
            )
        }
        seat("seat", LABELS, c.seat, c.chairLine, c.label, extra = 0.0)
        seat("match_seat", MATCHES, c.seat, c.route, c.route, extra = 1.0)
        seat("chosen_seat", SELECTION, c.route, c.keyline, c.keyline, extra = 3.0)
    }

    /** Marks of places, the more important the earlier; the name joins when there is room. */
    private fun MutableList<JsonObject>.marks(c: Colors) {
        val name = list("get", "n")
        val tier = list("get", "g")
        val names = list(
            "step", list("zoom"), "",
            zoomAt(2.0), list("case", list("==", tier, 0), name, ""),
            zoomAt(13.0), list("case", list("<=", tier, 1), name, ""),
            zoomAt(32.0), name,
        )
        FloorDrawer.MARK_ZOOMS.reversed().forEach { zoom ->
            add(
                label(
                    "mark_$zoom", LABELS, list("all", kind("mark"), list("==", list("get", "z"), zoom)), zoom, c, text = names,
                    layout = MARK + mapOf("text-size" to TEXT_SIZE, "icon-size" to MARK_SIZE),
                ),
            )
        }
        add(
            label(
                "match_mark", MATCHES, kind("mark"), null, c,
                layout = MARK + mapOf("text-size" to TEXT_SIZE, "icon-size" to byZoom(17.0, 0.95, 19.0, 1.15), "icon-allow-overlap" to true),
            ),
        )
    }

    private fun MutableList<JsonObject>.routePoints(c: Colors, dark: Boolean) {
        val suffix = if (dark) DARK else ""
        fun point(id: String, type: String, image: String?, color: String, offset: Double) = layer(
            id, "symbol", ROUTE, kind(type),
            layout = mapOf(
                "text-field" to list("get", "n"), "text-font" to list(FONT), "text-size" to 14, "text-offset" to list(0, offset),
                "text-allow-overlap" to true, "icon-allow-overlap" to true,
            ) + image?.let { mapOf("icon-image" to it + suffix, "icon-anchor" to if (type == "end") "bottom" else "center") }.orEmpty(),
            paint = mapOf("text-color" to color),
        )
        add(
            layer(
                "route_start", "circle", ROUTE, kind("start"),
                paint = mapOf("circle-radius" to 12, "circle-color" to c.keyline, "circle-stroke-color" to c.route, "circle-stroke-width" to 3),
            ),
        )
        add(point("route_start_letter", "start", null, c.route, 0.0))
        add(point("route_exit", "exit", ROUTE_EXIT, c.keyline, 0.0))
        add(point("route_end", "end", ROUTE_END, c.keyline, -1.75))
    }

    /** The chosen place is told whatever is around it. */
    private fun MutableList<JsonObject>.chosen(c: Colors) {
        val always = mapOf("text-allow-overlap" to true, "icon-allow-overlap" to true)
        add(label("chosen_name", SELECTION, kind("name"), null, c, color = c.route, layout = always + mapOf("text-size" to 16)))
        add(
            label(
                "chosen_mark", SELECTION, kind("mark"), null, c, color = c.route,
                layout = MARK + always + mapOf("text-size" to 15, "icon-size" to 1.35, "text-offset" to list(0, 1.35)),
            ),
        )
    }

    private fun label(
        id: String,
        source: String,
        filter: JsonElement,
        minZoom: Double?,
        c: Colors,
        text: Any = list("get", "n"),
        color: String = c.label,
        layout: Map<String, Any>,
    ) = layer(
        id, "symbol", source, filter, minZoom,
        layout = mapOf(
            "text-field" to text, "text-font" to list(FONT), "text-max-width" to 100, "text-line-height" to 1.15, "text-padding" to 3,
        ) + (if (source == LABELS) mapOf("symbol-sort-key" to list("get", "k")) else emptyMap()) + layout,
        paint = mapOf("text-color" to color, "text-halo-color" to c.halo, "text-halo-width" to 1.6),
    )

    private fun layer(
        id: String,
        type: String,
        source: String? = null,
        filter: JsonElement? = null,
        minZoom: Double? = null,
        maxZoom: Double? = null,
        layout: Map<String, Any> = emptyMap(),
        paint: Map<String, Any> = emptyMap(),
    ) = buildJsonObject {
        put("id", id)
        put("type", type)
        source?.let { put("source", it) }
        filter?.let { put("filter", it) }
        minZoom?.takeIf { it > 0 }?.let { put("minzoom", it) }
        maxZoom?.let { put("maxzoom", it) }
        if (layout.isNotEmpty()) put("layout", JsonObject(layout.mapValues { (_, value) -> json(value) }))
        if (paint.isNotEmpty()) put("paint", JsonObject(paint.mapValues { (_, value) -> json(value) }))
    }

    private fun kind(type: String) = list("==", list("get", "t"), type)

    private fun list(vararg values: Any): JsonArray = JsonArray(values.map(::json))

    private fun json(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map(::json))
        else -> JsonPrimitive(value.toString())
    }

    private fun byZoom(from: Double, a: Any, to: Double, b: Any) = list("interpolate", list("linear"), list("zoom"), from, a, to, b)

    /** A width of [size] metres on the screen, at least [least] points: it doubles with every zoom. */
    private fun metres(size: Double, least: Double): JsonArray = list(
        "interpolate", list("exponential", 2), list("zoom"),
        zoomAt(least / size), least, zoomAt(least / size) + 8, least * 256,
    )

    /** A seat's number stands on its place at the desk: 0.32 m, but readable. */
    private fun seatRadius(extra: Double) = byZoom(zoomAt(24.6), 7.8 + extra, zoomAt(53.6), 17 + extra)

    private val SCALE = PlanScale(LATITUDE)

    private fun zoomAt(pointsPerMetre: Double): Double = SCALE.zoom(pointsPerMetre)

    /** Kept in step with [LabelText.size], which decides from what zoom a name fits its room. */
    private val TEXT_SIZE: JsonArray = list(
        "interpolate", list("linear"), list("zoom"),
        *listOf(2.0, 5.0, 10.0, 20.0, 36.0).flatMap { s -> listOf(zoomAt(s), LabelText.size(s)) }.toTypedArray(),
    )

    private val MARK_SIZE: JsonArray = byZoom(16.0, 0.82, 18.5, 1.0)

    private val MARK: Map<String, Any> = mapOf(
        "icon-image" to list("get", "m"), "text-anchor" to "top", "text-offset" to list(0, 1.05), "text-optional" to true, "icon-padding" to 2,
    )

    private val ROUND: Map<String, Any> = mapOf("line-join" to "round", "line-cap" to "round")

    private class Colors(dark: Boolean) {
        val base = if (dark) "#121315" else "#eceef0"
        val room = if (dark) "#23262b" else "#f7f8f9"
        val study = if (dark) "#31353d" else "#ffffff"
        val hall = if (dark) "#3d424b" else "#dfe3e8"
        val edge = if (dark) "#626974" else "#b4bbc4"
        val wallTop = if (dark) "#8b94a1" else "#9ea8b4"
        val wallSide = if (dark) "#5d6571" else "#dde2e8"
        val label = if (dark) "#e4e6ea" else "#2b2f35"
        val muted = if (dark) "#a0a6b0" else "#6a717b"
        val halo = if (dark) "rgba(35, 38, 43, 0.85)" else "rgba(247, 248, 249, 0.85)"
        val keyline = if (dark) "#121315" else "#ffffff"
        val desk = if (dark) "#3d4149" else "#e6e9ed"
        val deskLine = if (dark) "#868a90" else "#949aa2"
        val seat = if (dark) "#1e2024" else "#ffffff"
        val chair = if (dark) "#5a606b" else "#cfd5dc"
        val chairLine = if (dark) "#787f8b" else "#a9b1bb"
        val route = if (dark) "#5b9dff" else "#1a6ff0"
        private val floors = mapOf(
            PlaceLook.STUDY_FLOOR to study,
            PlaceLook.HALL_FLOOR to hall,
            PlaceLook.VOID_FLOOR to base,
            "work" to if (dark) "#25302f" else "#eef7f5",
            "food" to if (dark) "#322c26" else "#fcf4ec",
            "wc" to if (dark) "#2a2934" else "#f4f2fb",
            "culture" to if (dark) "#2f2d27" else "#f9f6ee",
            "service" to if (dark) "#262c34" else "#eff5fc",
            "aid" to if (dark) "#32282a" else "#fbf0f0",
        )

        fun floor(): JsonArray = list("match", list("get", "c"), *floors.flatMap { (floor, color) -> listOf(floor, color) }.toTypedArray(), room)
    }

    /** Every building is in Saint Petersburg: a zoom means the same scale everywhere within a thousandth. */
    private const val LATITUDE = 59.94
    private const val FONT = "NotoSansBold"
    private const val ROUTE_ARROW = "route_arrow"
    private const val ROUTE_EXIT = "route_exit"
    private const val ROUTE_END = "route_end"
    private const val DARK = "_dark"
    private const val WALL_HEIGHT = 1.2
    private const val CAP = 0.02
    private const val WALLS_FLAT_SCALE = 11.0
    private const val WALLS_HIGH_SCALE = 22.0
}
