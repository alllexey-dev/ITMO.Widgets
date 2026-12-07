package dev.alllexey.itmowidgets.feature.connections.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ConfirmDialog
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateActionStyle
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupNote
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.LockNote
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.connections.presentation.AccountDeletionStep
import dev.alllexey.itmowidgets.feature.connections.presentation.AccountDeletionUiState
import dev.alllexey.itmowidgets.feature.connections.presentation.AccountDeletionViewModel
import dev.alllexey.itmowidgets.feature.connections.presentation.DeletionNotice
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_calendar_month
import dev.alllexey.itmowidgets.shared.designsystem.ic_check_circle
import dev.alllexey.itmowidgets.shared.designsystem.ic_devices
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_flag
import dev.alllexey.itmowidgets.shared.designsystem.ic_group
import dev.alllexey.itmowidgets.shared.designsystem.ic_info
import dev.alllexey.itmowidgets.shared.designsystem.ic_link
import dev.alllexey.itmowidgets.shared.designsystem.ic_person
import dev.alllexey.itmowidgets.shared.designsystem.ic_school
import dev.alllexey.itmowidgets.shared.designsystem.ic_smartphone
import dev.alllexey.itmowidgets.shared.designsystem.ic_star
import dev.alllexey.itmowidgets.shared.designsystem.ic_thumb_up
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import org.jetbrains.compose.resources.painterResource

/** What the deletion screen asks of its host; the previews pass no-ops. */
@Immutable
class AccountDeletionActions(
    val onBack: () -> Unit = {},
    val onContinue: () -> Unit = {},
    val isCallback: (String) -> Boolean = { false },
    val onCallback: (String) -> Unit = {},
    val onCloseSignIn: () -> Unit = {},
    val onUnsupported: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onDismissConfirm: () -> Unit = {},
    val onSignOut: () -> Unit = {},
)

/** Test tags of the deletion screen. */
object AccountDeletionTags {
    const val SCREEN = "account_deletion"
    const val CONTINUE = "account_deletion_continue"
    const val NOTICE = "account_deletion_notice"
    const val DONE = "account_deletion_done"
}

@Composable
fun AccountDeletionRoute(viewModel: AccountDeletionViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onBack) {
        AccountDeletionActions(
            onBack = onBack,
            onContinue = viewModel::start,
            isCallback = viewModel::isSignInCallback,
            onCallback = viewModel::onSignInCallback,
            onCloseSignIn = viewModel::onSignInCancelled,
            onUnsupported = viewModel::onSignInUnsupported,
            onConfirm = viewModel::confirm,
            onDismissConfirm = viewModel::dismissConfirm,
            onSignOut = viewModel::signOut,
        )
    }
    AccountDeletionScreen(state, actions, modifier)
}

/**
 * The account deletion (docs/settings.md, Account and services): what is deleted, what stays without the name and
 * what is not touched, from Backend's account-deletion runbook; then `delete_continue` opens the official ITMO.ID page
 * in an isolated store ([ClientSignInPage]), a sign-in of the same account asks the last question, and the answer
 * replaces the screen. Back waits while a request runs; once deleted, back signs the phone out as `delete_done_action`
 * does.
 */
