package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.shared.core.CorePlurals
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath

/** `Заявки и справки` over my.itmo. Today is 15 December 2026 in Moscow. */
class RequestsViewModelTest {

    private val main = TestMainDispatcher()
    private lateinit var harness: RequestsHarness

    @BeforeTest
    fun setUp() {
        main.install()
        harness = RequestsHarness(main.dispatcher)
    }

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun everyRequestShowsNewestFiledFirstWithItsDatesStatusAndComment() = runTest(main.dispatcher) {
        harness.answers("my.json")

        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(
            listOf(
                RequestRow(
                    5004, "Справка для военкомата", filed("13 декабря"), UiText.Dynamic("На рассмотрении"),
                    tone = RequestStatusTone.PENDING, notice = null,
                ),
                RequestRow(
                    5003, "Справка об обучении",
                    UiText.Res(RequestsStrings.requests_filed_updated, listOf("1 декабря", "3 декабря")),
                    UiText.Dynamic("Обработана"), tone = RequestStatusTone.PROCESSED,
                    notice = "Справка готова: \"электронная копия\" приложена.",
                ),
                RequestRow(
                    5002, "Заявление", filed("20 ноября"), UiText.Res(RequestsStrings.requests_status_unknown),
                    tone = RequestStatusTone.PENDING, notice = null,
                ),
                RequestRow(
                    5001, "Академическая справка", filed("20 октября 2025"), UiText.Dynamic("Обработана"),
                    tone = RequestStatusTone.PROCESSED, notice = null,
                ),
            ),
            (state.content as RequestsContent.Shown).rows,
        )
        assertEquals(UiText.Res(RequestsStrings.requests_open_count, listOf(2)), state.open)
        assertNull(state.stale)
        assertEquals(listOf(RequestsHarness.MY), harness.paths())
    }

    @Test
    fun aRefusalKeepsTheListsLabelAndRequiresNoDetailsCall() = runTest(main.dispatcher) {
        harness.answer = harness.fixture("my-processed.json").replace("Готово", "Заявка отклонена: нужна подпись")

        val state = viewModel().also { advanceUntilIdle() }.uiState.value
        val row = (state.content as RequestsContent.Shown).rows.single()

        assertEquals(UiText.Dynamic("Обработана"), row.status)
        assertEquals(RequestStatusTone.REJECTED, row.tone)
        assertNull(state.open)
        assertEquals(listOf(RequestsHarness.MY), harness.paths())
    }

    @Test
    fun theListAndProfileCountOnlyTheTwoPendingRequestsOnlineAndFromDisk() = runTest(main.dispatcher) {
        harness.answer = harness.fixture("my.json")
            .replace("\"status\": 1,", "\"status\": 42,")
            .replace("Справка готова: &quot;электронная копия&quot; приложена.", "Заявка отклонена, нужна подпись")
            .replaceFirst("\"notice\": \"\"", "\"notice\": \"Заявка отклонена\u2014нет печати\"")
        val count = UiText.Res(RequestsStrings.requests_open_count, listOf(2))

        for (offline in listOf(false, true)) {
            harness.offline = offline
            val repository = harness.repository()
            val list = RequestsViewModel(repository, harness.time)
            advanceUntilIdle()
            val state = list.uiState.value
            val profile = RequestsProfileEntrySource(repository, harness.clock).observe().first()

            assertEquals(count, state.open)
            assertEquals(count, profile?.status)
            assertEquals(offline, state.stale != null)
            val rows = (state.content as RequestsContent.Shown).rows
            assertEquals(2, rows.count { it.tone == RequestStatusTone.PENDING })
            assertEquals(
                listOf(5003L, 5001L),
                rows.filter { it.tone == RequestStatusTone.REJECTED }.map { it.id },
            )
        }
        assertTrue(harness.paths().all { it == RequestsHarness.MY })
    }

    @Test
    fun aProcessedRequestAloneLeavesNoOpenCount() = runTest(main.dispatcher) {
        harness.answers("my-processed.json")

        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(RequestStatusTone.PROCESSED, (state.content as RequestsContent.Shown).rows.single().tone)
        assertNull(state.open)
    }

