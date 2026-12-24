package dev.alllexey.itmowidgets.feature.recap.presentation

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** What the page tells the app (docs/features/recap.md, "Bridge"); the page's side is its `app.js`. */
sealed interface RecapMessage {

    /** The page can take the year. Comes again when the page has started itself anew. */
    data object Ready : RecapMessage

    /** The first page is on the screen. */
    data object Drawn : RecapMessage

    /** The files of the page are in the cache ([RecapMessages.AHEAD]). */
    data object Ahead : RecapMessage

    data class Failed(val error: RecapLoadError) : RecapMessage

    /** A file of [size] bytes follows in pieces. */
    data class File(val name: String, val mime: String, val size: Long) : RecapMessage

    /** The next piece of the file, base64. */
    class Piece(val data: String) : RecapMessage

    /** The file is complete: offer it. */
    data object Share : RecapMessage
}

/** The messages of the bridge: JSON objects with a `type`. */
object RecapMessages {

    /** The name of the bridge on the page: `window.itmoRecap` on Android, the message handler on iOS. */
    const val BRIDGE = "itmoRecap"

    /** The page's function iOS hands messages to; Android answers through the bridge itself. */
    const val HEAR = "itmoRecapHear"

    /** The address part that makes the page only fetch its files. */
    const val AHEAD = "#ahead"

    const val NEXT = """{"type":"next"}"""
    const val REFUSED = """{"type":"refused"}"""

    /** The year ([year] is JSON as it is), the system bars over the page, in CSS pixels, and the page's language. */
    fun start(year: String, top: Int, bottom: Int, language: String): String =
        """{"type":"start","year":$year,"top":$top,"bottom":$bottom,"language":"$language"}"""

    /** The share sheet is over; [done] is false also when the app cannot know, then the page keeps the file. */
    fun shared(done: Boolean): String = """{"type":"shared","done":$done}"""

    /** Null for anything that is not a message of the page. */
    fun parse(text: String): RecapMessage? = try {
        val message = Json.parseToJsonElement(text).jsonObject
        when (message.text("type")) {
            "ready" -> RecapMessage.Ready
            "drawn" -> RecapMessage.Drawn
            "ahead" -> RecapMessage.Ahead
            "failed" -> RecapMessage.Failed(
                when (message.text("reason")) {
                    "offline" -> RecapLoadError.OFFLINE
                    "old" -> RecapLoadError.OUTDATED
                    else -> RecapLoadError.BROKEN
                },
            )
            "file" -> RecapMessage.File(
                name = message.text("name"),
                mime = message.text("mime"),
                size = message.getValue("size").jsonPrimitive.long,
            )
            "piece" -> RecapMessage.Piece(message.text("data"))
            "share" -> RecapMessage.Share
            else -> null
        }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: NoSuchElementException) {
        null
    }

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content
}
