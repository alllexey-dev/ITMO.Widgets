package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.feature.requests.data.RequestsRepositoryImpl
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

/**
 * Cancelling a request from its sheet over the real MyItmoApi client: 5004 is in work (`in_work`), 5003 processed.
 * Every test sends at most the one `DELETE` it means to; a lost answer is told from the list read after it.
 */
class RequestCancelTest {

    private val main = TestMainDispatcher()
    private lateinit var harness: RequestsHarness
    private lateinit var repository: RequestsRepositoryImpl

    @BeforeTest
    fun setUp() {
        main.install()
        harness = RequestsHarness(main.dispatcher)
        repository = harness.repository()
        harness.answers("my.json")
        harness.details(5003, "details.json")
        harness.details(5004, "details-in-work.json")
    }

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun theCancelIsOfferedOnlyWhileMyItmosAnswerSaysTheRequestIsOpen() = runTest(main.dispatcher) {
        repository.refresh()
        harness.offline = true
        // Before my.itmo's answer the list alone does not offer it.
        assertNull(sheet(5004).uiState.value.cancel)
        harness.offline = false

        assertEquals(RequestCancelUi.Offered(), sheet(5004).uiState.value.cancel)
        assertNull(sheet(5003).uiState.value.cancel)
    }

    @Test
    fun theQuestionNamesTheRequestAndBackSendsNothing() = runTest(main.dispatcher) {
        repository.refresh()
        val sheet = sheet(5004)

        sheet.askCancel()
        advanceUntilIdle()
        assertEquals(
            RequestCancelQuestion(UiText.Res(RequestsStrings.requests_cancel_question_text, listOf("Справка для военкомата"))),
            sheet.uiState.value.cancelQuestion,
        )
        sheet.dismissCancel()
        sheet.confirmCancel()
        advanceUntilIdle()


        assertNull(sheet.uiState.value.cancelQuestion)
        assertEquals(RequestCancelUi.Offered(), sheet.uiState.value.cancel)
        assertEquals(0, harness.cancels())
    }

    @Test
    fun aCancelSendsOnceRereadsTheListAndIsNoBellNews() = runTest(main.dispatcher) {
        repository.refresh()
        val sheet = sheet(5004)
        harness.requests.clear()
        harness.cancel = {
            // my.itmo keeps the request under a new label.
            harness.answers("cancel/my-withdrawn.json")
            respondJson(harness.fixture("cancel/cancel.json"))
        }

        sheet.askCancel()
        sheet.confirmCancel()
        sheet.confirmCancel()
        advanceUntilIdle()

        assertEquals(RequestCancelUi.Cancelled(), sheet.uiState.value.cancel)
        assertEquals(listOf(RequestsHarness.MY, "/api/requests/my/5004", RequestsHarness.MY), harness.paths())
        assertEquals(1, harness.cancels())
        assertEquals("Отозвана", repository.observe().first()!!.requests.single { it.id == 5004L }.statusName)
        // The student's own cancellation is no status change for the bell or a notification.
        assertEquals(emptyList(), harness.bell.observe().first())
        // Its stale answer is not shown at the next opening.
        assertNull(repository.storedDetails(5004))
        // Nothing more to cancel: the question does not come back.
        sheet.askCancel()
        advanceUntilIdle()
        assertNull(sheet.uiState.value.cancelQuestion)
    }

    @Test
    fun aRefusalShowsAsMyItmoWroteItAndTheCancelStaysOffered() = runTest(main.dispatcher) {
        repository.refresh()
        val sheet = sheet(5004)
        harness.cancel = { respondJson(harness.fixture("cancel/cancel-refused.json"), HttpStatusCode.BadRequest) }

        sheet.askCancel()
        sheet.confirmCancel()
        advanceUntilIdle()

        assertEquals(
            RequestCancelUi.Offered(problem = UiText.Dynamic("Синтетический отказ: заявка уже передана в работу")),
            sheet.uiState.value.cancel,
        )
        assertEquals(1, harness.cancels())
    }

