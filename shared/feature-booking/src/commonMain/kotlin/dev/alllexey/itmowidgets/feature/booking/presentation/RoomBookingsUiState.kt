package dev.alllexey.itmowidgets.feature.booking.presentation

import dev.alllexey.itmowidgets.core.text.UiText

/**
 * The `Брони аудиторий` screen (docs/features/booking.md). [stale] is `Обновлено 2 ч назад` over the stored answer
 * after a refresh failed; [refreshing] a pull in flight.
 */
data class RoomBookingsUiState(
    val content: RoomBookingsContent = RoomBookingsContent.Loading,
    val refreshing: Boolean = false,
    val stale: UiText? = null,
)

sealed interface RoomBookingsContent {
    /** The first answer is on its way and none is stored. */
    data object Loading : RoomBookingsContent

    /** Nothing stored and the refresh failed: [text] says why, the screen offers `Повторить`. */
    data class Failed(val text: UiText) : RoomBookingsContent

    /** my.itmo knows no booking of the student. */
    data object NoBookings : RoomBookingsContent

    /**
     * The bookings: [upcoming] the nearest first (empty: `Предстоящих броней нет`), then [past] under the row
     * `Прошедшие и отменённые` with their number, the latest first, listed only while [pastExpanded].
     */
    data class Shown(
        val upcoming: List<RoomBookingCard>,
        val past: List<RoomBookingCard>,
        val pastExpanded: Boolean,
    ) : RoomBookingsContent
}

/** How a status reads: [DONE] agreed, [ATTENTION] the student must change the booking, [FAILED] rejected. */
enum class BookingTone { NEUTRAL, DONE, ATTENTION, FAILED }

/**
 * One booking as a row: [room] the room's name, [place] its number and building, [time] the day and the hours in
 * Moscow, [event] the event name with the number of participants, [people] the organizer of a booking the student
 * co-books and the other co-bookers, [status] my.itmo's status as a pill in its [tone].
 */
data class RoomBookingCard(
    val id: Long,
    val room: UiText,
    val place: UiText?,
    val time: UiText,
    val event: UiText?,
    val people: List<UiText>,
    val status: UiText,
    val tone: BookingTone,
)
