package dev.alllexey.itmowidgets.feature.connections.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.connections.domain.AccountDeletion
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionResult
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionSignIn
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionSignInResult
import dev.alllexey.itmowidgets.feature.connections.domain.FreshSignIn
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The account deletion (docs/settings.md, Account and services): the facts, then `delete_continue` opens the official
 * ITMO.ID page ([AccountDeletion.begin]), whose callback the host hands to [onSignInCallback]. A sign-in of the phone's
 * own ISU asks the last question; `delete_confirm_action` deletes with that sign-in's token, closing it asks nothing
 * and ends that sign-in. After Backend's yes the screen says so and [signOut] runs the ordinary sign-out.
 *
 * Every other outcome leaves the account as Backend has it and says why. An answer that never came (no connection,
 * a server error) is uncertain: the account may be gone. The next attempt tells: Backend's «no such account» after it
 * counts as the deletion, so the phone is signed out, never told the account still exists.
 */
class AccountDeletionViewModel(
    private val deletion: AccountDeletion,
    private val session: SessionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountDeletionUiState())
    val uiState: StateFlow<AccountDeletionUiState> = _uiState.asStateFlow()

    private var page: DeletionSignIn? = null
    private var signedIn: FreshSignIn? = null

    /** A deletion was sent without a clear answer; a later «no such account» means it went through. */
    private var uncertain = false

    /** `delete_continue`: a new confirming sign-in. */
    fun start() {
        val state = _uiState.value
        if (state.busy || state.step != AccountDeletionStep.About) return
        _uiState.value = state.copy(busy = true, notice = null)
        viewModelScope.launch {
            when (val begun = deletion.begin()) {
                is AppResult.Success -> {
                    page = begun.value
                    _uiState.value = AccountDeletionUiState(step = AccountDeletionStep.SigningIn(begun.value.url))
                }
                is AppResult.Failure -> _uiState.value = AccountDeletionUiState(notice = beginNotice(begun.error))
            }
        }
    }

    /** Whether the page's main-frame navigation to [url] is this sign-in's callback, which the host never loads. */
    fun isSignInCallback(url: String): Boolean {
        val signing = page ?: return false
        return _uiState.value.step is AccountDeletionStep.SigningIn && signing.isCallback(url)
    }

    /** The callback the host caught: the code is exchanged and the account checked; the page stays busy meanwhile. */
    fun onSignInCallback(url: String) {
        val signing = page ?: return
        val step = _uiState.value.step as? AccountDeletionStep.SigningIn ?: return
        if (step.busy || !signing.isCallback(url)) return
        _uiState.value = _uiState.value.copy(step = step.copy(busy = true))
        viewModelScope.launch {
            val result = deletion.finish(signing, url)
            page = null
            _uiState.value = when (result) {
                is DeletionSignInResult.Confirmed -> {
                    signedIn = result.signIn
                    AccountDeletionUiState(step = AccountDeletionStep.Confirm)
                }
                DeletionSignInResult.OtherAccount -> AccountDeletionUiState(
                    notice = DeletionNotice(
                        UiText.Res(AccountStrings.pair_other_account_title),
                        UiText.Res(AccountStrings.delete_other_account_text),
                    ),
                )
                is DeletionSignInResult.Failed -> AccountDeletionUiState(
                    notice = DeletionNotice(UiText.Res(AccountStrings.delete_sign_in_failed), signInErrorText(result.error)),
                )
            }
        }
    }

    /** The page was closed before its callback: back to the facts, nothing to say. */
    fun onSignInCancelled() {
        if (_uiState.value.step !is AccountDeletionStep.SigningIn) return
        page = null
        _uiState.value = AccountDeletionUiState()
    }

    /** Android without a WebView that can isolate the page. */
    fun onSignInUnsupported() {
        page = null
        _uiState.value = AccountDeletionUiState(
            notice = DeletionNotice(
                UiText.Res(AccountStrings.delete_sign_in_failed),
                UiText.Res(AccountStrings.delete_webview_outdated),
            ),
        )
    }

    /** `delete_confirm_action`: the deletion itself. */
    fun confirm() {
        val fresh = signedIn ?: return
        if (_uiState.value.step != AccountDeletionStep.Confirm) return
        signedIn = null
        _uiState.value = AccountDeletionUiState(busy = true)
        viewModelScope.launch {
            val result = deletion.delete(fresh)
            _uiState.value = when (result) {
                DeletionResult.Deleted -> AccountDeletionUiState(step = AccountDeletionStep.Deleted)
                DeletionResult.NoAccount -> if (uncertain) {
                    AccountDeletionUiState(step = AccountDeletionStep.Deleted)
                } else {
                    AccountDeletionUiState(
                        notice = DeletionNotice(
                            UiText.Res(AccountStrings.delete_no_account_title),
                            UiText.Res(AccountStrings.delete_no_account_text),
                            error = false,
                        ),
                    )
                }
                DeletionResult.SignInExpired -> AccountDeletionUiState(
                    notice = DeletionNotice(
                        UiText.Res(AccountStrings.delete_expired_title),
                        UiText.Res(AccountStrings.delete_expired_text),
                    ),
                )
                is DeletionResult.Failed -> {
                    if (result.uncertain) uncertain = true
                    AccountDeletionUiState(notice = failedNotice(result))
                }
            }
        }
    }

    /** The last question closed without deleting: that sign-in ends, the facts stay. */
    fun dismissConfirm() {
        if (_uiState.value.step != AccountDeletionStep.Confirm) return
        val fresh = signedIn
        signedIn = null
        _uiState.value = AccountDeletionUiState()
        if (fresh != null) viewModelScope.launch { deletion.discard(fresh) }
    }

    /** `delete_done_action`: the ordinary sign-out, which replaces every screen. */
    fun signOut() {
        val state = _uiState.value
        if (state.step != AccountDeletionStep.Deleted || state.busy) return
        _uiState.value = state.copy(busy = true)
        viewModelScope.launch { session.signOut() }
    }

    private fun beginNotice(error: AppError): DeletionNotice = if (error == AppError.DemoUnavailable) {
        DeletionNotice(UiText.Res(CoreStrings.error_demo_unavailable), UiText.Res(AccountStrings.delete_demo_text), error = false)
    } else {
        DeletionNotice(UiText.Res(AccountStrings.delete_sign_in_failed), signInErrorText(error))
    }

    /** A sign-in failure is the connection's or unknown; ITMO.ID's refusal is not «the session expired». */
    private fun signInErrorText(error: AppError): UiText =
        if (error == AppError.Network) AppError.Network.toUiText() else UiText.Res(CoreStrings.common_error_unknown)

    private fun failedNotice(result: DeletionResult.Failed): DeletionNotice = if (result.uncertain) {
        DeletionNotice(UiText.Res(AccountStrings.delete_uncertain_title), UiText.Res(AccountStrings.delete_uncertain_text))
    } else {
        DeletionNotice(UiText.Res(AccountStrings.delete_failed_title), result.error.toUiText())
    }
}
