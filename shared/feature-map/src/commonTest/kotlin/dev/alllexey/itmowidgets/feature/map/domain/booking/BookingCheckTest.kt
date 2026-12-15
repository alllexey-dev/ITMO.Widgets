package dev.alllexey.itmowidgets.feature.map.domain.booking

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** [BookingRules.check] and [BookingScope]. Now is Tuesday 15 December 2026, 12:10 in Moscow. */
class BookingCheckTest {
    private val moscow = TimeZone.of("Europe/Moscow")
    private val today = LocalDate(2026, 12, 15)
    private val tomorrow = LocalDate(2026, 12, 16)
    private val now = LocalDateTime(today, LocalTime(12, 10)).toInstant(moscow)
    private val room = BookableRoom(262, 1, minDays = 0, maxDays = 7, groupId = 1, minCapacity = 2, maxCapacity = 6)

    private fun draft(
        date: LocalDate = tomorrow,
        start: LocalTime = LocalTime(12, 0),
        end: LocalTime = LocalTime(14, 0),
        title: String = "Семинар",
        participants: Int? = 4,
        phone: String = "+7 (912) 345-67-89",
    ) = BookingDraft(date, start, end, title, participants, phone)

    private fun check(draft: BookingDraft, busy: List<BusyInterval>? = emptyList(), bookable: BookableRoom = room) =
        BookingRules.check(draft, bookable, busy, now, moscow)

    private fun at(date: LocalDate, hour: Int, minute: Int = 0) = LocalDateTime(date, LocalTime(hour, minute)).toInstant(moscow)

    @Test
    fun aValidDraftBreaksNoRule() {
        assertEquals(emptyList(), check(draft()))
    }

    @Test
    fun theDayRunsFromEightToEleven() {
        assertEquals(listOf(BookingProblem.OutsideHours), check(draft(start = LocalTime(7, 30), end = LocalTime(9, 0))))
        assertEquals(listOf(BookingProblem.OutsideHours), check(draft(start = LocalTime(22, 0), end = LocalTime(23, 30))))
        assertEquals(emptyList(), check(draft(start = LocalTime(8, 0), end = LocalTime(23, 0))))
    }

    @Test
    fun aBookingLastsAtLeastHalfAnHourAndEndsAfterItStarts() {
        assertEquals(listOf(BookingProblem.TooShort), check(draft(start = LocalTime(12, 0), end = LocalTime(12, 20))))
        assertEquals(emptyList(), check(draft(start = LocalTime(12, 0), end = LocalTime(12, 30))))
        assertEquals(listOf(BookingProblem.EndNotAfterStart), check(draft(start = LocalTime(14, 0), end = LocalTime(13, 0))))
    }

    @Test
    fun aStartThatHasPassedIsRefused() {
        assertEquals(listOf(BookingProblem.Past), check(draft(date = today, start = LocalTime(12, 0), end = LocalTime(13, 0))))
        assertEquals(emptyList(), check(draft(date = today, start = LocalTime(12, 30), end = LocalTime(13, 0))))
    }

    @Test
    fun theDayMustBeInsideTheHorizon() {
        // max_days 7 is exclusive: 21 December is the last day.
        assertEquals(emptyList(), check(draft(date = LocalDate(2026, 12, 21))))
        assertEquals(listOf(BookingProblem.OutsideHorizon), check(draft(date = LocalDate(2026, 12, 22))))
        assertEquals(listOf(BookingProblem.OutsideHorizon), check(draft(), bookable = room.copy(minDays = 2)))
    }

    @Test
    fun anOverlapNamesTheFirstBusyTimeOfTheDay() {
        val busy = listOf(
            BusyInterval(at(tomorrow, 13, 30), at(tomorrow, 15, 0)),
            BusyInterval(at(tomorrow, 11, 0), at(tomorrow, 12, 30)),
        )
        assertEquals(listOf(BookingProblem.Overlap(LocalTime(11, 0), LocalTime(12, 30))), check(draft(), busy))
        // Touching ends do not overlap.
        assertEquals(emptyList(), check(draft(start = LocalTime(12, 30), end = LocalTime(13, 30)), busy))
    }

