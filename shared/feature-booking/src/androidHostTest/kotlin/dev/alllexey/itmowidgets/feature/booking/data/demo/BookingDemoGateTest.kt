package dev.alllexey.itmowidgets.feature.booking.data.demo

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.testing.FakeRoomBookingGateway
import dev.alllexey.itmowidgets.feature.booking.BookingHarness
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsContent
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsProfileEntrySource
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsViewModel
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import io.ktor.client.request.HttpRequestData
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath

class BookingDemoGateTest {

    private val main = TestMainDispatcher()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun theDemoShowsItsFixtureAndTheRowAndNoRequestLeavesTheDevice() = runTest(main.dispatcher) {
        val harness = BookingHarness(main.dispatcher, demo = true)
        val repository = harness.repository()

        val state = RoomBookingsViewModel(repository, FakeRoomBookingGateway(), harness.time).also { advanceUntilIdle() }.uiState.value
        val rows = mutableListOf<ProfileEntry?>()
        val reading = launch {
            RoomBookingsProfileEntrySource(repository, harness.clock, harness.time).observe().collect { rows += it }
        }
        advanceUntilIdle()
        reading.cancel()

        val shown = assertIs<RoomBookingsContent.Shown>(state.content)
        assertEquals(listOf(900001L, 900002L, 900003L), shown.upcoming.map { it.id })
        assertEquals(listOf(900005L, 900004L), shown.past.map { it.id })
        assertEquals(AppRoutes.RoomBookings, rows.last()?.route)
        assertEquals(emptyList<HttpRequestData>(), harness.requests)
        assertFalse(harness.files.exists(BookingHarness.DIRECTORY.toPath()))
    }
}
