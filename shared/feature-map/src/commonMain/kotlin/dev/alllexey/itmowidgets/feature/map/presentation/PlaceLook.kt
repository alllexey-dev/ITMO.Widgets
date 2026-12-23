package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanObject
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom

/**
 * How a place looks on the plan and in the lists: its [mark] (`map_marks/<mark>.png`), the colour of its [floor], the
 * plan scale it shows up from ([scale], points per metre) and who wins when two do not fit ([priority]).
 */
internal class PlaceLook(val mark: String, val floor: String, val scale: Double, val priority: Int) {
    /** Worth its name from afar: where people meet or come for. */
    val isLandmark: Boolean get() = scale == ALWAYS

    companion object {
        private const val ALWAYS = 0.0
        private const val FAR = 1.25
        private const val MIDDLE = 3.5
        private const val NEAR = 7.0

        const val ROOM_FLOOR = "room"
        const val HALL_FLOOR = "hall"
        const val STUDY_FLOOR = "study"
        const val VOID_FLOOR = "void"

        private val DEFAULT = PlaceLook("default", "service", NEAR, 0)

        private val LOOKS: Map<String, PlaceLook> = buildMap {
            fun look(mark: String, floor: String, scale: Double, priority: Int, vararg uses: String) =
                uses.forEach { put(it, PlaceLook(mark, floor, scale, priority)) }
            look("entrance", "service", ALWAYS, 100, "entrance")
            look("food", "food", ALWAYS, 90, "canteen", "food")
            look("coworking", "work", ALWAYS, 88, "coworking", "accelerator")
            look("student", "service", ALWAYS, 77, "studentservices")
            look("library", "work", ALWAYS, 77, "library")
            look("cloakroom", "service", ALWAYS, 73, "cloakroom")
            look("toilet", "wc", FAR, 66, "restroom", "restroom.unisex", "restroom.wheelchair")
            look("toilet_male", "wc", FAR, 66, "restroom.male")
            look("toilet_female", "wc", FAR, 66, "restroom.female")
            look("lift", ROOM_FLOOR, FAR, 65, "elevator", "lift")
            look("stairs", ROOM_FLOOR, FAR, 59, "stairs", "stairs.up", "stairs.down")
            look("health", "aid", MIDDLE, 52, "healthcare")
            look("hall", "culture", MIDDLE, 48, "conference", "conferenceroom")
            look("museum", "culture", MIDDLE, 46, "museum")
            look("gym", "work", MIDDLE, 46, "fitnessroom")
            look("meeting", "work", MIDDLE, 44, "meetingroom")
            look("atm", "service", NEAR, 40, "atm")
            look("water", "service", MIDDLE, 36, "drinking_water")
            look("printer", "service", NEAR, 34, "printer")
            look("locker", ROOM_FLOOR, NEAR, 32, "lockerroom.male", "lockerroom.female")
            look("aid", "aid", NEAR, 30, "first_aid_kit")
            look("lounge", "work", NEAR, 28, "recreation")
            look("bike", "service", NEAR, 20, "bicycle_parking")
            look("socket", "service", NEAR, 10, "socket")
        }

        /** The look of a use that has a mark of its own; null for a room known by its number. */
        fun ofUse(use: String?): PlaceLook? = LOOKS[use]

        /** The mark in a list: every place has one. */
        fun mark(room: MapRoom): String = when {
            room.kind == MapRoom.SEAT -> "seat"
            else -> ofUse(room.kind)?.mark ?: when (room.kind) {
                "education" -> "room"
                "office" -> "office"
                else -> if (room.category == PlanObject.ROOM) "room" else "default"
            }
        }

        /** The look of an object that is not a room: an unknown kind gets the common mark. */
        fun ofObject(o: PlanObject): PlaceLook? = ofUse(o.use) ?: when (o.kind) {
            PlanObject.ROOM, PlanObject.CORRIDOR, PlanObject.SEAT, PlanObject.DESK, PlanObject.CHAIR, PlanObject.DOOR, PlanObject.WALL -> null
            "cooler" -> LOOKS["drinking_water"]
            "aid" -> LOOKS["first_aid_kit"]
            "toilet" -> LOOKS["restroom"]
            else -> LOOKS[o.kind] ?: DEFAULT
        }

        fun floor(o: PlanObject): String = when {
            o.isVoid -> VOID_FLOOR
            o.use == "education" -> STUDY_FLOOR
            else -> ofUse(o.use)?.floor ?: if (o.kind == PlanObject.CORRIDOR) HALL_FLOOR else ROOM_FLOOR
        }

        /** Every mark both platforms bundle. */
        val MARKS: List<String> =
            (LOOKS.values.map { it.mark } + listOf("room", "office", "seat", "default", "yard", "walk", "stairs_up", "stairs_down")).distinct().sorted()
    }
}
