package dev.alllexey.itmowidgets.feature.finances.data.demo

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.today.TodayTodo
import dev.alllexey.itmowidgets.feature.finances.FinancesHarness
import dev.alllexey.itmowidgets.feature.finances.data.bell.ScholarshipBellSource
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipContent
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipProfileEntrySource
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipViewModel
import dev.alllexey.itmowidgets.feature.finances.presentation.TuitionContent
import dev.alllexey.itmowidgets.feature.finances.presentation.TuitionProfileEntrySource
import dev.alllexey.itmowidgets.feature.finances.presentation.TuitionTodoSource
import dev.alllexey.itmowidgets.feature.finances.presentation.TuitionViewModel
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import io.ktor.client.request.HttpRequestData
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class FinancesDemoGateTest {

    private val main = TestMainDispatcher()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun theDemoHasNoContractSoNoRowNoItemAndNoRequestLeavesTheDevice() = runTest(main.dispatcher) {
        val harness = FinancesHarness(main.dispatcher, demo = true)
        val repository = harness.repository()

        val state = TuitionViewModel(repository, harness.time).also { advanceUntilIdle() }.uiState.value
        val rows = mutableListOf<ProfileEntry?>()
        val todos = mutableListOf<List<TodayTodo>>()
        val reading = launch { TuitionProfileEntrySource(repository, harness.clock).observe().collect { rows += it } }
        val todoReading = launch { TuitionTodoSource(repository, harness.time).observe().collect { todos += it } }
        advanceUntilIdle()
        reading.cancel()
        todoReading.cancel()

        assertEquals(TuitionContent.NoContracts, state.content)
        assertNull(rows.last())
        assertEquals(emptyList(), todos.last())
        assertEquals(emptyList<HttpRequestData>(), harness.requests)
    }

    @Test
    fun theDemoShowsASyntheticScholarshipWithoutAnyRequestOrBellEvent() = runTest(main.dispatcher) {
        val harness = FinancesHarness(main.dispatcher, demo = true)
        val repository = harness.scholarshipRepository()

        val viewModel = ScholarshipViewModel(repository, harness.time).also { advanceUntilIdle() }
        viewModel.refresh()
        advanceUntilIdle()
        val rows = mutableListOf<ProfileEntry?>()
        val reading = launch { ScholarshipProfileEntrySource(repository, harness.clock).observe().collect { rows += it } }
        advanceUntilIdle()
        reading.cancel()

        val shown = viewModel.uiState.value.content as ScholarshipContent.Shown
        assertEquals(1, shown.assigned.size)
        assertTrue(shown.months.isNotEmpty())
        assertEquals(AppRoutes.Scholarship, rows.last()?.route)
        assertEquals(emptyList<HttpRequestData>(), harness.requests)
        assertEquals(emptyList(), ScholarshipBellSource(harness.scholarshipBell).observe().first())
    }
}
