package dev.alllexey.itmowidgets.feature.map.domain.rooms

import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * RoomMatcher against itmo-map-web's `rooms.js` (`scripts/map/room-fixtures.mjs`) on every timetable room of
 * Backend's synced lessons: the Kotlin match is one of the rooms the reference accepts, or none when it finds none.
 * Runs when `CAMPUS_MAP_ROOMS` (a directory of `<id>.json`, the one the cases were generated from) is set, since the
 * plans are not committed here.
 */
class RoomMatcherParityTest {

    @Test
    fun `timetable rooms match rooms js`() {
        val rooms = System.getenv("CAMPUS_MAP_ROOMS")
        assumeTrue("CAMPUS_MAP_ROOMS is not set", rooms != null)
        val cases = Json.decodeFromString<List<Case>>(resource("timetable-rooms.json"))
        assertTrue("no cases", cases.isNotEmpty())
        val plans = cases.map { it.building }.distinct().associateWith { rooms(it, File(rooms, "$it.json").readText()) }

        val mismatches = cases.mapNotNull { case ->
            val match = RoomMatcher.match(case.room, plans.getValue(case.building))
            val agrees = if (case.ids.isEmpty()) match == null else match?.room?.id?.toLong() in case.ids && match?.approximate == case.approximate
            "${case.building} ${case.room}: expected ${case.ids} approximate=${case.approximate}, got $match".takeUnless { agrees }
        }
        assertEquals("", mismatches.joinToString("\n"))
    }

    /** The rooms in the campus app's format, the one the cases were made from. */
    private fun rooms(building: Int, text: String): List<MapRoom> = json.decodeFromString<List<Room>>(text).map {
        MapRoom(it.id, building, it.level.toInt(), it.category, it.kind, it.name, it.number, null, it.lngLat[0], it.lngLat[1])
    }

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("rooms/$name")) { "rooms/$name" }.reader().readText()

    @Serializable
    private data class Case(val building: Int, val room: String, val ids: List<Long>, val approximate: Boolean)

    @Serializable
    private data class Room(
        val id: String,
        val level: String,
        @SerialName("class") val category: String,
        @SerialName("subclass") val kind: String? = null,
        val name: String? = null,
        @SerialName("ref") val number: String? = null,
        val lngLat: List<Double>,
    )

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
