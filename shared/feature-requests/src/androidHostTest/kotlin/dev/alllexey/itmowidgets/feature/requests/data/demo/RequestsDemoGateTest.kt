package dev.alllexey.itmowidgets.feature.requests.data.demo

import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetEvent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetViewModel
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
import kotlin.test.assertTrue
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

    @Test
    fun everyDemoRequestHasASheetAndItsFictionalPdfOpensWithoutTheNetwork() = runTest(main.dispatcher) {
        val harness = RequestsHarness(main.dispatcher, demo = true)
        val repository = harness.repository()
        repository.refresh()
        val events = mutableListOf<RequestSheetEvent>()

        for (row in (RequestsViewModel(repository, harness.time).also { advanceUntilIdle() }.uiState.value.content as RequestsContent.Shown).rows) {
            val sheet = RequestSheetViewModel(repository, harness.time).also { it.start(row.id); advanceUntilIdle() }
            val shown = sheet.uiState.value.content as RequestSheetContent.Shown
            assertTrue(shown.fields.isNotEmpty())
            val collecting = launch { sheet.events.collect { events += it } }
            shown.files.forEach { file ->
                sheet.openFile(file.key)
                advanceUntilIdle()
                assertEquals("application/pdf", harness.saved.file?.second)
                assertTrue(harness.saved.file!!.third.decodeToString().startsWith("%PDF-1.4"))
            }
            collecting.cancel()
        }

        // Three requests have the application, the processed certificate also its ready document.
        assertEquals(4, events.size)
        assertEquals(emptyList<HttpRequestData>(), harness.requests)
    }
}
