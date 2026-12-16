package dev.alllexey.itmowidgets.feature.requests.data.demo

import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCancelOutcome
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCancelUi
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogViewModel
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormInput
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormOptions
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormViewModel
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
    @Test
    fun theDemoOffersTheCancelOnItsRequestInWorkAndRefusesItBeforeAnyClient() = runTest(main.dispatcher) {
        val harness = RequestsHarness(main.dispatcher, demo = true)
        val repository = harness.repository()
        repository.refresh()

        val sheet = RequestSheetViewModel(repository, harness.time).also { it.start(990_004); advanceUntilIdle() }
        assertEquals(RequestCancelUi.Offered(), sheet.uiState.value.cancel)
        sheet.askCancel()
        sheet.confirmCancel()
        advanceUntilIdle()

        assertEquals(RequestCancelUi.Offered(problem = AppError.DemoUnavailable.toUiText()), sheet.uiState.value.cancel)
        assertEquals(RequestCancelOutcome.Failed(AppError.DemoUnavailable), repository.cancel(990_004))
        // A processed demo request offers none.
        val processed = RequestSheetViewModel(repository, harness.time).also { it.start(990_003); advanceUntilIdle() }
        assertEquals(null, processed.uiState.value.cancel)
        assertEquals(emptyList<HttpRequestData>(), harness.requests)
    }

    @Test
    fun theDemoCatalogAndFormsWorkOnTheFixtureAndTheSubmitSendsNothing() = runTest(main.dispatcher) {
        val harness = RequestsHarness(main.dispatcher, demo = true)
        val forms = harness.formRepository(harness.repository())

        val catalog = RequestCatalogViewModel(forms).also { advanceUntilIdle() }.uiState.value.content as RequestCatalogContent.Shown
        val rows = catalog.sections.flatMap { it.rows }
        assertEquals(listOf(2706L, 2846L, 3146L, 3706L, 2966L), rows.map { it.templateId })
        // The demo refuses my.itmo.ru, so it lists no template that opens the website.
        assertTrue(rows.none { it.website })

        for (row in rows) {
            val form = RequestFormViewModel(forms, harness.time).also { it.start(row.templateId); advanceUntilIdle() }
            val content = form.uiState.value.content
            if (row.templateId == 3706L) {
                assertTrue(content is RequestFormContent.Closed, "$content")
                continue
            }
            val editing = content as RequestFormContent.Editing
            // Every visible dictionary has its fictional options.
            editing.fields.filter { it.input == RequestFormInput.CHOICE }.forEach { assertTrue(it.options is RequestFormOptions.Ready, "$it") }
        }

        val form = RequestFormViewModel(forms, harness.time).also { it.start(2706); advanceUntilIdle() }
        form.select(103, "4")
        advanceUntilIdle()
        assertTrue(104L in (form.uiState.value.content as RequestFormContent.Editing).fields.map { it.id }, "the organization shows")
        form.setText(104, "ООО Пример")
        form.next()
        advanceUntilIdle()
        form.send()
        advanceUntilIdle()

        assertEquals(AppError.DemoUnavailable.toUiText(), (form.uiState.value.content as RequestFormContent.Confirming).banner)
        assertEquals(emptyList<HttpRequestData>(), harness.requests)
    }
}
