package dev.alllexey.itmowidgets.feature.mycontacts.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateActionStyle
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateSize
import dev.alllexey.itmowidgets.designsystem.components.state.Skeleton
import dev.alllexey.itmowidgets.designsystem.components.state.SkeletonStyle
import dev.alllexey.itmowidgets.designsystem.icons.drawable
import dev.alllexey.itmowidgets.designsystem.kit.HeaderAction
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupNote
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactRow
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsStatus
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsUiState
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsViewModel
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_add
import dev.alllexey.itmowidgets.shared.designsystem.ic_badge
import dev.alllexey.itmowidgets.shared.designsystem.ic_chevron_right
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_lock
import dev.alllexey.itmowidgets.shared.designsystem.ic_visibility
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel

/** What `Мои контакты` asks its host: the routes come from the state, the host opens them. */
@Immutable
data class MyContactsActions(
    val onBack: () -> Unit = {},
    val onOpenRoute: (AppRoute) -> Unit = {},
    /** `Войти через ITMO.ID` without an ITMO.ID session on the phone; the screen reads ISU again after it. */
    val onSignIn: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** Tags for host tests. */
object MyContactsTestTags {
    const val ROOT = "my_contacts"
    const val LIST = "my_contacts_list"
    const val ADD = "my_contacts_add"
    const val OPEN_ISU = "my_contacts_open_isu"
    const val SOCIAL_NOTE = "my_contacts_social_note"
    const val STATE_ACTION = "my_contacts_state_action"

    fun row(id: String) = "my_contacts_row_$id"
}

/**
 * `Мои контакты` with its Koin ViewModel, which reads ISU each time the screen starts, so a return from ISU's own page
 * or from the sign-in shows ISU's state. Android hosts it in the shell's `MyContacts` entry; iOS draws the same view
 * model in SwiftUI (`MyContactsScreen`).
 */
@Composable
fun MyContactsRoute(
    onBack: () -> Unit,
    onOpenRoute: (AppRoute) -> Unit,
    onSignIn: () -> Unit,
    viewModel: MyContactsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.start()
        onStopOrDispose { }
    }
    MyContactsScreen(state, MyContactsActions(onBack, onOpenRoute, onSignIn, viewModel::start))
}

/**
 * The user's contacts as ISU holds them (docs/features/my-contacts.md), pushed from Профиль: a note above the list
 * says where they live and who sees them. The kind is above the value (e-mail, phone, site, social networks);
 * a tap opens the editor. `Добавить контакт` sits in the header. ISU's own page is the quiet way out under the
 * list, and the only one when ISU's page does not read.
 */
@Composable
fun MyContactsScreen(state: MyContactsUiState, actions: MyContactsActions, modifier: Modifier = Modifier) {
    val add = state.addRoute
    ItmoDetailScreen(
        title = text(AccountStrings.me_contacts),
        onBack = actions.onBack,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier.testTag(MyContactsTestTags.ROOT),
        actions = {
            if (add != null) {
                HeaderAction(
                    painterResource(Res.drawable.ic_add),
                    text(AccountStrings.my_contacts_add),
                    { actions.onOpenRoute(add) },
                    Modifier.testTag(MyContactsTestTags.ADD),
                )
            }
        },
    ) { padding ->
        val body = Modifier.fillMaxSize().padding(padding)
        when (val status = state.status) {
            MyContactsStatus.Loading -> Skeleton(SkeletonStyle.List, Modifier.padding(padding))
            is MyContactsStatus.Ready -> ContactList(status, state, actions, body)
            MyContactsStatus.SignInRequired -> ContentState(
                text(AccountStrings.my_contacts_sign_in_title),
                body,
                icon = painterResource(Res.drawable.ic_lock),
                description = text(AccountStrings.my_contacts_sign_in_description),
                action = stateAction(text(CoreStrings.auth_login_itmo_id), actions.onSignIn, ContentStateActionStyle.Filled),
            )
            MyContactsStatus.Unreadable -> ContentState(
                text(AccountStrings.my_contacts_unreadable_title),
                body,
                icon = painterResource(Res.drawable.ic_error),
                description = text(AccountStrings.my_contacts_unreadable_description),
                action = stateAction(text(AccountStrings.my_contacts_open_isu), { actions.onOpenRoute(state.isuRoute) }),
            )
            is MyContactsStatus.Failed -> ContentState(
                text(CoreStrings.common_load_error_title),
                body,
                icon = painterResource(Res.drawable.ic_error),
                description = status.error.toUiText().asString(),
                action = stateAction(text(CoreStrings.common_retry), actions.onRetry),
            )
        }
    }
}

