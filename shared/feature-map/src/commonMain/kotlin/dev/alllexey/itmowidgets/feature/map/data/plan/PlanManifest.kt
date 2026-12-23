package dev.alllexey.itmowidgets.feature.map.data.plan

import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapBuilding
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanFrame
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** `manifest.json` of the published plans (itmo-map `schema/README.md`): schema 2, content-addressed files next to it. */
@Serializable
internal class PlanManifest(val schema: Int, val buildings: List<Building> = emptyList(), val withdrawn: List<String> = emptyList()) {

    @Serializable
    class Building(
        val id: String,
        val name: String,
        val revision: Int = 0,
        val lat: Double,
        val lon: Double,
        val bearing: Double = 0.0,
        val files: Files,
    ) {
        /** The same key, the same plan. */
        val key: String get() = files.all.joinToString(":") { it.sha256 }

        fun toModel() = MapBuilding(planBuildingId(id), name, PlanFrame(MapPoint(lon, lat), bearing))
    }

    @Serializable
    class Files(val plan: PlanFile, val objects: PlanFile, val types: PlanFile, val graph: PlanFile) {
        val all: List<PlanFile> get() = listOf(plan, objects, types, graph)
    }

    /** The buildings a reader may show. */
    val shown: List<Building> get() = buildings.filterNot { it.id in withdrawn }

    companion object {
        const val SCHEMA = 2
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String): PlanManifest = json.decodeFromString(text)
    }
}

/** A published file: its [file] path relative to the manifest and the [sha256] of its bytes. */
@Serializable
internal class PlanFile(val file: String, val sha256: String, val bytes: Long = 0) {
    /** Only a file of the published folder may be asked for or written. */
    val isValid: Boolean get() = NAME.matches(file)

    private companion object {
        val NAME = Regex("files/[0-9a-f]{64}\\.json")
    }
}

/**
 * My ITMO's number of a building with a plan (`planBuildingId` of `itmo_buildings.json`). A building the editor adds
 * later gets a number of its own below zero: it opens from the list, and no lesson points at it until the directory
 * learns it.
 */
internal fun planBuildingId(id: String): Int = KNOWN_BUILDINGS[id] ?: (id.hashCode() or Int.MIN_VALUE)

private val KNOWN_BUILDINGS = mapOf("kron" to 13, "lomo" to 273, "birzh" to 275, "griv" to 279, "peso" to 15, "gast" to 6)
