package dev.alllexey.itmowidgets.feature.map.domain.catalog

import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanBox
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanFrame
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanObject
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.feature.map.domain.trip.BuildingPlan

/** The buildings with a published plan. */
data class MapCatalog(val buildings: List<MapBuilding>) {
    val ids: Set<Int> get() = buildings.mapTo(HashSet()) { it.id }

    fun building(id: Int): MapBuilding? = buildings.firstOrNull { it.id == id }
}

/** A building with a plan and where it stands. */
data class MapBuilding(val id: Int, val name: String, val frame: PlanFrame) {
    val center: MapPoint get() = frame.origin
}

data class MapPoint(val longitude: Double, val latitude: Double)

/**
 * A building's plan on the device: every object to draw, the places and the routing graph. Equal [key]s are the same
 * published plan.
 */
class LoadedPlan(val building: MapBuilding, val key: String, val objects: List<PlanObject>, val plan: BuildingPlan) {
    val rooms: List<MapRoom> get() = plan.rooms

    private val byLevel: Map<Int, List<PlanObject>> = objects.groupBy { it.level }
    private val byId: Map<String, PlanObject> = objects.associateBy { it.id }

    /** The floors from the lowest: the ones with something to stand on. */
    val levels: List<Int> = objects.filter { it.kind == PlanObject.ROOM || it.kind == PlanObject.CORRIDOR }.map { it.level }.distinct().sorted()

    /** The box of the whole building in upright metres; the same on every floor, so a floor switch never moves the plan. */
    val extent: PlanBox by lazy {
        PlanBox.of(objects.filter { it.polygon.isNotEmpty() }.flatMap { o -> o.polygon.map(building.frame::upright) })
    }

    fun floor(level: Int): List<PlanObject> = byLevel[level].orEmpty()

    fun find(id: String): PlanObject? = byId[id]

    /** The box of an object in upright metres. */
    fun box(id: String): PlanBox? = find(id)?.let { o -> PlanBox.of(o.corners().map(building.frame::upright)) }
}
