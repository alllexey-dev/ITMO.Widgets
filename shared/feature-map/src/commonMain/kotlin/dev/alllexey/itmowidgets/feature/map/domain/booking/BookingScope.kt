package dev.alllexey.itmowidgets.feature.map.domain.booking

/**
 * Which bookable rooms the app books itself in this version (docs/features/map.md "Booking"): every room of a group
 * that needs no approval (the coworkings and meeting rooms, `can_book_unconfirmed` true), plus the categories in
 * [FORM_CATEGORIES]. Classrooms and halls (groups that need approval, with longer horizons) show their availability
 * only and are booked on my.itmo.ru. Widening the form to more groups is a change of this data; the form already says
 * when a booking needs approval.
 */
object BookingScope {
    /** The quiet coworking (category 1262): its group needs approval, its seats are booked like a coworking's. */
    val FORM_CATEGORIES: Set<Long> = setOf(1262L)

    fun offersForm(room: BookableRoom): Boolean = !room.needsApproval || room.categoryId in FORM_CATEGORIES
}
