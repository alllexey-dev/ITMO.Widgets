package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings

/**
 * The place chips of the search, by the plan's `subclass`, with its chip [icon] mark.
 * [BOOKABLE], first so it is seen, has no kinds: its rooms are the ones MyITMO lets the student book
 * (`CampusMapViewModel`).
 */
enum class Place(val label: String, val icon: String, val kinds: Set<String>) {
    BOOKABLE(MapStrings.map_place_bookable, "room", emptySet()),
    RESTROOMS(MapStrings.map_place_restrooms, "toilet", setOf("restroom", "restroom.unisex", "restroom.male", "restroom.female")),
    FOOD(MapStrings.map_place_food, "food", setOf("canteen", "food")),
    COWORKING(MapStrings.map_place_coworking, "coworking", setOf("coworking")),
    CLOAKROOM(MapStrings.map_place_cloakroom, "cloakroom", setOf("cloakroom")),
    STUDENTS(MapStrings.map_place_students, "student", setOf("studentservices")),
    LIBRARY(MapStrings.map_place_library, "library", setOf("library")),
    HEALTH(MapStrings.map_place_health, "health", setOf("healthcare")),
    ENTRANCES(MapStrings.map_place_entrances, "entrance", setOf("entrance")),
    WATER(MapStrings.map_place_water, "water", setOf("drinking_water")),
    ATM(MapStrings.map_place_atm, "atm", setOf("atm"));

    fun matches(room: MapRoom): Boolean = room.kind in kinds

    /** The room's name when it has none of its own: «Туалеты» for a restroom. */
    val text: UiText get() = UiText.Res(label)

    companion object {
        fun of(room: MapRoom): Place? = entries.firstOrNull { it.matches(room) }
    }
}