@Composable
fun AccountDeletionScreen(state: AccountDeletionUiState, actions: AccountDeletionActions, modifier: Modifier = Modifier) {
    val deleted = state.step == AccountDeletionStep.Deleted
    // A deletion in flight keeps the screen; once deleted, every way out is the sign-out.
    val back = {
        when {
            state.busy -> Unit
            deleted -> actions.onSignOut()
            else -> actions.onBack()
        }
    }
    BackHandler(enabled = deleted || state.busy, onBack = back)
    ItmoDetailScreen(
        title = text(AccountStrings.delete_title),
        onBack = back,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier.testTag(AccountDeletionTags.SCREEN),
    ) { padding ->
        if (deleted) {
            ContentState(
                title = text(AccountStrings.delete_done_title),
                modifier = Modifier.fillMaxSize().padding(padding).testTag(AccountDeletionTags.DONE),
                icon = painterResource(Res.drawable.ic_check_circle),
                description = text(AccountStrings.delete_done_text),
                action = ContentStateAction(
                    text(AccountStrings.delete_done_action),
                    actions.onSignOut,
                    ContentStateActionStyle.Filled,
                ),
            )
        } else {
            ScreenColumn(padding) { About(state, actions) }
        }
    }
    when (val step = state.step) {
        is AccountDeletionStep.SigningIn -> ClientSignInPage(
            url = step.url,
            userAgent = null,
            title = text(AccountStrings.delete_sign_in_title),
            readIdentity = false,
            busy = step.busy,
            isCallback = actions.isCallback,
            onCallback = { url, _ -> actions.onCallback(url) },
            onClose = actions.onCloseSignIn,
            onUnsupported = actions.onUnsupported,
        )
        AccountDeletionStep.Confirm -> ConfirmDialog(
            title = text(AccountStrings.delete_confirm_title),
            confirmLabel = text(AccountStrings.delete_confirm_action),
            dismissLabel = text(CoreStrings.common_cancel),
            onConfirm = actions.onConfirm,
            onDismiss = actions.onDismissConfirm,
            text = text(AccountStrings.delete_confirm_text),
        )
        AccountDeletionStep.About, AccountDeletionStep.Deleted -> Unit
    }
}

@Composable
private fun About(state: AccountDeletionUiState, actions: AccountDeletionActions) {
    Text(
        text(AccountStrings.delete_lead),
        Modifier.padding(horizontal = ItmoTheme.spacing.related),
        style = ItmoTheme.typography.bodyLarge,
    )
    SectionHeader(text(AccountStrings.delete_section_deleted))
    Facts(
        Fact(AccountStrings.delete_profile, AccountStrings.delete_profile_text, painterResource(Res.drawable.ic_person)),
        Fact(AccountStrings.delete_friends, AccountStrings.delete_friends_text, painterResource(Res.drawable.ic_group)),
        Fact(AccountStrings.delete_devices, AccountStrings.delete_devices_text, painterResource(Res.drawable.ic_devices)),
        Fact(AccountStrings.delete_schedule, AccountStrings.delete_schedule_text, painterResource(Res.drawable.ic_calendar_month)),
        Fact(AccountStrings.delete_content, AccountStrings.delete_content_text, painterResource(Res.drawable.ic_link)),
    )
    SectionHeader(text(AccountStrings.delete_section_kept))
    Facts(
        Fact(AccountStrings.delete_reviews, AccountStrings.delete_reviews_text, painterResource(Res.drawable.ic_star)),
        Fact(AccountStrings.delete_links, AccountStrings.delete_links_text, painterResource(Res.drawable.ic_thumb_up)),
        Fact(AccountStrings.delete_moderation, AccountStrings.delete_moderation_text, painterResource(Res.drawable.ic_flag)),
    )
    ListGroupNote(text(AccountStrings.delete_kept_note))
    SectionHeader(text(AccountStrings.delete_section_untouched))
    Facts(
        Fact(AccountStrings.delete_itmo, AccountStrings.delete_itmo_text, painterResource(Res.drawable.ic_school)),
        Fact(AccountStrings.delete_phone, AccountStrings.delete_phone_text, painterResource(Res.drawable.ic_smartphone)),
    )
    state.notice?.let { Notice(it) }
    ProgressButton(
        text(AccountStrings.delete_continue),
        actions.onContinue,
        Modifier.fillMaxWidth().padding(top = ItmoTheme.spacing.group).testTag(AccountDeletionTags.CONTINUE),
        inProgress = state.busy,
    )
    ListGroupNote(text(AccountStrings.delete_continue_note))
}

private class Fact(val title: String, val text: String, val icon: Painter)

@Composable
private fun Facts(vararg facts: Fact) = ListGroup {
    facts.forEach { fact ->
        item { ListRow(text(fact.title), subtitle = text(fact.text), icon = fact.icon, iconTone = Tone.Neutral) }
    }
}

@Composable
private fun Notice(notice: DeletionNotice) = LockNote(
    notice.title.asString(),
    notice.text.asString(),
    Modifier.padding(top = ItmoTheme.spacing.group).testTag(AccountDeletionTags.NOTICE),
    icon = painterResource(if (notice.error) Res.drawable.ic_error else Res.drawable.ic_info),
)
