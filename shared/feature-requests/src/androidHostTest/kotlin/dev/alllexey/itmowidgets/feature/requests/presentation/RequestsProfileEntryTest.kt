package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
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

class RequestsProfileEntryTest {

    private val dispatcher = StandardTestDispatcher()
    private val harness = RequestsHarness(dispatcher)

    @Test
    fun theRowCountsTheRequestsNotKnownToBeFinalAndOpensTheList() = runTest(dispatcher) {
        harness.answers("my.json")

        assertEquals(
            ProfileEntry(
                id = "requests",
                icon = AppIcon.ASSIGNMENT,
                title = UiText.Res(RequestsStrings.requests_title),
                status = UiText.Res(RequestsStrings.requests_open_count, listOf(2)),
                route = AppRoutes.Requests,
            ),
            entry(),
        )
    }

    @Test
    fun withEveryRequestProcessedOrNoneTheRowStaysWithoutACount() = runTest(dispatcher) {
        for (answer in listOf("my-processed.json", "my-empty.json")) {
            harness.answers(answer)
            harness.clock.advanceBy(1.days)

            val entry = entry()
            assertEquals(AppRoutes.Requests, entry?.route, answer)
            assertNull(entry?.status, answer)
        }
    }

    @Test
    fun beforeAnyAnswerTheRowIsShownWithoutACount() = runTest(dispatcher) {
        harness.offline = true

        val entry = entry()

        assertEquals(AppRoutes.Requests, entry?.route)
        assertNull(entry?.status)
    }

    @Test
    fun aRecentAnswerIsReadFromTheDeviceAndAnOldOneIsAskedAgain() = runTest(dispatcher) {
        harness.answers("my.json")
        harness.repository().refresh()

        harness.clock.advanceBy(1.hours)
        assertEquals(UiText.Res(RequestsStrings.requests_open_count, listOf(2)), entry()?.status)
        assertEquals(1, harness.paths().size)

        harness.answers("my-processed.json")
        harness.clock.advanceBy(3.hours)
        assertNull(entry()?.status)
        assertEquals(2, harness.paths().size)
    }

    @Test
    fun offlineTheCountFollowsTheStoredAnswer() = runTest(dispatcher) {
        harness.answers("my.json")
        harness.repository().refresh()
        harness.offline = true
        harness.clock.advanceBy(1.days)

        assertEquals(UiText.Res(RequestsStrings.requests_open_count, listOf(2)), entry()?.status)
    }

    /** The row a new Профиль reads, once the refresh it may start has landed. */
    private fun TestScope.entry(): ProfileEntry? {
        val values = mutableListOf<ProfileEntry?>()
        val source = RequestsProfileEntrySource(harness.repository(), harness.clock)
        val reading = launch { source.observe().collect { values += it } }
        advanceUntilIdle()
        reading.cancel()
        return values.last()
    }
}
