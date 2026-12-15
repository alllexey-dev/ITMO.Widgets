package dev.alllexey.itmowidgets.core.booking

import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.shared.core.CoreStrings

/** The texts of a booking write that the campus map and `Брони аудиторий` share. */
object RoomBookingTexts {

    /** Why MyITMO refused: the two refusals the app knows in its own words, anything else as MyITMO wrote it. */
    fun refusal(reason: RoomBookingRefusal): UiText = when (reason) {
        RoomBookingRefusal.TooLate -> UiText.Res(CoreStrings.room_booking_refused_too_late)
        RoomBookingRefusal.TooEarly -> UiText.Res(CoreStrings.room_booking_refused_too_early)
        is RoomBookingRefusal.Said -> UiText.Res(CoreStrings.room_booking_said, listOf(reason.text))
    }

    /** `Отменить бронь?` */
    val cancelQuestion: UiText get() = UiText.Res(CoreStrings.room_booking_cancel_question)

    /** `Отменить бронь`, the question's confirmation and the row's action. */
    val cancelAction: UiText get() = UiText.Res(CoreStrings.room_booking_cancel_action)

    /** `Бронь отменена` */
    val cancelled: UiText get() = UiText.Res(CoreStrings.room_booking_cancelled)
}
