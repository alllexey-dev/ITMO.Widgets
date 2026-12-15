package dev.alllexey.itmowidgets.feature.booking.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.text.updatedAgo
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.feature.booking.domain.BookingStatus
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBooking
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingAgenda
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingsAnswer
import dev.alllexey.itmowidgets.shared.feature.booking.BookingPlurals
import dev.alllexey.itmowidgets.shared.feature.booking.BookingStrings
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

/** Builds every text of the `Брони аудиторий` screen, so Compose and SwiftUI only lay it out. */
internal object RoomBookingsPresenter {

    /**
     * [answer] is the stored one (null before the first), [failure] the last refresh's error: with an answer it only
     * adds the age, without one it is the screen. [time] gives the moment the bookings are split on and the Moscow
     * dates they are shown in; [pastExpanded] lists `Прошедшие и отменённые`.
     */
    fun present(
        answer: RoomBookingsAnswer?,
        failure: AppError?,
        refreshing: Boolean,
        time: AcademicTimeProvider,
        pastExpanded: Boolean = false,
        cancelling: Set<Long> = emptySet(),
    ): RoomBookingsUiState {
        if (answer == null) {
            val content = failure?.let { RoomBookingsContent.Failed(it.toUiText()) } ?: RoomBookingsContent.Loading
            return RoomBookingsUiState(content, refreshing)
        }
        val content = if (answer.hasAnything) {
            val agenda = RoomBookingAgenda.of(answer.bookings, time.now())
            val today = time.today()
            val now = time.now()
            fun card(booking: RoomBooking) = card(booking, time.timeZone, today).copy(
                cancellable = canCancel(booking, now),
                cancelling = booking.id in cancelling,
            )
            RoomBookingsContent.Shown(
                upcoming = agenda.upcoming.map(::card),
                past = agenda.past.map(::card),
                pastExpanded = pastExpanded,
            )
        } else {
            RoomBookingsContent.NoBookings
        }
        return RoomBookingsUiState(
            content = content,
            refreshing = refreshing,
            stale = failure?.let { updatedAgo(answer.fetchedAt, time.now()) },
        )
    }

    fun card(booking: RoomBooking, zone: TimeZone, today: LocalDate) = RoomBookingCard(
        id = booking.id,
        room = roomTitle(booking),
        place = place(booking),
        time = time(booking, zone, today),
        event = event(booking),
        people = people(booking),
        status = statusText(booking),
        tone = tone(booking.status),
    )

    /**
     * The day and the hours in [zone]: `вт, 17 дек., 12:00–14:00`; the year joins a date of another year than
     * [today]'s; a booking over midnight names both days. An end that is not after the start, which my.itmo accepts,
     * is left out: `вт, 17 дек., с 12:00`.
     */
    fun time(booking: RoomBooking, zone: TimeZone, today: LocalDate): UiText {
        val start = booking.start.toLocalDateTime(zone)
        val day = day(start.date, today)
        val from = start.time.format(DateTexts.TIME)
        if (!booking.hasValidEnd) return UiText.Res(BookingStrings.booking_time_from, listOf(day, from))
        val end = booking.end.toLocalDateTime(zone)
        val until = end.time.format(DateTexts.TIME)
        return if (end.date == start.date) {
            UiText.Dynamic("$day, $from–$until")
        } else {
            UiText.Dynamic("$day, $from – ${day(end.date, today)}, $until")
        }
    }

    /** my.itmo lets the student cancel [booking]: their own, in statuses 1, 2, 4, 5, 6, before its start. */
    fun canCancel(booking: RoomBooking, now: Instant): Boolean =
        booking.isOwn && booking.status.id in OwnRoomBooking.CANCELLABLE_STATUSES && booking.start > now

    /** `Переговорная, вт, 17 дек., 12:00–14:00`: what the question `Отменить бронь?` names. */
    fun cancelText(booking: RoomBooking, zone: TimeZone, today: LocalDate): UiText =
        UiText.Joined(listOf(roomTitle(booking), time(booking, zone, today)), ", ")

