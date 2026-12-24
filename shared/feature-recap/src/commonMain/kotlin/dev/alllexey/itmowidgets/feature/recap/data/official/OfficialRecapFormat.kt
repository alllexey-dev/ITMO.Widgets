package dev.alllexey.itmowidgets.feature.recap.data.official

import dev.alllexey.itmowidgets.feature.recap.domain.OfficialRecap
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.parseUrl
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The numbers the app reads from ITMO's recap. Each is an animation (Lottie) of its own, drawn for one student: the
 * number is the text of its text layer [layer], the address names it in the parameter `column`.
 */
internal enum class RecapNumber(val column: String, val layer: String) {
    HOURS("hours", "Счётчик часов"),
    PLACE("hours_place", "place"),
    NIGHTS("nights", "count"),
    STREAM_STUDENTS("student_common", "count"),
    BARS_TOTAL("student_bars", "score"),
}

/** Whether [relevant] is an answer of `misc/relevant` at all, with cards or without. */
internal fun isCardList(relevant: JsonElement): Boolean = relevant["result"]["actual"] is JsonArray

/**
 * The addresses of the student's numbers in the answer of `misc/relevant`: the layers of the recap's pages that point
 * to [ANIMATIONS_HOST] over HTTPS. Null when the answer has no recap: before December, after January 20, or for an app
 * version the server calls too old. The addresses carry the student's personal key.
 */
internal fun recapAddresses(relevant: JsonElement): Map<RecapNumber, Url>? {
    val recaps = relevant["result"]["actual"].items().map { item ->
        item["pages"].items()
            .flatMap { page -> page["layers"].items() }
            .mapNotNull { layer -> layer["properties"]["url"].text()?.let(::parseUrl) }
            .filter { it.protocol == URLProtocol.HTTPS && it.host == ANIMATIONS_HOST }
    }
    val addresses = recaps.firstOrNull { it.isNotEmpty() } ?: return null
    return RecapNumber.entries.mapNotNull { number ->
        addresses.firstOrNull { it.parameters["column"] == number.column }?.let { number to it }
    }.toMap()
}

/** The number an [animation] shows when it stands still; null when it has no such text. */
internal fun recapNumber(number: RecapNumber, animation: JsonElement): Double? =
    layers(animation)
        .filter { it["ty"].text() == TEXT_LAYER && it["nm"].text() == number.layer }
        // A counter has a text per keyframe and stops at the last one.
        .mapNotNull { it["t"]["d"]["k"].items().lastOrNull()["s"]["t"].text() }
        .firstNotNullOfOrNull(::numberIn)

internal fun Map<RecapNumber, Double?>.toOfficialRecap() = OfficialRecap(
    hours = this[RecapNumber.HOURS]?.toInt(),
    place = this[RecapNumber.PLACE]?.toInt(),
    nights = this[RecapNumber.NIGHTS]?.toInt(),
    streamStudents = this[RecapNumber.STREAM_STUDENTS]?.toInt(),
    barsTotal = this[RecapNumber.BARS_TOTAL],
)

/** `1047`, `1 047`, `16 раз` and `1354,5` as numbers. */
internal fun numberIn(text: String): Double? =
    NUMBER.find(text)?.value?.filterNot(Char::isWhitespace)?.replace(',', '.')?.toDoubleOrNull()

/** The layers of the composition and of the ones nested in it. */
private fun layers(animation: JsonElement): List<JsonElement> =
    animation["layers"].items() + animation["assets"].items().flatMap { it["layers"].items() }

// ITMO's answers have no contract the app could rely on: a missing or changed part reads as null and never throws.
private operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
private fun JsonElement?.items(): List<JsonElement> = (this as? JsonArray).orEmpty()
private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull

internal const val ANIMATIONS_HOST = "functions.yandexcloud.net"
private const val TEXT_LAYER = "5"

/** Digits, in groups of three when there are spaces between them (plain, non-breaking or narrow), and a fraction. */
private val NUMBER = Regex("""(?:\d{1,3}(?:[ \u00a0\u202f]\d{3})+(?!\d)|\d+)(?:[.,]\d+)?""")
