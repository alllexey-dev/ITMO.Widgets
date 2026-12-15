package dev.alllexey.itmowidgets.feature.booking.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.booking.BookingHarness
import dev.alllexey.itmowidgets.shared.feature.booking.BookingStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** Now is Tuesday 15 December 2026, 12:00 in Moscow. */
class RoomBookingsProfileEntryTest {

    private val dispatcher = StandardTestDispatcher()
    private val harness = BookingHarness(dispatcher)

    @Test
    fun withBookingsTheRowNamesTheNearestUpcomingOneAndOpensTheList() = runTest(dispatcher) {
        assertEquals(
            ProfileEntry(
                id = "booking",
                icon = AppIcon.EVENT_AVAILABLE,
                title = UiText.Res(BookingStrings.booking_title),
                status = UiText.Dynamic("16 дек., 16:00"),
                route = AppRoutes.RoomBookings,
            ),
            entry(),
        )
    }

    @Test
    fun withNothingUpcomingTheRowStaysWithoutAStatus() = runTest(dispatcher) {
        harness.repository().refresh()
        // A month later every booking of the fixture is over.
        harness.clock.advanceBy(30.days)
        harness.offline = true

        val entry = entry()
        assertEquals(AppRoutes.RoomBookings, entry?.route)
        assertNull(entry?.status)
    }

    @Test
    fun withoutAnyBookingThereIsNoRow() = runTest(dispatcher) {
        for (answer in listOf("my-empty.json", "my-null.json")) {
            harness.answer = answer
            harness.clock.advanceBy(1.days)

            assertNull(entry(), answer)
        }
    }

    @Test
    fun aRecentAnswerIsReadFromTheDeviceAndAnOldOneIsAskedAgain() = runTest(dispatcher) {
        harness.repository().refresh()

        harness.clock.advanceBy(1.hours)
        assertEquals(AppRoutes.RoomBookings, entry()?.route)
        assertEquals(1, harness.paths().size)

        harness.answer = "my-empty.json"
        harness.clock.advanceBy(3.hours)
        assertNull(entry())
        assertEquals(2, harness.paths().size)
    }

    @Test
    fun offlineOrWithAnUnreadableAnswerTheRowFollowsTheStoredAnswer() = runTest(dispatcher) {
        harness.repository().refresh()
        harness.offline = true
        harness.clock.advanceBy(1.days)
        assertEquals(AppRoutes.RoomBookings, entry()?.route)

        harness.offline = false
        harness.answer = "my-garbled.json"
        harness.clock.advanceBy(1.days)
        assertEquals(AppRoutes.RoomBookings, entry()?.route)
    }

    /** The row a new Профиль reads, once the refresh it may start has landed. */
    private fun TestScope.entry(): ProfileEntry? {
        val values = mutableListOf<ProfileEntry?>()
        val source = RoomBookingsProfileEntrySource(harness.repository(), harness.clock, harness.time)
        val reading = launch { source.observe().collect { values += it } }
        advanceUntilIdle()
        reading.cancel()
        return values.last()
    }
}
