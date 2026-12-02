package dev.alllexey.itmowidgets.feature.connections.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.testing.FakeSessionRepository
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.connections.domain.AccountDeletion
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionResult
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionSignIn
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionSignInResult
import dev.alllexey.itmowidgets.feature.connections.domain.FreshSignIn
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/**
 * Every branch of the deletion flow (docs/settings.md, Account and services): the user is never told the account is
 * gone while Backend keeps it, nor the reverse, and the phone signs out only after Backend deleted it.
 */
class AccountDeletionViewModelTest {

    private val main = TestMainDispatcher()
    private val deletion = FakeAccountDeletion()
    private val session = FakeSessionRepository(SessionState.SignedIn(CurrentUser(isu = 100001, name = null, pictureUrl = null)))

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    private fun viewModel() = AccountDeletionViewModel(deletion, session)

    /** Through `delete_continue` and the page's callback to the last question. */
    private fun TestScope.confirming(model: AccountDeletionViewModel) {
        model.start()
        advanceUntilIdle()
        model.onSignInCallback(CALLBACK)
        advanceUntilIdle()
        assertEquals(AccountDeletionStep.Confirm, model.uiState.value.step)
    }

    @Test
    fun theFullFlowDeletesAndThenSignsOut() = runTest(main.dispatcher) {
        val model = viewModel()

        model.start()
        advanceUntilIdle()
        val page = assertIs<AccountDeletionStep.SigningIn>(model.uiState.value.step)
        assertEquals(PAGE_URL, page.url)
        assertTrue(model.isSignInCallback(CALLBACK))
        assertFalse(model.isSignInCallback("https://id.itmo.ru/other"))

        model.onSignInCallback(CALLBACK)
        advanceUntilIdle()
        assertEquals(AccountDeletionStep.Confirm, model.uiState.value.step)
        assertEquals(0, deletion.deletes)

        model.confirm()
        advanceUntilIdle()
        assertEquals(AccountDeletionStep.Deleted, model.uiState.value.step)
        assertEquals(1, deletion.deletes)
        assertEquals(0, session.signOutRequests)

        model.signOut()
        advanceUntilIdle()
        assertEquals(1, session.signOutRequests)
    }

    @Test
    fun theDemoSaysUnavailableAndOpensNoPage() = runTest(main.dispatcher) {
        deletion.begin = AppResult.Failure(AppError.DemoUnavailable)
        val model = viewModel()

        model.start()
        advanceUntilIdle()

        val state = model.uiState.value
        assertEquals(AccountDeletionStep.About, state.step)
        assertEquals(UiText.Res(CoreStrings.error_demo_unavailable), state.notice?.title)
        assertFalse(state.notice?.error ?: true)
        assertFalse(model.isSignInCallback(CALLBACK))
    }

    @Test
    fun closingThePageReturnsWithoutANotice() = runTest(main.dispatcher) {
        val model = viewModel()
        model.start()
        advanceUntilIdle()

        model.onSignInCancelled()

        assertEquals(AccountDeletionUiState(), model.uiState.value)
        assertFalse(model.isSignInCallback(CALLBACK))
        model.onSignInCallback(CALLBACK)
        advanceUntilIdle()
        assertEquals(0, deletion.finishes)
    }

    @Test
    fun anotherAccountIsRefusedAndNothingIsDeleted() = runTest(main.dispatcher) {
        deletion.finish = DeletionSignInResult.OtherAccount
        val model = viewModel()
        model.start()
        advanceUntilIdle()

        model.onSignInCallback(CALLBACK)
        advanceUntilIdle()

        val state = model.uiState.value
        assertEquals(AccountDeletionStep.About, state.step)
        assertEquals(UiText.Res(AccountStrings.pair_other_account_title), state.notice?.title)
        assertEquals(0, deletion.deletes)
        model.confirm()
        advanceUntilIdle()
        assertEquals(0, deletion.deletes)
    }

    @Test
    fun aFailedSignInSaysSoWithTheNetworkReason() = runTest(main.dispatcher) {
        deletion.finish = DeletionSignInResult.Failed(AppError.Network)
        val model = viewModel()
        model.start()
        advanceUntilIdle()

        model.onSignInCallback(CALLBACK)
        advanceUntilIdle()

        val notice = model.uiState.value.notice
        assertEquals(UiText.Res(AccountStrings.delete_sign_in_failed), notice?.title)
        assertEquals(UiText.Res(CoreStrings.common_error_network), notice?.text)
    }

    @Test
    fun cancellingTheLastQuestionEndsTheSignInAndDeletesNothing() = runTest(main.dispatcher) {
        val model = viewModel()
        confirming(model)

        model.dismissConfirm()
        advanceUntilIdle()

        assertEquals(AccountDeletionUiState(), model.uiState.value)
        assertEquals(1, deletion.discards)
        model.confirm()
        advanceUntilIdle()
        assertEquals(0, deletion.deletes)
    }

    @Test
    fun aStaleSignInAsksToSignInAgainAndKeepsTheSession() = runTest(main.dispatcher) {
        deletion.results += DeletionResult.SignInExpired
        val model = viewModel()
        confirming(model)

        model.confirm()
        advanceUntilIdle()

        val state = model.uiState.value
        assertEquals(AccountDeletionStep.About, state.step)
        assertEquals(UiText.Res(AccountStrings.delete_expired_title), state.notice?.title)
        model.signOut()
        assertEquals(0, session.signOutRequests)
    }

