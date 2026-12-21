package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.text.UiText
import kotlinx.datetime.LocalTime

/**
 * The booking form of a room (`AppRoutes.RoomBookingForm`, docs/features/map.md "Booking"): [title] `Бронь 1419`,
 * [place] the room card's subtitle, and the step on screen.
 */
data class RoomBookingFormUiState(
    val title: UiText,
    val place: UiText,
    val content: RoomBookingFormContent = RoomBookingFormContent.Loading,
) {
    /** The sheet may close: not while a booking or its check is on its way. */
    val canClose: Boolean
        get() = when (content) {
            is RoomBookingFormContent.Confirm -> !content.sending
            is RoomBookingFormContent.Result -> !content.checking
            else -> true
        }
}

sealed interface RoomBookingFormContent {
    /** The room's rules are on their way. */
    data object Loading : RoomBookingFormContent

    /** The room's rules could not be read: [text] says why, with `Повторить`. */
    data class Failed(val text: UiText) : RoomBookingFormContent

    /** The service no longer lists the room, or books it on my.itmo.ru only: [text] says so. */
    data class Unavailable(val text: UiText) : RoomBookingFormContent

    /**
     * The form: the bookable [days] with the picked one selected and its [day] (the half hours and the free time),
     * the [starts] and [ends] in half hours (a busy or past one disabled), the [name], [participants] and [phone] as
     * typed, [participantsHint] `От 1 до 6`, [approval] that staff decide the booking, and each field's error.
     * [canContinue] once the day's busy time is known: `Далее` checks the rules, then shows [Confirm].
     */
    data class Edit(
        val days: List<BookingDayChip>,
        val day: RoomAvailability,
        val starts: List<TimeChoice>,
        val ends: List<TimeChoice>,
        val start: LocalTime?,
        val end: LocalTime?,
        val name: String,
        val participants: String,
        val phone: String,
        val participantsHint: UiText,
        val approval: UiText,
        val timeError: UiText? = null,
        val nameError: UiText? = null,
        val participantsError: UiText? = null,
        val phoneError: UiText? = null,
        val canContinue: Boolean = true,
        val coBookers: BookingCoBookers? = null,
        val coBookersNotice: UiText? = null,
    ) : RoomBookingFormContent {
        override fun toString() = "RoomBookingFormContent.Edit(redacted)"
    }

    /**
     * What will be sent, before anything is: the room, the day and hours, the name, the participants and the phone
     * ([rows]), [approval] that staff decide the booking; [sending] while the busy time is checked once more and the
     * booking goes out.
     */
    data class Confirm(val rows: List<ConfirmRow>, val approval: UiText, val sending: Boolean = false) : RoomBookingFormContent

    /** How it ended: [outcome] picks the buttons, [checking] while `bookings/my` is read again after a lost answer. */
    data class Result(
        val outcome: FormOutcome,
        val title: UiText,
        val text: UiText,
        val checking: Boolean = false,
    ) : RoomBookingFormContent
}

/** A half hour of the time pickers: [label] `12:30`, [enabled] when free and not past from the picked start. */
data class TimeChoice(val time: LocalTime, val label: String, val enabled: Boolean)

/** A line of the confirmation: `Когда` and `ср, 16 дек., 12:00–14:00`. */
data class ConfirmRow(val label: UiText, val value: UiText) {
    override fun toString() = "ConfirmRow(redacted)"
}

/**
 * [BOOKED]: `Готово`. [REFUSED] (MyITMO said no) and [FAILED] (nothing was sent, or it failed before MyITMO answered
 * with a change): `К форме`. [UNCONFIRMED] (the answer was lost and `bookings/my` does not show the booking):
 * `Проверить ещё раз`, never a resend.
 */
enum class FormOutcome { BOOKED, REFUSED, FAILED, UNCONFIRMED }
