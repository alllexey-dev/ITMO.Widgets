package dev.alllexey.itmowidgets.feature.seaccount.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.host.copyToClipboard
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountViewModel
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/**
 * The sheet `Учётная запись ВТ` with its Koin ViewModel, which reads se.ifmo.ru afresh each time the sheet starts.
 * The copy buttons put the login, the password (marked sensitive) or the ssh command of helios on the clipboard.
 * [onSignIn] is `Войти через ITMO.ID` without an ITMO.ID session on the phone; the shell reads the page again after
 * it. Android hosts it in the shell's `SeAccount` sheet; iOS draws the same view model in SwiftUI (`SeAccountSheet`).
 */
@Composable
fun SeAccountRoute(
    onClose: () -> Unit,
    onSignIn: () -> Unit,
    viewModel: SeAccountViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copied = text(AccountStrings.se_account_copied)
    val login = text(AccountStrings.se_account_login)
    val password = text(AccountStrings.se_account_password)
    val copy: (String, String, Boolean) -> Unit = { label, value, secret ->
        if (context.copyToClipboard(label, value, secret)) {
            scope.launch { snackbars.showSnackbar(copied, duration = SnackbarDuration.Short) }
        }
    }

    LifecycleStartEffect(viewModel) {
        viewModel.start()
        onStopOrDispose { }
    }

    val actions = SeAccountActions(
        onClose = onClose,
        onCopyLogin = { copy(login, it, false) },
        onCopyPassword = { copy(password, it, true) },
        onCopySsh = { copy(SSH_LABEL, it, false) },
        onTogglePassword = viewModel::togglePassword,
        onSignIn = onSignIn,
        onRetry = viewModel::start,
    )
    SeAccountSheetContent(state, actions, snackbarHostState = snackbars)
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()

/** The clip's label of the ssh command. */
private const val SSH_LABEL = "ssh"
