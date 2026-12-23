package dev.alllexey.itmowidgets.feature.map.domain

import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.map.domain.catalog.LoadedPlan
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapCatalog
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom

/** The published campus plans, kept on the device: everything works offline after the first download. */
interface CampusMapRepository {
    /** The buildings with a plan: the stored list at once, the server's when there is none. */
    suspend fun catalog(): AppResult<MapCatalog>

    /** Asks the server for newer plans, once per process; whether anything has changed since [catalog] and [plan]. */
    suspend fun refresh(): AppResult<Boolean>

    /** A building's plan, downloaded once per version of its files. */
    suspend fun plan(buildingId: Int): AppResult<LoadedPlan>

    /** The rooms of every building, for the search across buildings. */
    suspend fun allRooms(): AppResult<Map<Int, List<MapRoom>>>
}
