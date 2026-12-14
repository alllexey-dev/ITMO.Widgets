package dev.alllexey.itmowidgets.feature.booking.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class RoomBookingAgendaTest {

    private val now = Instant.parse("2026-12-15T09:00:00Z")
    private val room = BookedRoom("Переговорная", "0001", "Синтетический корпус", "Тестовая ул., 1")

    private fun booking(id: Long, start: Instant, end: Instant = start + 1.hours, status: BookingStatus = BookingStatus.AGREED) =
        RoomBooking(id, room, start, end, status, "", "", 0, null, emptyList())

    @Test
    fun activeBookingsNotOverYetAreUpcomingTheNearestFirstAndOneGoingOnLeads() {
        val agenda = RoomBookingAgenda.of(
            listOf(
                booking(1, now + 48.hours),
                booking(2, now - 30.minutes),
                booking(3, now + 2.hours, status = BookingStatus.SENT),
            ),
            now,
        )

        assertEquals(listOf(2L, 3L, 1L), agenda.upcoming.map { it.id })
        assertEquals(2L, agenda.next?.id)
    }

    @Test
    fun everyActiveStatusIsUpcomingAndRejectedCancelledAndDoneArePastWhateverTheirDay() {
        val future = now + 24.hours
        val bookings = BookingStatus.entries.mapIndexed { index, status -> booking(index.toLong(), future, status = status) }

        val agenda = RoomBookingAgenda.of(bookings, now)

        assertEquals(
            listOf(
                BookingStatus.AGREED, BookingStatus.SENT, BookingStatus.DRAFT, BookingStatus.NEEDS_EDITING,
                BookingStatus.UNDER_REVIEW, BookingStatus.UNKNOWN,
            ),
            agenda.upcoming.map { it.status },
        )
        assertEquals(setOf(BookingStatus.REJECTED, BookingStatus.CANCELLED, BookingStatus.DONE), agenda.past.map { it.status }.toSet())
    }

    @Test
    fun thePastIsLatestFirstAndTiesKeepTheHigherIdFirst() {
        val agenda = RoomBookingAgenda.of(
            listOf(booking(1, now - 48.hours), booking(2, now - 3.hours), booking(3, now - 48.hours)),
            now,
        )

        assertEquals(listOf(2L, 3L, 1L), agenda.past.map { it.id })
        assertNull(agenda.next)
    }

    @Test
    fun anEndBeforeTheStartCountsAsEndingAtTheStart() {
        val ahead = booking(1, now + 1.hours, end = now - 5.hours)
        val behind = booking(2, now - 1.hours, end = now - 3.hours)

        val agenda = RoomBookingAgenda.of(listOf(ahead, behind), now)

        assertEquals(listOf(1L), agenda.upcoming.map { it.id })
        assertEquals(listOf(2L), agenda.past.map { it.id })
        assertEquals(false, ahead.hasValidEnd)
        assertEquals(ahead.start, ahead.effectiveEnd)
    }

    @Test
    fun anUnknownStatusIdIsUnknown() {
        assertEquals(BookingStatus.UNKNOWN, BookingStatus.of(42))
        assertEquals(BookingStatus.CANCELLED, BookingStatus.of(7))
    }
}