    @Test
    fun aListThatFailsBeforeTheCancelSendsNothing() = runTest(main.dispatcher) {
        repository.refresh()
        val sheet = sheet(5004)
        harness.offline = true

        sheet.askCancel()
        sheet.confirmCancel()
        advanceUntilIdle()

        assertEquals(RequestCancelUi.Offered(problem = AppError.Network.toUiText()), sheet.uiState.value.cancel)
        assertEquals(0, harness.cancels())
    }

    @Test
    fun aLostAnswerWithTheRequestGoneFromTheListIsCancelled() = runTest(main.dispatcher) {
        repository.refresh()
        val sheet = sheet(5004)
        harness.cancel = {
            harness.answers("cancel/my-gone.json")
            throw IOException("connection reset")
        }

        sheet.askCancel()
        sheet.confirmCancel()
        advanceUntilIdle()

        assertEquals(
            RequestCancelUi.Cancelled(UiText.Res(RequestsStrings.requests_cancel_lost_gone), pill = false),
            sheet.uiState.value.cancel,
        )
        // Gone from the list, the header says it is cancelled instead of the status from before.
        assertEquals(UiText.Res(RequestsStrings.requests_cancelled), sheet.uiState.value.header?.status)
        assertEquals(1, harness.cancels())
    }

    @Test
    fun aLostAnswerWithTheRequestUnchangedIsNotCancelledAndOffersItAgain() = runTest(main.dispatcher) {
        repository.refresh()
        val sheet = sheet(5004)
        harness.cancel = { respond("", HttpStatusCode.BadGateway) }

        sheet.askCancel()
        sheet.confirmCancel()
        advanceUntilIdle()

        assertEquals(
            RequestCancelUi.Offered(problem = UiText.Res(RequestsStrings.requests_cancel_not_done)),
            sheet.uiState.value.cancel,
        )
        assertEquals(1, harness.cancels())
    }

    @Test
    fun aLostAnswerWithAnotherLabelCannotTellAndRecordsNoBellEvent() = runTest(main.dispatcher) {
        repository.refresh()
        val sheet = sheet(5004)
        harness.cancel = {
            harness.answers("cancel/my-withdrawn.json")
            respond("", HttpStatusCode.ServiceUnavailable)
        }

        sheet.askCancel()
        sheet.confirmCancel()
        advanceUntilIdle()

        assertEquals(
            RequestCancelUi.Unknown(UiText.Res(RequestsStrings.requests_cancel_changed, listOf("Отозвана"))),
            sheet.uiState.value.cancel,
        )
        assertEquals(emptyList(), harness.bell.observe().first())
    }

    @Test
    fun aLostAnswerAndAListThatFailsCanBeCheckedAgainWithoutASecondCancel() = runTest(main.dispatcher) {
        repository.refresh()
        val sheet = sheet(5004)
        harness.cancel = {
            harness.offline = true
            throw IOException("timeout")
        }

        sheet.askCancel()
        sheet.confirmCancel()
        advanceUntilIdle()
        assertEquals(RequestCancelUi.Unknown(UiText.Res(RequestsStrings.requests_cancel_unknown)), sheet.uiState.value.cancel)

        harness.offline = false
        harness.answers("cancel/my-gone.json")
        sheet.checkCancelAgain()
        advanceUntilIdle()

        assertEquals(
            RequestCancelUi.Cancelled(UiText.Res(RequestsStrings.requests_cancel_lost_gone), pill = false),
            sheet.uiState.value.cancel,
        )
        assertEquals(1, harness.cancels())
    }

    @Test
    fun aStatusChangeAfterARefusedCancelIsStillNews() = runTest(main.dispatcher) {
        repository.refresh()
        harness.cancel = { respondJson(harness.fixture("cancel/cancel-refused.json"), HttpStatusCode.BadRequest) }
        repository.cancel(5004)
        harness.answers("my-status-changed.json")

        repository.refresh()

        assertEquals(1, harness.bell.observe().first().size)
    }

    private fun TestScope.sheet(id: Long) = RequestSheetViewModel(repository, harness.time).also {
        it.start(id)
        advanceUntilIdle()
    }
}