@Composable
private fun ContactList(status: MyContactsStatus.Ready, state: MyContactsUiState, actions: MyContactsActions, modifier: Modifier) {
    if (status.rows.isEmpty() && status.socialEditable) {
        val add = state.addRoute
        Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            ContentState(
                text(AccountStrings.my_contacts_empty_title),
                size = ContentStateSize.Compact,
                icon = painterResource(Res.drawable.ic_badge),
                description = text(AccountStrings.my_contacts_subtitle),
                action = add?.let { stateAction(text(AccountStrings.my_contacts_add), { actions.onOpenRoute(it) }, ContentStateActionStyle.Filled) },
            )
            OpenIsu(state, actions, Modifier.align(Alignment.CenterHorizontally))
        }
        return
    }
    LazyColumn(
        modifier.testTag(MyContactsTestTags.LIST),
        contentPadding = PaddingValues(
            start = ItmoTheme.spacing.screenMargin,
            end = ItmoTheme.spacing.screenMargin,
            top = ItmoTheme.spacing.related,
            bottom = ItmoTheme.spacing.section,
        ),
    ) {
        item(key = "visibility") {
            val color = ItmoTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier.padding(horizontal = ItmoTheme.spacing.cardPadding).padding(bottom = ItmoTheme.spacing.content),
                horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(Res.drawable.ic_visibility), null, Modifier.size(GlyphSize), tint = color)
                Text(
                    text(AccountStrings.my_contacts_subtitle),
                    color = color,
                    style = ItmoTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
                )
            }
        }
        if (status.rows.isNotEmpty()) {
            item(key = "rows") {
                ListGroup { status.rows.forEach { row -> item { ContactLine(row) { actions.onOpenRoute(row.route) } } } }
            }
        }
        if (!status.socialEditable) {
            item(key = "social") {
                ListGroupNote(text(AccountStrings.my_contacts_social_unavailable), Modifier.padding(top = ItmoTheme.spacing.compact).testTag(MyContactsTestTags.SOCIAL_NOTE))
            }
        }
        item(key = "isu") {
            Column(Modifier.fillMaxWidth().padding(top = ItmoTheme.spacing.related), horizontalAlignment = Alignment.CenterHorizontally) {
                OpenIsu(state, actions)
            }
        }
    }
}

/** Give the value the whole text column so a long address never has to share a line with its label. */
@Composable
private fun ContactLine(row: MyContactRow, onClick: () -> Unit) {
    val label = row.label.asString()
    val quiet = ItmoTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = text(AccountStrings.me_contacts_edit), role = Role.Button, onClick = onClick)
            .heightIn(min = ItmoTheme.spacing.touchTarget)
            .padding(horizontal = ItmoTheme.spacing.cardPadding, vertical = ItmoTheme.spacing.compact)
            .testTag(MyContactsTestTags.row(row.id)),
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(row.icon.drawable), contentDescription = null, Modifier.size(GlyphSize), tint = quiet)
        Column(Modifier.weight(1f)) {
            Text(label, color = quiet, style = ItmoTheme.typography.labelMedium)
            Text(row.value, color = ItmoTheme.colorScheme.onSurface, style = ItmoTheme.typography.bodyMedium)
        }
        Icon(painterResource(Res.drawable.ic_chevron_right), contentDescription = null, Modifier.size(GlyphSize), tint = quiet)
    }
}

@Composable
private fun OpenIsu(state: MyContactsUiState, actions: MyContactsActions, modifier: Modifier = Modifier) {
    TextButton(onClick = { actions.onOpenRoute(state.isuRoute) }, modifier.testTag(MyContactsTestTags.OPEN_ISU)) {
        Text(text(AccountStrings.my_contacts_open_isu))
    }
}

private fun stateAction(label: String, onClick: () -> Unit, style: ContentStateActionStyle = ContentStateActionStyle.Tonal) =
    ContentStateAction(label, onClick, style, Modifier.testTag(MyContactsTestTags.STATE_ACTION))

@Composable
internal fun text(key: String): String = UiText.Res(key).asString()

@Composable
internal fun text(key: String, vararg args: Any): String = UiText.Res(key, args.toList()).asString()

/** The marks of the lines, as the person card's glyphs. */
private val GlyphSize = 20.dp
