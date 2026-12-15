package dev.alllexey.itmowidgets.feature.map.domain.booking

/**
 * Which bookable rooms the app books itself in this version (docs/features/map.md "Booking"): the rooms of the MyITMO
 * groups in [FORM_GROUPS]. Every other group (classrooms, halls) shows its availability only and is booked on
 * my.itmo.ru. Widening the form to more groups is a change of this data.
 */
object BookingScope {
    /**
     * MyITMO's group 4 `Коворкинги и переговорные`: the coworkings, the meeting rooms, the quiet coworking's seats
     * (category 1262), ITMO PLACE and the university museum (live on 2026-12-15).
     */
    const val COWORKINGS_AND_MEETING_ROOMS: Long = 4L

    /** The groups the form is offered for. */
    val FORM_GROUPS: Set<Long> = setOf(COWORKINGS_AND_MEETING_ROOMS)

    fun offersForm(room: BookableRoom): Boolean = room.groupId in FORM_GROUPS
}
