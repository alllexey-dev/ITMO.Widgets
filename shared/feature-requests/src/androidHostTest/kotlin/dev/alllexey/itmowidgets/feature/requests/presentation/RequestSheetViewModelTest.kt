package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.feature.requests.data.RequestsRepositoryImpl
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** A request's sheet over my.itmo. Today is 15 December 2026 in Moscow. */
class RequestSheetViewModelTest {

    private val main = TestMainDispatcher()
    private lateinit var harness: RequestsHarness
    private lateinit var repository: RequestsRepositoryImpl

    @BeforeTest
    fun setUp() {
        main.install()
        harness = RequestsHarness(main.dispatcher)
        repository = harness.repository()
        harness.answers("my.json")
    }

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun theSheetShowsTheListsRequestItsFilesAndEveryFieldType() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")
        repository.refresh()

        val state = sheet(5003).uiState.value

        assertEquals(
            RequestHeader(
                "Справка об обучении",
                UiText.Res(RequestsStrings.requests_filed_updated, listOf("1 декабря", "3 декабря")),
                UiText.Dynamic("Обработана"),
                tone = RequestStatusTone.PROCESSED,
            ),
            state.header,
        )
        assertEquals("Справка готова: \"электронная копия\" приложена.", state.notice)
        val shown = state.content as RequestSheetContent.Shown
        assertEquals(
            listOf(
                RequestFieldRow("Язык справки", UiText.Dynamic("Русский")),
                RequestFieldRow("Куда предоставляется", UiText.Dynamic("В банк, По месту работы")),
                RequestFieldRow("Количество экземпляров", UiText.Dynamic("2")),
                RequestFieldRow("Период обучения с", UiText.Dynamic("1 сентября 2025")),
                RequestFieldRow("Когда удобно забрать", UiText.Dynamic("18 декабря 2026, 14:30")),
                RequestFieldRow("Скан согласия", UiText.Res(RequestsStrings.requests_field_file), quiet = true),
                RequestFieldRow("Комментарий \"для офиса\"", UiText.Res(RequestsStrings.requests_field_empty), quiet = true),
                // A date my.itmo did not write as a date stays as written.
                RequestFieldRow("Дата окончания", UiText.Dynamic("до конца года")),
                RequestFieldRow("Блок сведений", UiText.Dynamic("Сведения 1")),
            ),
            shown.fields,
        )
        // The second file of the same id is the same bytes: one row. A path that is no id cannot be opened here.
        assertEquals(
            listOf(
                RequestFileRow(
                    "5003", UiText.Dynamic("Заявление"), UiText.Res(RequestsStrings.requests_file_application),
                    RequestFileStatus.READY,
                ),
                RequestFileRow(
                    "5103", UiText.Dynamic("Справка об обучении.pdf"), UiText.Res(RequestsStrings.requests_file_ready),
                    RequestFileStatus.READY,
                ),
                RequestFileRow(
                    "file-2", UiText.Dynamic("Опись"), UiText.Res(RequestsStrings.requests_file_unnamed),
                    RequestFileStatus.UNAVAILABLE, UiText.Res(RequestsStrings.requests_file_unavailable),
                ),
            ),
            shown.files,
        )
        assertEquals(listOf(RequestsHarness.MY, "/api/requests/my/5003"), harness.paths())
    }

    @Test
    fun theSheetNamesARefusalEvenWhenTheListOnlySaysProcessed() = runTest(main.dispatcher) {
        harness.details[5003L] = harness.fixture("details.json")
            .replace("processed", "rejected")
            .replace("Обработана", "Отклонена")
        repository.refresh()

        val state = sheet(5003).uiState.value
        val header = assertNotNull(state.header)

        assertEquals(UiText.Dynamic("Отклонена"), header.status)
        assertEquals(RequestStatusTone.REJECTED, header.tone)
        assertNull(state.cancel)
    }

    @Test
    fun aDeepLinkWithOnlyARejectedTagNamesTheRefusalAndDoesNotOfferCancellation() = runTest(main.dispatcher) {
        harness.details[5009L] = harness.fixture("details.json")
            .replace("processed", "rejected")
            .replace("Обработана", "")

        val state = sheet(5009).uiState.value

        assertEquals(UiText.Res(RequestsStrings.requests_status_rejected), state.header?.status)
        assertEquals(RequestStatusTone.REJECTED, state.header?.tone)
        assertNull(state.notice)
        assertNull(state.cancel)
    }

    @Test
    fun aProcessedLabelWithoutATagDoesNotChangeTheCancellationRule() = runTest(main.dispatcher) {
        harness.details[5009L] = harness.fixture("details.json").replace("processed", "")

        val state = sheet(5009).uiState.value

        assertEquals(UiText.Dynamic("Обработана"), state.header?.status)
        assertEquals(RequestStatusTone.PROCESSED, state.header?.tone)
        assertTrue(state.cancel is RequestCancelUi.Offered)
    }

    @Test
    fun aRequestWithoutFieldsOrFilesShowsNeither() = runTest(main.dispatcher) {
        harness.details(5004, "details-in-work.json")
        repository.refresh()

        val state = sheet(5004).uiState.value

        assertEquals(RequestSheetContent.Shown(emptyList(), emptyList()), state.content)
        assertEquals(RequestStatusTone.PENDING, state.header!!.tone)
        assertNull(state.notice)
    }

    @Test
    fun aRequestTheListLacksTakesItsNameAndStatusFromMyItmo() = runTest(main.dispatcher) {
        harness.details(5009, "details.json")

        val state = sheet(5009).uiState.value

        assertEquals(
            RequestHeader("Справка об обучении", null, UiText.Dynamic("Обработана"), tone = RequestStatusTone.PROCESSED),
            state.header,
        )
    }

    @Test
    fun offlineTheListsRequestShowsWithTheErrorAndARetryLoads() = runTest(main.dispatcher) {
        repository.refresh()
        harness.offline = true

        val viewModel = sheet(5003)
        assertEquals(RequestSheetContent.Failed(AppError.Network.toUiText()), viewModel.uiState.value.content)
        assertEquals("Справка об обучении", viewModel.uiState.value.header?.name)

        harness.offline = false
        harness.details(5003, "details.json")
        viewModel.retry()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.content is RequestSheetContent.Shown)
    }

    @Test
    fun aSheetOpenedAgainShowsTheLastAnswerOfThisProcessAlsoOffline() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")
        repository.refresh()
        sheet(5003)

        harness.offline = true
        val again = sheet(5003).uiState.value

        assertEquals(9, (again.content as RequestSheetContent.Shown).fields.size)
        // The answer is never written to the disk: a restart offline has only the list.
        val restarted = RequestSheetViewModel(harness.repository(), harness.time).also { it.start(5003); advanceUntilIdle() }
        assertEquals(RequestSheetContent.Failed(AppError.Network.toUiText()), restarted.uiState.value.content)
    }

    @Test
    fun aTapDownloadsTheApplicationSavesItAsAPdfAndOpensIt() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")
        harness.downloads[5003] = PDF
        repository.refresh()
        val viewModel = sheet(5003)
        val events = mutableListOf<RequestSheetEvent>()
        val collecting = launch { viewModel.events.collect { events += it } }
        val statuses = mutableListOf<RequestFileStatus>()
        val watching = launch { viewModel.uiState.collect { statuses += file(it, "5003").status } }
        advanceUntilIdle()

        viewModel.openFile("5003")
        advanceUntilIdle()
        collecting.cancel()
        watching.cancel()

        assertEquals(listOf(RequestFileStatus.READY, RequestFileStatus.DOWNLOADING, RequestFileStatus.READY), statuses)

        assertEquals(
            listOf<RequestSheetEvent>(RequestSheetEvent.OpenFile("5003", "content://test.files/requests/Заявление.pdf", "application/pdf")),
            events,
        )
        assertEquals("Заявление.pdf", harness.saved.file?.first)
        assertEquals(RequestFileStatus.READY, file(viewModel, "5003").status)
        assertEquals("/api/requests/my/5003/download", harness.paths().last())
    }

    @Test
    fun aReadyFileDownloadsByItsOwnId() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")
        harness.downloads[5103] = PDF
        repository.refresh()
        val viewModel = sheet(5003)

        viewModel.openFile("5103")
        advanceUntilIdle()

        assertEquals("Справка об обучении.pdf", harness.saved.file?.first)
        assertEquals("/api/requests/my/5103/download", harness.paths().last())
    }

    @Test
    fun aFailedDownloadSaysWhyOnTheFileAndATapTriesAgain() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")
        repository.refresh()
        val viewModel = sheet(5003)

        harness.offline = true
        viewModel.openFile("5003")
        advanceUntilIdle()
        assertEquals(RequestFileStatus.FAILED, file(viewModel, "5003").status)
        assertEquals(UiText.Res(RequestsStrings.requests_file_offline), file(viewModel, "5003").note)

        harness.offline = false
        harness.downloads[5003] = PDF
        viewModel.openFile("5003")
        advanceUntilIdle()
        assertEquals(RequestFileStatus.READY, file(viewModel, "5003").status)
        assertNull(file(viewModel, "5003").note)
    }

    @Test
    fun withoutAViewerTheFileSaysSo() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")
        repository.refresh()
        val viewModel = sheet(5003)

        viewModel.onOpenFailed("5003")
        advanceUntilIdle()

        assertEquals(UiText.Res(RequestsStrings.requests_file_no_viewer), file(viewModel, "5003").note)
    }

    @Test
    fun aFileThatIsNoPdfKeepsItsNameAndOpensAsBytes() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")
        harness.downloads[5003] = "plain text".encodeToByteArray()
        repository.refresh()
        val viewModel = sheet(5003)
        val events = mutableListOf<RequestSheetEvent>()
        val collecting = launch { viewModel.events.collect { events += it } }

        viewModel.openFile("5003")
        advanceUntilIdle()
        collecting.cancel()

        assertEquals("Заявление", harness.saved.file?.first)
        assertEquals("application/octet-stream", (events.single() as RequestSheetEvent.OpenFile).mimeType)
    }

    @Test
    fun signOutRemovesTheAnswersAndTheSavedFile() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")
        harness.downloads[5003] = PDF
        repository.refresh()
        sheet(5003).openFile("5003")
        advanceUntilIdle()

        repository.clearSessionData()

        assertNull(harness.saved.file)
        assertNull(repository.storedDetails(5003))
        assertNull(repository.observe().first())
    }

    @Test
    fun aFileThatLandsAfterSignOutIsNotSaved() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")
        harness.downloads[5003] = PDF
        repository.refresh()
        val viewModel = sheet(5003)
        advanceUntilIdle()

        harness.beforeAnswer = { repository.clearSessionData() }
        viewModel.openFile("5003")
        advanceUntilIdle()

        assertNull(harness.saved.file)
        assertEquals(RequestFileStatus.FAILED, file(viewModel, "5003").status)
    }

    @Test
    fun anotherAccountsStoredListTakesTheSavedFileWithIt() = runTest(main.dispatcher) {
        repository.refresh()

        harness.isu = 100002
        harness.offline = true
        harness.repository().observe().first()

        assertTrue(harness.saved.cleared > 0)
    }

    @Test
    fun noRequestTextReachesAnExceptionOrToString() = runTest(main.dispatcher) {
        harness.details(5003, "details.json")

        val details = repository.details(5003)

        assertFalse("Русский" in details.toString())
        assertFalse("Справка" in details.toString())
    }

    private fun TestScope.sheet(id: Long) = RequestSheetViewModel(repository, harness.time).also {
        it.start(id)
        advanceUntilIdle()
    }

    private fun file(viewModel: RequestSheetViewModel, key: String) = file(viewModel.uiState.value, key)

    private fun file(state: RequestSheetUiState, key: String) =
        (state.content as RequestSheetContent.Shown).files.single { it.key == key }

    private companion object {
        val PDF = "%PDF-1.4\n%%EOF\n".encodeToByteArray()
    }

    @Test
    fun anEnteredFileOpensByItsDataAndBlocksReadAsNumberedLines() = runTest(main.dispatcher) {
        harness.details(5003, "details-files.json")
        harness.enteredFiles["synthetic-stored-0001"] = PDF
        repository.refresh()
        val viewModel = sheet(5003)
        val events = mutableListOf<RequestSheetEvent>()
        val collecting = launch { viewModel.events.collect { events += it } }
        advanceUntilIdle()

        val fields = (viewModel.uiState.value.content as RequestSheetContent.Shown).fields
        val scan = assertNotNull(fields[0].file)
        assertEquals(UiText.Dynamic("Синтетический скан.pdf"), scan.name)
        assertEquals(RequestFileStatus.READY, scan.status)
        // A file my.itmo names without its data cannot be opened: its name stays as text.
        assertNull(fields[1].file)
        assertEquals(UiText.Dynamic("Синтетическое согласие.pdf"), fields[1].value)
        assertEquals(
            listOf(
                RequestBlockRow(
                    "Дисциплина 1",
                    listOf(
                        RequestFieldRow("Название", UiText.Dynamic("Синтетическая дисциплина")),
                        RequestFieldRow("Кредиты", UiText.Dynamic("5")),
                        RequestFieldRow("Дата", UiText.Dynamic("20 июня 2026")),
                    ),
                ),
                RequestBlockRow("Дисциплина 2", listOf(RequestFieldRow("Название", UiText.Dynamic("Вторая дисциплина")))),
            ),
            fields[2].blocks,
        )

        viewModel.openFile(scan.key)
        advanceUntilIdle()
        collecting.cancel()

        assertTrue(RequestsHarness.ENTERED_FILE + "synthetic-stored-0001" in harness.paths())
        assertEquals("application/pdf", (events.single() as RequestSheetEvent.OpenFile).mimeType)
        assertEquals("Синтетический скан.pdf", harness.saved.file?.first)
    }
}