    /** The status pill: the app's own words for the statuses it knows, my.itmo's name for another. */
    fun statusText(booking: RoomBooking): UiText = when (booking.status) {
        BookingStatus.AGREED -> UiText.Res(BookingStrings.booking_status_agreed)
        BookingStatus.SENT -> UiText.Res(BookingStrings.booking_status_sent)
        BookingStatus.REJECTED -> UiText.Res(BookingStrings.booking_status_rejected)
        BookingStatus.DRAFT -> UiText.Res(BookingStrings.booking_status_draft)
        BookingStatus.NEEDS_EDITING -> UiText.Res(BookingStrings.booking_status_needs_editing)
        BookingStatus.UNDER_REVIEW -> UiText.Res(BookingStrings.booking_status_under_review)
        BookingStatus.CANCELLED -> UiText.Res(BookingStrings.booking_status_cancelled)
        BookingStatus.DONE -> UiText.Res(BookingStrings.booking_status_done)
        BookingStatus.UNKNOWN -> booking.statusName.takeIf { it.isNotBlank() }?.let { UiText.Dynamic(it.lowercase()) }
            ?: UiText.Res(BookingStrings.booking_status_unknown)
    }

    fun tone(status: BookingStatus): BookingTone = when (status) {
        BookingStatus.AGREED -> BookingTone.DONE
        BookingStatus.NEEDS_EDITING -> BookingTone.ATTENTION
        BookingStatus.REJECTED -> BookingTone.FAILED
        else -> BookingTone.NEUTRAL
    }

    /** `вт, 17 дек.` this year, `17 дек. 2025` in another. */
    private fun day(date: LocalDate, today: LocalDate): String =
        if (date.year == today.year) {
            date.format(DateTexts.SHORT_WEEKDAY_DAY_SHORT_MONTH)
        } else {
            "${date.format(DateTexts.DAY_SHORT_MONTH)} ${date.year}"
        }

    /** The room's name; its number, the event or the id when my.itmo sends no name. */
    private fun roomTitle(booking: RoomBooking): UiText {
        val room = booking.room
        return when {
            room.name.isNotEmpty() -> UiText.Dynamic(room.name)
            room.number.isNotEmpty() -> UiText.Res(BookingStrings.booking_room_number, listOf(room.number))
            booking.eventName.isNotEmpty() -> UiText.Dynamic(booking.eventName)
            else -> UiText.Dynamic("#${booking.id}")
        }
    }

    /** `ауд. 1410, Кронверкский пр., 49`: the number unless the name already has it, then the building or address. */
    private fun place(booking: RoomBooking): UiText? {
        val room = booking.room
        val number = room.number.takeIf { it.isNotEmpty() && room.name.isNotEmpty() && it !in room.name }
            ?.let { UiText.Res(BookingStrings.booking_room_number, listOf(it)) }
        val building = room.building.ifEmpty { room.address }.takeIf { it.isNotEmpty() }?.let(UiText::Dynamic)
        val parts = listOfNotNull(number, building)
        return if (parts.isEmpty()) null else UiText.Joined(parts, ", ")
    }

    /** `Подготовка к хакатону, 3 участника`; without the event when it already is the title (no room name or number). */
    private fun event(booking: RoomBooking): UiText? {
        val eventIsTitle = booking.room.name.isEmpty() && booking.room.number.isEmpty()
        val name = booking.eventName.takeIf { it.isNotEmpty() && !eventIsTitle }?.let(UiText::Dynamic)
        val participants = booking.participants.takeIf { it > 0 }
            ?.let { UiText.Plural(BookingPlurals.booking_participants, it, listOf(it)) }
        val parts = listOfNotNull(name, participants)
        return if (parts.isEmpty()) null else UiText.Joined(parts, ", ")
    }

    /** The organizer of a booking the student co-books, then the other co-bookers. */
    private fun people(booking: RoomBooking): List<UiText> = listOfNotNull(
        booking.organizer?.let { name ->
            if (name.isEmpty()) {
                UiText.Res(BookingStrings.booking_you_co_book)
            } else {
                UiText.Res(BookingStrings.booking_organizer, listOf(name))
            }
        },
        booking.coBookers.takeIf { it.isNotEmpty() }
            ?.let { UiText.Res(BookingStrings.booking_co_bookers, listOf(it.joinToString(", "))) },
    )
}
