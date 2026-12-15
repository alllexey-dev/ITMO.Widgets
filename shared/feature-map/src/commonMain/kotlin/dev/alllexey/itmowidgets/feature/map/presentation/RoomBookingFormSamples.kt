package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingRefusal
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingDraft
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingProblem
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.booking.DaySlots
import dev.alllexey.itmowidgets.feature.map.domain.booking.SlotState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * Fictional states of the booking form for the previews, the screenshot baselines and the iOS snapshot tests: the
 * coworking 1419 on Tuesday 15 December 2026 at 12:10 in Moscow, booked for Wednesday 16 December. Built on each read,
 * so their dates are formatted in the language of the capture that reads them.
 */
object RoomBookingFormSamples {
    private val moscow = TimeZone.of("Europe/Moscow")
    private val today = LocalDate(2026, 12, 15)
    private val date = LocalDate(2026, 12, 16)
    private val now = LocalDateTime(today, LocalTime(12, 10)).toInstant(moscow)
    private val room = BookableRoom(262, 1, minDays = 0, maxDays = 7, groupId = 1, minCapacity = 1, maxCapacity = 6)
    private val args = RoomBookingFormArgs(262, "1419", "Кронверкский пр., 49", 3, date.toString())
    private val header get() = RoomBookingFormUiState(RoomBookingFormTexts.title(args.title), RoomBookingFormTexts.place(args))
    private val draft = BookingDraft(date, LocalTime(14, 0), LocalTime(16, 0), "Встреча проектной команды", 4, "+7 (900) 000-00-00")

    private fun edit(
        start: LocalTime = draft.start,
        end: LocalTime = draft.end,
        name: String = draft.title,
        participants: String = "4",
        phone: String = draft.phone,
        problems: List<BookingProblem> = emptyList(),
        bookable: BookableRoom = room,
    ): RoomBookingFormContent.Edit {
        val busy = listOf(LocalTime(10, 0) to LocalTime(12, 30), LocalTime(17, 0) to LocalTime(18, 30))
            .map { (from, to) -> BusyInterval(LocalDateTime(date, from).toInstant(moscow), LocalDateTime(date, to).toInstant(moscow)) }
        val slots = DaySlots.of(date, busy, now, moscow)
        return RoomBookingFormContent.Edit(
            days = bookable.window(today)!!.days.map { BookingDayChip(it, BookingTexts.day(it, today), it == date) },
            day = BookingTexts.ready(slots),
            starts = slots.map { TimeChoice(it.start, RoomBookingFormTexts.time(it.start), it.state == SlotState.FREE) },
            ends = slots.map { TimeChoice(it.end, RoomBookingFormTexts.time(it.end), it.end > start && it.state == SlotState.FREE) },
            start = start,
            end = end,
            name = name,
            participants = participants,
            phone = phone,
            participantsHint = RoomBookingFormTexts.participants(bookable),
            approval = RoomBookingFormTexts.approval(bookable),
            timeError = RoomBookingFormTexts.timeError(problems),
            nameError = RoomBookingFormTexts.nameError(problems),
            participantsError = RoomBookingFormTexts.participantsError(problems),
            phoneError = RoomBookingFormTexts.phoneError(problems),
        )
    }

    /** The form filled in, tomorrow 14:00-16:00. */
    val Edit: RoomBookingFormUiState get() = header.copy(content = edit())

    /** `Далее` with broken rules: an overlap, no name, too many participants, a short phone. */
    val Errors: RoomBookingFormUiState
        get() = header.copy(
            content = edit(
                start = LocalTime(16, 30),
                end = LocalTime(17, 30),
                name = "",
                participants = "12",
                phone = "+7 900 000",
                problems = listOf(
                    BookingProblem.Overlap(LocalTime(17, 0), LocalTime(18, 30)),
                    BookingProblem.NoTitle,
                    BookingProblem.Participants(1, 6),
                    BookingProblem.Phone,
                ),
            ),
        )

    /** A group that needs approval: the form says the booking stays `Отправлена` until confirmed. */
    val Approval: RoomBookingFormUiState
        get() = header.copy(content = edit(bookable = room.copy(needsApproval = true, categoryId = 1262)))

    /** What will be sent, before anything is. */
    val Confirm: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormContent.Confirm(RoomBookingFormTexts.confirmRows(args, draft, draft.phone), approval = null))

    /** The booking on its way. */
    val Sending: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormContent.Confirm(RoomBookingFormTexts.confirmRows(args, draft, draft.phone), approval = null, sending = true))

    private val period get() = RoomBookingFormTexts.period(date, draft.start, draft.end)

    /** Agreed at once. */
    val Booked: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormTexts.result(RoomBookingWrite.Booked(9702, OwnRoomBooking.AGREED), period, args.title))

    /** Sent, waiting for approval. */
    val Sent: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormTexts.result(RoomBookingWrite.Booked(9702, OwnRoomBooking.SENT), period, args.title))

    /** MyITMO said no, in its words. */
    val Refused: RoomBookingFormUiState
        get() = header.copy(
            content = RoomBookingFormTexts.result(RoomBookingWrite.Refused(RoomBookingRefusal.Said("Аудитория закрыта на ремонт")), period, args.title),
        )

    /** The answer was lost and `bookings/my` does not show the booking. */
    val Unconfirmed: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormTexts.result(RoomBookingWrite.Unconfirmed, period, args.title))

    /** A room of a group the app does not book. */
    val OnSite: RoomBookingFormUiState get() = header.copy(content = RoomBookingFormContent.Unavailable(RoomBookingFormTexts.onSite()))

    val Loading: RoomBookingFormUiState get() = header
}
