package dev.alllexey.itmowidgets.feature.seaccount.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetClose
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetScaffold
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateActionStyle
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateSize
import dev.alllexey.itmowidgets.designsystem.kit.HiddenValue
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ValueRow
import dev.alllexey.itmowidgets.designsystem.kit.ValueRowButton
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeCredentials
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountStatus
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountUiState
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_content_copy
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_key
import dev.alllexey.itmowidgets.shared.designsystem.ic_visibility
import dev.alllexey.itmowidgets.shared.designsystem.ic_visibility_off
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import org.jetbrains.compose.resources.painterResource

/** What the sheet `Учётная запись ВТ` asks its route to do; copying is platform work. */
data class SeAccountActions(
    val onClose: () -> Unit = {},
    val onCopyLogin: (String) -> Unit = {},
    val onCopyPassword: (String) -> Unit = {},
    /** The command that opens a shell on helios. */
    val onCopySsh: (String) -> Unit = {},
    val onTogglePassword: () -> Unit = {},
    /** The ITMO.ID sign-in that leaves the phone the session se.ifmo.ru needs. */
    val onSignIn: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** Test tags of [SeAccountSheetContent]. */
object SeAccountTestTags {
    const val LOGIN = "se_account_login"
    const val PASSWORD = "se_account_password"
    const val TOGGLE = "se_account_password_toggle"
    const val COPY_SSH = "se_account_copy_ssh"
    const val STATE = "se_account_state"
    const val SIGN_IN = "se_account_sign_in"
}

/**
 * The sheet `Учётная запись ВТ`: the login and the password (dots until shown) with copy buttons and one line on where
 * the account works, with a button that copies the ssh command of helios; without credentials the state of reading
 * se.ifmo.ru instead: no account, no ITMO.ID session (`Войти через ITMO.ID`), an error with a retry, or loading.
 * Stateless; [SeAccountRoute] feeds it.
 */
@Composable
fun SeAccountSheetContent(
    state: SeAccountUiState,
    actions: SeAccountActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val credentials = state.credentials
    Box(modifier) {
        SheetScaffold(
            title = text(AccountStrings.se_account_title),
            close = SheetClose(text(CoreStrings.common_close), actions.onClose),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = ItmoTheme.spacing.screenMargin)
                    .padding(bottom = ItmoTheme.spacing.compact),
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
            ) {
                if (credentials != null) Credentials(state, credentials, actions) else Status(state.status, actions)
            }
        }
        ItmoSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Credentials(state: SeAccountUiState, credentials: SeCredentials, actions: SeAccountActions) {
    val copy = painterResource(Res.drawable.ic_content_copy)
    ListGroup {
        item {
            ValueRow(text(AccountStrings.se_account_login), credentials.login, Modifier.testTag(SeAccountTestTags.LOGIN)) {
                ValueRowButton(copy, text(AccountStrings.se_account_copy_login)) { actions.onCopyLogin(credentials.login) }
            }
        }
        item {
            val shown = state.passwordShown
            ValueRow(
                text(AccountStrings.se_account_password),
                if (shown) credentials.password else HiddenValue,
                Modifier.testTag(SeAccountTestTags.PASSWORD),
                monospace = shown,
                hidden = !shown,
            ) {
                ValueRowButton(
                    painterResource(if (shown) Res.drawable.ic_visibility_off else Res.drawable.ic_visibility),
                    text(if (shown) AccountStrings.se_account_password_hide else AccountStrings.se_account_password_show),
                    Modifier.testTag(SeAccountTestTags.TOGGLE),
                    actions.onTogglePassword,
                )
                ValueRowButton(copy, text(AccountStrings.se_account_copy_password)) {
                    actions.onCopyPassword(credentials.password)
                }
            }
        }
    }
    // The line's button sits under the rows' buttons.
    Row(
        Modifier.fillMaxWidth().padding(start = ItmoTheme.spacing.cardPadding, end = ItmoTheme.spacing.compact),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text(AccountStrings.se_account_services, state.site, state.sshPort.toString()),
            Modifier.weight(1f),
            color = ItmoTheme.colorScheme.onSurfaceVariant,
            style = ItmoTheme.typography.bodySmall,
        )
        ValueRowButton(copy, text(AccountStrings.se_account_copy_ssh), Modifier.testTag(SeAccountTestTags.COPY_SSH)) {
            actions.onCopySsh(credentials.sshCommand)
        }
    }
}

@Composable
private fun Status(status: SeAccountStatus, actions: SeAccountActions) {
    val modifier = Modifier.testTag(SeAccountTestTags.STATE)
    when (status) {
        SeAccountStatus.NoAccount -> ContentState(
            text(AccountStrings.se_account_none_title),
            modifier,
            ContentStateSize.Compact,
            painterResource(Res.drawable.ic_key),
            text(AccountStrings.se_account_none_description),
        )
        SeAccountStatus.SignInRequired -> ContentState(
            text(AccountStrings.se_account_sign_in_title),
            modifier,
            ContentStateSize.Compact,
            painterResource(Res.drawable.ic_key),
            text(AccountStrings.se_account_sign_in_description),
            ContentStateAction(
                text(CoreStrings.auth_login_itmo_id),
                actions.onSignIn,
                ContentStateActionStyle.Filled,
                Modifier.testTag(SeAccountTestTags.SIGN_IN),
            ),
        )
        is SeAccountStatus.Failed -> ContentState(
            text(CoreStrings.common_load_error_title),
            modifier,
            ContentStateSize.Compact,
            icon = painterResource(Res.drawable.ic_error),
            description = status.error.toUiText().asString(),
            action = ContentStateAction(text(CoreStrings.common_retry), actions.onRetry),
        )
        SeAccountStatus.Loading, is SeAccountStatus.Ready -> ContentStateLoading(modifier, ContentStateSize.Compact)
    }
}

@Composable
private fun text(key: String, vararg arguments: Any): String = UiText.Res(key, arguments.toList()).asString()
