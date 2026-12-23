package dev.alllexey.itmowidgets.feature.map.presentation.drawing

import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Writes a GeoJSON collection as text. A floor has thousands of points and both map SDKs take text, so nothing in
 * between is built.
 */
internal class GeoJson {
    private val text = StringBuilder("""{"type":"FeatureCollection","features":[""")
    private var isEmpty = true

    fun point(at: MapPoint, vararg properties: Pair<String, Any?>) = feature("Point", properties) { position(at) }

    fun line(points: List<MapPoint>, vararg properties: Pair<String, Any?>) = feature("LineString", properties) { positions(points) }

    /** A polygon of [rings], the outline first; the last point of a ring is written again as its end. */
    fun polygon(rings: List<List<MapPoint>>, vararg properties: Pair<String, Any?>) = feature("Polygon", properties) {
        text.append('[')
        rings.forEachIndexed { index, ring ->
            if (index > 0) text.append(',')
            positions(ring + ring.first())
        }
        text.append(']')
    }

    fun build(): String = text.toString() + "]}"

    private fun feature(type: String, properties: Array<out Pair<String, Any?>>, coordinates: () -> Unit) {
        if (!isEmpty) text.append(',')
        isEmpty = false
        text.append("""{"type":"Feature","geometry":{"type":"""").append(type).append("""","coordinates":""")
        coordinates()
        text.append("""},"properties":{""")
        var first = true
        for ((key, value) in properties) {
            if (value == null) continue
            if (!first) text.append(',')
            first = false
            quoted(key)
            text.append(':')
            if (value is Number || value is Boolean) text.append(value) else quoted(value.toString())
        }
        text.append("}}")
    }

    private fun positions(points: List<MapPoint>) {
        text.append('[')
        points.forEachIndexed { index, point ->
            if (index > 0) text.append(',')
            position(point)
        }
        text.append(']')
    }

    private fun position(point: MapPoint) {
        text.append('[')
        degrees(point.longitude)
        text.append(',')
        degrees(point.latitude)
        text.append(']')
    }

    /** Eight digits after the point are a millimetre. */
    private fun degrees(value: Double) {
        val scaled = (abs(value) * SCALE).roundToLong()
        if (value < 0) text.append('-')
        text.append(scaled / SCALE_LONG).append('.').append((scaled % SCALE_LONG).toString().padStart(8, '0'))
    }

    private fun quoted(value: String) {
        text.append('"')
        for (char in value) {
            when {
                char == '"' || char == '\\' -> text.append('\\').append(char)
                char == '\n' -> text.append("\\n")
                char < ' ' -> text.append(' ')
                else -> text.append(char)
            }
        }
        text.append('"')
    }

    companion object {
        private const val SCALE = 1e8
        private const val SCALE_LONG = 100_000_000L
        val EMPTY: String = GeoJson().build()
    }
}
