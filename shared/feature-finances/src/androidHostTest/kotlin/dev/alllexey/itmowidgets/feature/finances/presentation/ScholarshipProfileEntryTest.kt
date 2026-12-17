package dev.alllexey.itmowidgets.feature.finances.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.finances.FinancesHarness
import dev.alllexey.itmowidgets.shared.feature.finances.FinancesStrings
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

/** Today is 8 November 2026 in Moscow. */
class ScholarshipProfileEntryTest {

    private val dispatcher = StandardTestDispatcher()
    private val harness = FinancesHarness(dispatcher)

    @Test
    fun aStudentWithPayoutsHasTheRowWithNothingAtItsEnd() = runTest(dispatcher) {
        harness.scholarship("scholarship-payouts.json")

        assertEquals(
            ProfileEntry(
                id = "scholarship",
                icon = AppIcon.ACCOUNT_BALANCE,
                title = UiText.Res(FinancesStrings.scholarship_title),
                status = null,
                route = AppRoutes.Scholarship,
            ),
            entry(),
        )
    }

    @Test
    fun anAssignedScholarshipBeforeItsFirstPayoutHasTheRowWithNothingAtItsEnd() = runTest(dispatcher) {
        harness.scholarship("scholarship-empty.json", "scholarship-assignments.json")

        val entry = entry()

        assertEquals(AppRoutes.Scholarship, entry?.route)
        assertNull(entry?.status)
    }

    @Test
    fun noPayoutAndNoAssignedScholarshipHasNoRow() = runTest(dispatcher) {
        harness.scholarship("scholarship-empty.json")

        assertNull(entry())
    }

    @Test
    fun noRowBeforeAnyAnswer() = runTest(dispatcher) {
        harness.offline = true

        assertNull(entry())
    }

    @Test
    fun aRecentAnswerIsReadFromTheDeviceAndAnOldOneIsAskedAgain() = runTest(dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        harness.scholarshipRepository().refresh()

        harness.clock.advanceBy(1.hours)
        assertEquals(AppRoutes.Scholarship, entry()?.route)
        assertEquals(1, harness.paths().count { it == FinancesHarness.PAYOUTS })

        harness.scholarship("scholarship-empty.json")
        harness.clock.advanceBy(3.hours)
        assertNull(entry())
        assertEquals(2, harness.paths().count { it == FinancesHarness.PAYOUTS })
    }

    @Test
    fun offlineTheRowFollowsTheStoredAnswer() = runTest(dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        harness.scholarshipRepository().refresh()
        harness.offline = true
        harness.clock.advanceBy(1.days)

        assertEquals(AppRoutes.Scholarship, entry()?.route)
    }

    /** The row a new Профиль reads, once the refresh it may start has landed. */
    private fun TestScope.entry(): ProfileEntry? {
        val values = mutableListOf<ProfileEntry?>()
        val source = ScholarshipProfileEntrySource(harness.scholarshipRepository(), harness.clock)
        val reading = launch { source.observe().collect { values += it } }
        advanceUntilIdle()
        reading.cancel()
        return values.last()
    }
}