    @Test
    fun aStudentWithoutRequestsSeesThatThereAreNone() = runTest(main.dispatcher) {
        harness.answers("my-empty.json")

        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(RequestsContent.Empty, state.content)
        assertNull(state.open)
    }

    @Test
    fun offlineAfterARestartTheStoredAnswerShowsWithItsAge() = runTest(main.dispatcher) {
        harness.answers("my.json")
        viewModel().also { advanceUntilIdle() }

        harness.offline = true
        harness.clock.advanceBy(2.hours)
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(4, (state.content as RequestsContent.Shown).rows.size)
        assertEquals(UiText.Res(RequestsStrings.requests_open_count, listOf(2)), state.open)
        assertEquals(UiText.Res(CoreStrings.common_updated_hours, listOf(2)), state.stale)
    }

    @Test
    fun anItmoErrorKeepsTheLastAnswerAndAPullThatWorksDropsTheAge() = runTest(main.dispatcher) {
        harness.answers("my.json")
        viewModel().also { advanceUntilIdle() }
        harness.answers("error.json")
        harness.clock.advanceBy(3.days)

        val viewModel = viewModel().also { advanceUntilIdle() }
        assertEquals(UiText.Plural(CorePlurals.common_updated_days, 3, listOf(3)), viewModel.uiState.value.stale)
        assertTrue(viewModel.uiState.value.content is RequestsContent.Shown)

        harness.answers("my-processed.json")
        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.stale)
        assertEquals(1, (viewModel.uiState.value.content as RequestsContent.Shown).rows.size)
    }

    @Test
    fun anAnswerMyItmoApiCannotReadFailsWithoutItsText() = runTest(main.dispatcher) {
        harness.answers("my-garbled.json")

        val failure = harness.repository().refresh() as AppResult.Failure
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertTrue(failure.error is AppError.Unknown)
        assertFalse("военкомата" in failure.error.toString())
        assertEquals(RequestsContent.Failed(failure.error.toUiText()), state.content)
    }

    @Test
    fun anAnswerThatCannotBeStoredIsAFailure() = runTest(main.dispatcher) {
        harness.answers("my.json")
        // A directory where the new file goes: the write fails as a full or broken disk would.
        harness.files.createDirectories("/no-backup/requests/requests.json.new".toPath())

        val failure = harness.repository().refresh() as AppResult.Failure

        assertTrue(failure.error is AppError.Unknown)
    }

    @Test
    fun withNothingStoredAFailureIsTheScreenAndARetryLoads() = runTest(main.dispatcher) {
        harness.offline = true
        val viewModel = viewModel().also { advanceUntilIdle() }
        assertEquals(RequestsContent.Failed(AppError.Network.toUiText()), viewModel.uiState.value.content)

        harness.offline = false
        harness.answers("my.json")
        viewModel.refresh(RefreshMode.Force)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.content is RequestsContent.Shown)
    }

    @Test
    fun signOutLeavesNothingOnTheDevice() = runTest(main.dispatcher) {
        harness.answers("my.json")
        val repository = harness.repository()
        repository.refresh()

        repository.clearSessionData()
        harness.offline = true
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(RequestsContent.Failed(AppError.Network.toUiText()), state.content)
    }

    @Test
    fun anAnswerThatLandsAfterSignOutIsDropped() = runTest(main.dispatcher) {
        harness.answers("my.json")
        val repository = harness.repository()
        harness.beforeAnswer = { repository.clearSessionData() }

        repository.refresh()
        harness.offline = true
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(RequestsContent.Failed(AppError.Network.toUiText()), state.content)
    }

    @Test
    fun anotherAccountsAnswerIsNotShown() = runTest(main.dispatcher) {
        harness.answers("my.json")
        viewModel().also { advanceUntilIdle() }

        harness.isu = 100002
        harness.offline = true
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(RequestsContent.Failed(AppError.Network.toUiText()), state.content)
    }

    private fun viewModel() = RequestsViewModel(harness.repository(), harness.time)

    private fun filed(day: String) = UiText.Res(RequestsStrings.requests_filed, listOf(day))
}
