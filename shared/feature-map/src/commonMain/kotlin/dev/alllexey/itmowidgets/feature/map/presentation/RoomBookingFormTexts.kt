package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingTexts
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingDraft
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingProblem
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingRules
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format

/** What the booking form of a room says (docs/features/map.md "Booking"). */
internal object RoomBookingFormTexts {

    /** `Бронь 1419`, `Бронь 1302, место 7` */
    fun title(args: RoomBookingFormArgs): UiText = UiText.Res(MapStrings.map_book_title, listOf(name(args)))

    /** `1419`, `1302, место 7` */
    fun name(args: RoomBookingFormArgs): UiText = args.seat?.let { UiText.Res(MapStrings.map_seat_in_room, listOf(args.title, it)) }
        ?: UiText.Dynamic(args.title)

    /** `4 этаж · Кронверкский пр., 49` */
    fun place(args: RoomBookingFormArgs): UiText = UiText.Joined(listOf(RoomTexts.floor(args.level), UiText.Dynamic(args.building)), " · ")

    fun error(error: AppError): UiText = error.toUiText()

    /** The service no longer offers the room, or no day of it can be booked. */
    fun unavailable(): UiText = UiText.Res(MapStrings.map_book_unavailable)

    /** `Бронь пройдёт согласование: до решения она «Отправлена»`: every booking the form sends is decided by staff. */
    fun approval(): UiText = UiText.Res(MapStrings.map_book_approval)

    /** `От 1 до 6`, `Не меньше 2`, or `Только 1` for a seat. */
    fun participants(room: BookableRoom): UiText {
        val max = room.maxCapacity
        return when (max) {
            null -> UiText.Res(MapStrings.map_book_participants_min, listOf(room.fewestParticipants))
            room.fewestParticipants -> UiText.Res(MapStrings.map_book_participants_exact, listOf(max))
            else -> UiText.Res(MapStrings.map_book_participants_range, listOf(room.fewestParticipants, max))
        }
    }

    fun time(time: LocalTime): String = time.format(DateTexts.TIME)

    /** The problems shown before `Далее` is pressed: the picked time itself. */
    fun isTimeProblem(problem: BookingProblem): Boolean = when (problem) {
        BookingProblem.OutsideHours, BookingProblem.EndNotAfterStart, BookingProblem.TooShort, BookingProblem.Past,
        BookingProblem.OutsideHorizon, is BookingProblem.Overlap -> true
        else -> false
    }

    /** The first problem of the day and hours. */
    fun timeError(problems: List<BookingProblem>): UiText? = problems.firstNotNullOfOrNull { problem ->
        when (problem) {
            BookingProblem.OutsideHorizon -> UiText.Res(MapStrings.map_book_error_horizon)
            BookingProblem.OutsideHours -> UiText.Res(MapStrings.map_book_error_hours)
            BookingProblem.EndNotAfterStart -> UiText.Res(MapStrings.map_book_error_order)
            BookingProblem.TooShort -> UiText.Res(MapStrings.map_book_error_short, listOf(BookingRules.MIN_MINUTES))
            BookingProblem.Past -> UiText.Res(MapStrings.map_book_error_past)
            is BookingProblem.Overlap -> UiText.Res(MapStrings.map_book_error_overlap, listOf(time(problem.start), time(problem.end)))
            else -> null
        }
    }

    fun nameError(problems: List<BookingProblem>): UiText? =
        if (BookingProblem.NoTitle in problems) UiText.Res(MapStrings.map_book_error_name) else null

    fun participantsError(problems: List<BookingProblem>): UiText? =
        problems.filterIsInstance<BookingProblem.Participants>().firstOrNull()?.let { problem ->
            val max = problem.max
            if (max != null) {
                UiText.Res(MapStrings.map_book_error_participants, listOf(problem.min, max))
            } else {
                UiText.Res(MapStrings.map_book_error_participants_min, listOf(problem.min))
            }
        }

    fun phoneError(problems: List<BookingProblem>): UiText? =
        if (BookingProblem.Phone in problems) UiText.Res(MapStrings.map_book_error_phone) else null

    /** `ср, 16 декабря, 12:00–14:00` */
    fun period(date: LocalDate, start: LocalTime, end: LocalTime): UiText = UiText.Res(
        MapStrings.map_book_when,
        listOf(date.format(DateTexts.SHORT_WEEKDAY_DAY_MONTH), time(start), time(end)),
    )

    /** The lines of the confirmation, the [phone] in MyITMO's form. */
    fun confirmRows(
        args: RoomBookingFormArgs,
        draft: BookingDraft,
        phone: String,
        coBookers: List<BookingCoBooker> = emptyList(),
    ): List<ConfirmRow> = listOfNotNull(
        ConfirmRow(UiText.Res(MapStrings.map_book_room), UiText.Joined(listOf(name(args), place(args)), " · ")),
        ConfirmRow(UiText.Res(MapStrings.map_book_when_label), period(draft.date, draft.start, draft.end)),
        ConfirmRow(UiText.Res(MapStrings.map_book_name), UiText.Dynamic(draft.title)),
        ConfirmRow(UiText.Res(MapStrings.map_book_participants), UiText.Dynamic(draft.participants?.toString().orEmpty())),
        if (coBookers.isEmpty()) null else ConfirmRow(
            UiText.Res(MapStrings.map_book_co_bookers), UiText.Joined(coBookers.map { it.label }, "\n"),
        ),
        ConfirmRow(UiText.Res(MapStrings.map_book_phone), UiText.Dynamic(phone)),
    )

    fun outcome(write: RoomBookingWrite): FormOutcome = when (write) {
        is RoomBookingWrite.Booked, RoomBookingWrite.Cancelled -> FormOutcome.BOOKED
        is RoomBookingWrite.Refused -> FormOutcome.REFUSED
        is RoomBookingWrite.Failed -> FormOutcome.FAILED
        RoomBookingWrite.Unconfirmed -> FormOutcome.UNCONFIRMED
    }

    /** The last step: `Аудитория забронирована`, `Бронь отправлена`, MyITMO's refusal, a failure or a lost answer. */
    fun result(write: RoomBookingWrite, whenText: UiText?, room: UiText): RoomBookingFormContent.Result {
        val what = UiText.Joined(listOfNotNull(room, whenText), ", ")
        return when (write) {
            is RoomBookingWrite.Booked -> if (write.statusId == OwnRoomBooking.AGREED) {
                RoomBookingFormContent.Result(FormOutcome.BOOKED, UiText.Res(MapStrings.map_book_done), what)
            } else {
                RoomBookingFormContent.Result(
                    FormOutcome.BOOKED,
                    UiText.Res(MapStrings.map_book_sent),
                    UiText.Joined(listOf(what, UiText.Res(MapStrings.map_book_sent_text)), "\n"),
                )
            }
            RoomBookingWrite.Cancelled -> RoomBookingFormContent.Result(FormOutcome.BOOKED, RoomBookingTexts.cancelled, what)
            is RoomBookingWrite.Refused ->
                RoomBookingFormContent.Result(FormOutcome.REFUSED, UiText.Res(MapStrings.map_book_refused), RoomBookingTexts.refusal(write.reason))
            is RoomBookingWrite.Failed ->
                RoomBookingFormContent.Result(FormOutcome.FAILED, UiText.Res(MapStrings.map_book_failed), write.error.toUiText())
            RoomBookingWrite.Unconfirmed ->
                RoomBookingFormContent.Result(FormOutcome.UNCONFIRMED, UiText.Res(MapStrings.map_book_unconfirmed), UiText.Res(MapStrings.map_book_unconfirmed_text))
        }
    }
}
