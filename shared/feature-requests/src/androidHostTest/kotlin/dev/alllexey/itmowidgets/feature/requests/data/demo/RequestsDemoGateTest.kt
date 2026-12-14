package dev.alllexey.itmowidgets.feature.requests.data.demo

import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsProfileEntrySource
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsViewModel
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import io.ktor.client.request.HttpRequestData
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class RequestsDemoGateTest {

    private val main = TestMainDispatcher()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun theDemoShowsItsFixtureAndNoRequestLeavesTheDevice() = runTest(main.dispatcher) {
        val harness = RequestsHarness(main.dispatcher, demo = true)
        val repository = harness.repository()

        val state = RequestsViewModel(repository, harness.time).also { advanceUntilIdle() }.uiState.value
        val rows = mutableListOf<ProfileEntry?>()
        val reading = launch { RequestsProfileEntrySource(repository, harness.clock).observe().collect { rows += it } }
        advanceUntilIdle()
        reading.cancel()

        val shown = (state.content as RequestsContent.Shown).rows
        assertEquals(4, shown.size)
        assertEquals(listOf(true, false, false, false), shown.map { it.open })
        assertEquals(UiText.Res(RequestsStrings.requests_open_count, listOf(1)), rows.last()?.status)
        assertEquals(emptyList<HttpRequestData>(), harness.requests)
    }
}