    @Test
    fun noAccountAtBackendIsNothingToDeleteNotADeletion() = runTest(main.dispatcher) {
        deletion.results += DeletionResult.NoAccount
        val model = viewModel()
        confirming(model)

        model.confirm()
        advanceUntilIdle()

        val state = model.uiState.value
        assertEquals(AccountDeletionStep.About, state.step)
        assertEquals(UiText.Res(AccountStrings.delete_no_account_title), state.notice?.title)
        assertFalse(state.notice?.error ?: true)
    }

    @Test
    fun aCertainFailureSaysTheAccountWasNotDeleted() = runTest(main.dispatcher) {
        deletion.results += DeletionResult.Failed(AppError.Forbidden, uncertain = false)
        val model = viewModel()
        confirming(model)

        model.confirm()
        advanceUntilIdle()

        val notice = model.uiState.value.notice
        assertEquals(UiText.Res(AccountStrings.delete_failed_title), notice?.title)
        assertEquals(UiText.Res(CoreStrings.common_error_forbidden), notice?.text)
        assertEquals(AccountDeletionStep.About, model.uiState.value.step)
    }

    @Test
    fun noAnswerSaysItIsUnknownAndTheRetryTellsTheDeletionWentThrough() = runTest(main.dispatcher) {
        deletion.results += DeletionResult.Failed(AppError.Network, uncertain = true)
        deletion.results += DeletionResult.NoAccount
        val model = viewModel()
        confirming(model)

        model.confirm()
        advanceUntilIdle()
        assertEquals(UiText.Res(AccountStrings.delete_uncertain_title), model.uiState.value.notice?.title)
        assertEquals(AccountDeletionStep.About, model.uiState.value.step)

        confirming(model)
        model.confirm()
        advanceUntilIdle()

        assertEquals(AccountDeletionStep.Deleted, model.uiState.value.step)
        assertNull(model.uiState.value.notice)
    }

    @Test
    fun noAnswerThenADeletionIsADeletion() = runTest(main.dispatcher) {
        deletion.results += DeletionResult.Failed(AppError.Unknown(), uncertain = true)
        deletion.results += DeletionResult.Deleted
        val model = viewModel()
        confirming(model)
        model.confirm()
        advanceUntilIdle()

        confirming(model)
        model.confirm()
        advanceUntilIdle()

        assertEquals(AccountDeletionStep.Deleted, model.uiState.value.step)
    }

    @Test
    fun theDeletingStateIsBusyAndIgnoresAnotherStart() = runTest(main.dispatcher) {
        val model = viewModel()
        confirming(model)

        model.confirm()
        assertTrue(model.uiState.value.busy)
        model.start()
        model.confirm()
        advanceUntilIdle()

        assertEquals(1, deletion.deletes)
        assertEquals(1, deletion.begins)
    }

    @Test
    fun signOutRunsOnceAndOnlyAfterADeletion() = runTest(main.dispatcher) {
        val model = viewModel()
        model.signOut()
        advanceUntilIdle()
        assertEquals(0, session.signOutRequests)

        confirming(model)
        model.confirm()
        advanceUntilIdle()
        model.signOut()
        model.signOut()
        advanceUntilIdle()

        assertEquals(1, session.signOutRequests)
    }

    @Test
    fun anOutdatedWebViewSaysSo() = runTest(main.dispatcher) {
        val model = viewModel()
        model.start()
        advanceUntilIdle()

        model.onSignInUnsupported()

        assertEquals(AccountDeletionStep.About, model.uiState.value.step)
        assertEquals(UiText.Res(AccountStrings.delete_webview_outdated), model.uiState.value.notice?.text)
    }

    private class FakeAccountDeletion : AccountDeletion {
        var begin: AppResult<DeletionSignIn> = AppResult.Success(Page)
        var finish: DeletionSignInResult = DeletionSignInResult.Confirmed(Signed)

        /** Answers of [delete] in order; [DeletionResult.Deleted] once they run out. */
        val results = ArrayDeque<DeletionResult>()
        var begins = 0
        var finishes = 0
        var deletes = 0
        var discards = 0

        override suspend fun begin(): AppResult<DeletionSignIn> {
            begins++
            return begin
        }

        override suspend fun finish(page: DeletionSignIn, callbackUrl: String): DeletionSignInResult {
            finishes++
            return finish
        }

        override suspend fun delete(signIn: FreshSignIn): DeletionResult {
            deletes++
            return results.removeFirstOrNull() ?: DeletionResult.Deleted
        }

        override suspend fun discard(signIn: FreshSignIn) {
            discards++
        }
    }

    private object Page : DeletionSignIn {
        override val url = PAGE_URL

        override fun isCallback(url: String) = url == CALLBACK
    }

    private object Signed : FreshSignIn

    private companion object {
        const val PAGE_URL = "https://id.itmo.ru/auth/realms/itmo/protocol/openid-connect/auth?prompt=login"
        const val CALLBACK = "https://my.itmo.ru/login/callback?code=c&state=s"
    }
}
