package dev.alllexey.itmowidgets.feature.recap.presentation

import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.feature.recap.FakeRecapRepository
import dev.alllexey.itmowidgets.feature.recap.data.RecapPreferences
import dev.alllexey.itmowidgets.feature.recap.navigation.RecapRoutes
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class RecapCardViewModelTest {

    private val main = TestMainDispatcher()
    private val repository = FakeRecapRepository()
    private val preferences = InMemoryPreferencesDataStore()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun theCardFollowsTheOffer() = runTest(main.dispatcher) {
        repository.offered.value = false
        val viewModel = card()
        assertFalse(viewModel.uiState.value.shown)

        repository.offered.value = true
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.shown)
    }

    @Test
    fun aClosedCardStaysClosedInTheNextRunAndTheRowInProfileStays() = runTest(main.dispatcher) {
        val viewModel = card()
        viewModel.hide()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.shown)
        assertFalse(card().uiState.value.shown)
        assertEquals(RecapRoutes.Recap, RecapProfileEntrySource(repository).observe().first()?.route)
    }

    @Test
    fun theRowLeavesWithTheOffer() = runTest(main.dispatcher) {
        repository.offered.value = false

        assertNull(RecapProfileEntrySource(repository).observe().first())
    }

    @Test
    fun theYearIsCollectedOnceAndTheFilesAreFetchedAfterTheAnimation() = runTest(main.dispatcher) {
        val viewModel = card()
        assertEquals(0, repository.prepared)

        repeat(2) { viewModel.onShown() }
        advanceUntilIdle()
        assertEquals(1, repository.prepared)
        assertNull(viewModel.uiState.value.ahead)

        viewModel.onPlayed()
        advanceUntilIdle()
        assertEquals("${FakeRecapRepository.URL}#ahead", viewModel.uiState.value.ahead)

        viewModel.onAheadDone()
        advanceUntilIdle()
        assertEquals(RecapCardUiState(shown = true, played = true), viewModel.uiState.value)
    }

    private fun TestScope.card(): RecapCardViewModel =
        RecapCardViewModel(repository, RecapPreferences(preferences)).also {
            backgroundScope.launch { it.uiState.collect {} }
            advanceUntilIdle()
        }
}
