package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingRefusal
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.model.UserGroup
import dev.alllexey.itmowidgets.core.model.UserSharing
import dev.alllexey.itmowidgets.core.model.UserSummary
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
 * coworking 1419 on Tuesday 15 December 2026 at 12:10 in Moscow, booked for Wednesday 16 December; a classroom of the
 * classroom pool for the same day and an assembly hall for Friday 18 December. Built on each read, so their dates are
 * formatted in the language of the capture that reads them.
 */
object RoomBookingFormSamples {
    private val moscow = TimeZone.of("Europe/Moscow")
    private val today = LocalDate(2026, 12, 15)
    private val date = LocalDate(2026, 12, 16)
    private val now = LocalDateTime(today, LocalTime(12, 10)).toInstant(moscow)
    private val room = BookableRoom(262, 1, minDays = 0, maxDays = 7, minCapacity = 1, maxCapacity = 6)
    private val args = RoomBookingFormArgs(262, "1419", "Кронверкский пр., 49", 3, date.toString())
    private val header get() = header(args)
    private fun header(args: RoomBookingFormArgs) = RoomBookingFormUiState(RoomBookingFormTexts.title(args), RoomBookingFormTexts.place(args))
    private val draft = BookingDraft(date, LocalTime(14, 0), LocalTime(16, 0), "Встреча проектной команды", 4, "+7 (900) 000-00-00")

    private fun edit(
        start: LocalTime = draft.start,
        end: LocalTime = draft.end,
        name: String = draft.title,
        participants: String = "4",
        phone: String = draft.phone,
        problems: List<BookingProblem> = emptyList(),
        bookable: BookableRoom = room,
        day: LocalDate = date,
        taken: List<Pair<LocalTime, LocalTime>> = listOf(LocalTime(10, 0) to LocalTime(12, 30), LocalTime(17, 0) to LocalTime(18, 30)),
    ): RoomBookingFormContent.Edit {
        val busy = taken.map { (from, to) -> BusyInterval(LocalDateTime(day, from).toInstant(moscow), LocalDateTime(day, to).toInstant(moscow)) }
        val slots = DaySlots.of(day, busy, now, moscow)
        return RoomBookingFormContent.Edit(
            days = bookable.window(today)!!.days.map { BookingDayChip(it, BookingTexts.day(it, today), it == day) },
            day = BookingTexts.ready(slots),
            starts = slots.map { TimeChoice(it.start, RoomBookingFormTexts.time(it.start), it.state == SlotState.FREE) },
            ends = slots.map { TimeChoice(it.end, RoomBookingFormTexts.time(it.end), it.end > start && it.state == SlotState.FREE) },
            start = start,
            end = end,
            name = name,
            participants = participants,
            phone = phone,
            participantsHint = RoomBookingFormTexts.participants(bookable),
            approval = RoomBookingFormTexts.approval(),
            timeError = RoomBookingFormTexts.timeError(problems),
            nameError = RoomBookingFormTexts.nameError(problems),
            participantsError = RoomBookingFormTexts.participantsError(problems),
            phoneError = RoomBookingFormTexts.phoneError(problems),
        )
    }

    /** The form filled in, tomorrow 14:00-16:00. */
    val Edit: RoomBookingFormUiState get() = header.copy(content = edit())

    private val friends: BookingCoBookers
        get() {
            fun friend(isu: Int, name: String, group: String) = UserSummary(
                isu, name, null, listOf(UserGroup(group, 1, "X")), UserSharing(sport = false, schedule = false),
            )
            val list = BookingCoBookers.from(
                listOf(
                    friend(100002, "Ильин Максим", "P3110"),
                    friend(100003, "Соколова Анна", "M3100"),
                    friend(100004, "Фёдоров Олег", "P3110"),
                ),
                owner = 100001,
            )
            return list.copy(selected = list.choices.take(2))
        }

    val CoBookers: RoomBookingFormUiState get() = header.copy(content = edit().copy(coBookers = friends))

    val ConfirmCoBookers: RoomBookingFormUiState
        get() = header.copy(
            content = RoomBookingFormContent.Confirm(
                RoomBookingFormTexts.confirmRows(args, draft, draft.phone, friends.selected), RoomBookingFormTexts.approval(),
            ),
        )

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

    /** What will be sent, before anything is. */
    val Confirm: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormContent.Confirm(RoomBookingFormTexts.confirmRows(args, draft, draft.phone), RoomBookingFormTexts.approval()))

    /** The booking on its way. */
    val Sending: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormContent.Confirm(RoomBookingFormTexts.confirmRows(args, draft, draft.phone), RoomBookingFormTexts.approval(), sending = true))

    private val period get() = RoomBookingFormTexts.period(date, draft.start, draft.end)

    /** Agreed at once. */
    val Booked: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormTexts.result(RoomBookingWrite.Booked(9702, OwnRoomBooking.AGREED), period, RoomBookingFormTexts.name(args)))

    /** Sent, waiting for approval. */
    val Sent: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormTexts.result(RoomBookingWrite.Booked(9702, OwnRoomBooking.SENT), period, RoomBookingFormTexts.name(args)))

    /** MyITMO said no, in its words. */
    val Refused: RoomBookingFormUiState
        get() = header.copy(
            content = RoomBookingFormTexts.result(RoomBookingWrite.Refused(RoomBookingRefusal.Said("Аудитория закрыта на ремонт")), period, RoomBookingFormTexts.name(args)),
        )

    /** The answer was lost and `bookings/my` does not show the booking. */
    val Unconfirmed: RoomBookingFormUiState
        get() = header.copy(content = RoomBookingFormTexts.result(RoomBookingWrite.Unconfirmed, period, RoomBookingFormTexts.name(args)))

    /**
     * A classroom of the classroom pool (bookable tomorrow and the day after, up to 40 people) for a study group's
     * session after the morning classes.
     */
    val Classroom: RoomBookingFormUiState
        get() = header(RoomBookingFormArgs(59, "2403", "Кронверкский пр., 49", 3, date.toString())).copy(
            content = edit(
                start = LocalTime(15, 0),
                end = LocalTime(16, 30),
                name = "Консультация к экзамену по матанализу",
                participants = "25",
                bookable = BookableRoom(59, 2, minDays = 1, maxDays = 3, competingRequests = true, maxCapacity = 40),
                taken = listOf(LocalTime(8, 20) to LocalTime(13, 30)),
            ),
        )

    /** An assembly hall (bookable five days ahead, 10 to 300 people) for an evening event. */
    val Hall: RoomBookingFormUiState
        get() = header(RoomBookingFormArgs(77, "1216", "Кронверкский пр., 49", 1, LocalDate(2026, 12, 18).toString())).copy(
            content = edit(
                start = LocalTime(18, 0),
                end = LocalTime(21, 0),
                name = "Новогодний концерт студсовета",
                participants = "250",
                bookable = BookableRoom(77, 3, minDays = 0, maxDays = 5, minCapacity = 10, maxCapacity = 300),
                day = LocalDate(2026, 12, 18),
                taken = listOf(LocalTime(12, 0) to LocalTime(15, 0)),
            ),
        )

    /** The service no longer offers the room, or no day of it can be booked. */
    val Unavailable: RoomBookingFormUiState get() = header.copy(content = RoomBookingFormContent.Unavailable(RoomBookingFormTexts.unavailable()))

    val Loading: RoomBookingFormUiState get() = header
}