    @Test
    fun aBookingFromTheDayBeforeIsClippedToTheMorning() {
        val busy = listOf(BusyInterval(at(today, 22, 0), at(tomorrow, 9, 0)))
        assertEquals(
            listOf(BookingProblem.Overlap(DaySlots.OPENS, LocalTime(9, 0))),
            check(draft(start = LocalTime(8, 0), end = LocalTime(10, 0)), busy),
        )
    }

    @Test
    fun withoutTheBusyTimeNoOverlapIsReported() {
        assertEquals(emptyList(), check(draft(), busy = null))
    }

    @Test
    fun theParticipantsAreWithinTheRoomsCapacity() {
        assertEquals(listOf(BookingProblem.Participants(2, 6)), check(draft(participants = 1)))
        assertEquals(listOf(BookingProblem.Participants(2, 6)), check(draft(participants = 7)))
        assertEquals(listOf(BookingProblem.Participants(2, 6)), check(draft(participants = null)))
        assertEquals(emptyList(), check(draft(participants = 6)))
        // No bound at all: at least one, any number above.
        val open = room.copy(minCapacity = null, maxCapacity = null)
        assertEquals(listOf(BookingProblem.Participants(1, null)), check(draft(participants = 0), bookable = open))
        assertEquals(emptyList(), check(draft(participants = 500), bookable = open))
    }

    @Test
    fun theNameMustNotBeBlank() {
        assertEquals(listOf(BookingProblem.NoTitle), check(draft(title = "  ")))
    }

    @Test
    fun thePhoneFitsTheFormInAnyCommonSpelling() {
        listOf("+7 (912) 345-67-89", "+79123456789", "89123456789", "8 912 345 67 89").forEach {
            assertEquals(emptyList(), check(draft(phone = it)), it)
        }
        listOf("", "12345", "+7 (812) 345-67", "+1 (912) 345-67-89").forEach {
            assertEquals(listOf(BookingProblem.Phone), check(draft(phone = it)), it)
        }
    }

    @Test
    fun everyBrokenRuleIsReportedInTheFormsOrder() {
        val problems = check(draft(date = today, start = LocalTime(7, 0), end = LocalTime(7, 10), title = "", participants = 0, phone = "1"))
        assertEquals(
            listOf(
                BookingProblem.OutsideHours,
                BookingProblem.TooShort,
                BookingProblem.Past,
                BookingProblem.NoTitle,
                BookingProblem.Participants(2, 6),
                BookingProblem.Phone,
            ),
            problems,
        )
    }

    @Test
    fun theDraftKeepsThePhoneAndTheNameOutOfLogs() {
        val text = draft(title = "Секретное", phone = "+7 (912) 345-67-89").toString()
        assertFalse("912" in text)
        assertFalse("Секретное" in text)
    }

    @Test
    fun theFormIsOfferedForTheGroupOfCoworkingsAndMeetingRoomsOnly() {
        assertTrue(BookingScope.offersForm(room.copy(groupId = 4)))
        // The quiet coworking is a category of group 4.
        assertTrue(BookingScope.offersForm(room.copy(groupId = 4, categoryId = 1262)))
        // The general classrooms take competing requests and are still booked on the site.
        assertFalse(BookingScope.offersForm(room.copy(groupId = 6, competingRequests = true)))
        assertFalse(BookingScope.offersForm(room.copy(groupId = 2)))
        assertFalse(BookingScope.offersForm(room.copy(groupId = 0, categoryId = 1262)))
    }

    @Test
    fun someoneElsesBookingThatIsNotAgreedLeavesTheTimeOpenOnlyInARoomTakingCompetingRequests() {
        val competing = room.copy(groupId = 6, competingRequests = true)
        val strict = room.copy(groupId = 4, competingRequests = false)

        assertFalse(competing.takenBy(statusId = 2, own = false))
        assertTrue(strict.takenBy(statusId = 2, own = false))
        // Agreed takes the time everywhere, and so does the student's own booking in any busy status.
        listOf(competing, strict).forEach { room ->
            assertTrue(room.takenBy(statusId = 1, own = false))
            assertTrue(room.takenBy(statusId = 2, own = true))
            assertTrue(room.takenBy(statusId = 6, own = true))
        }
        // A booking without a status takes the time, as nobody can tell it is not agreed.
        assertTrue(competing.takenBy(statusId = null, own = false))
    }
}
