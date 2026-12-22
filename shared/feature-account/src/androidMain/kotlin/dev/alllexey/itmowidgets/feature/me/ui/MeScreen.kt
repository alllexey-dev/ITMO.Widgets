package dev.alllexey.itmowidgets.feature.me.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.connections.DevicesSummary
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.avatar.Avatar
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ConfirmDialog
import dev.alllexey.itmowidgets.designsystem.icons.drawable
import dev.alllexey.itmowidgets.designsystem.kit.AdaptiveListRow
import dev.alllexey.itmowidgets.designsystem.kit.HeaderAction
import dev.alllexey.itmowidgets.designsystem.kit.ItmoRootScreen
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.RowIconButton
import dev.alllexey.itmowidgets.designsystem.kit.RowIconButtonInset
import dev.alllexey.itmowidgets.designsystem.kit.SmallButton
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.kit.ink
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.me.presentation.MeContacts
import dev.alllexey.itmowidgets.feature.me.presentation.MeHeader
import dev.alllexey.itmowidgets.feature.me.presentation.MeService
import dev.alllexey.itmowidgets.feature.me.presentation.MeUiState
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_brand_github
import dev.alllexey.itmowidgets.shared.designsystem.ic_brand_telegram
import dev.alllexey.itmowidgets.shared.designsystem.ic_chevron_right
import dev.alllexey.itmowidgets.shared.designsystem.ic_code_blocks
import dev.alllexey.itmowidgets.shared.designsystem.ic_content_copy
import dev.alllexey.itmowidgets.shared.designsystem.ic_devices
import dev.alllexey.itmowidgets.shared.designsystem.ic_feedback
import dev.alllexey.itmowidgets.shared.designsystem.ic_group
import dev.alllexey.itmowidgets.shared.designsystem.ic_info
import dev.alllexey.itmowidgets.shared.designsystem.ic_language
import dev.alllexey.itmowidgets.shared.designsystem.ic_logout
import dev.alllexey.itmowidgets.shared.designsystem.ic_map
import dev.alllexey.itmowidgets.shared.designsystem.ic_settings
import dev.alllexey.itmowidgets.shared.designsystem.ic_share
import dev.alllexey.itmowidgets.shared.designsystem.ic_widgets
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** The project pages the `О проекте` row opens; the host knows their addresses. */
enum class MeProjectLink { TELEGRAM, GITHUB, FEEDBACK }

/**
 * What the Профиль tab asks its host to do. Navigation, sharing and links are platform work; [onOpenProjectLink]
 * answers whether any app opened the page, and the route says so when none did. The connection, widget and about
 * rows name no route themselves: the host maps them (the settings pages own them).
 */
data class MeActions(
    val onOpenFriends: () -> Unit = {},
    /** «Сервер ITMO.Widgets», the friends row's `Подключить`. */
    val onOpenConnection: () -> Unit = {},
    val onOpenWidgets: () -> Unit = {},
    /** «Устройства»: app installs, connected clients and ITMO.ID sessions. */
    val onOpenDevices: () -> Unit = {},
    /** The campus map, without a lesson to show. */
    val onOpenMap: () -> Unit = {},
    /** `Сервисы ИТМО`: the university websites in the app's browser, My ITMO and ISU first. */
    val onOpenItmoServices: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    /** «О приложении», which the `О проекте` row opens. */
    val onOpenAbout: () -> Unit = {},
    val onOpenDebugTools: () -> Unit = {},
    /**
     * A route the state names: the user's own person card (`MeHeader.card`), a website of the services row
     * (`MeService.route`), a row a feature added (`MeUiState.entries`).
     */
    val onOpenRoute: (AppRoute) -> Unit = {},
    /** `Мои контакты`: the screen that edits them in ISU (`MeContacts.route`); [MeRoute] reads them again on the return. */
    val onEditContacts: (AppRoute) -> Unit = {},
    /** Copies the ISU number; [MeRoute] does it and confirms. */
    val onCopyIsu: (Int) -> Unit = {},
    /** Shares the profile under the [name] the header shows. */
    val onShareProfile: (name: String, isu: Int) -> Unit = { _, _ -> },
    val onOpenProjectLink: (MeProjectLink) -> Boolean = { true },
    val onSignOut: () -> Unit = {},
)

/** Tags for host and instrumented tests. */
object MeTestTags {
    const val ROOT = "main"
    const val HEADER = "profile_header"
    const val PROFILE_NAME = "profile_name"
    const val PROFILE_GROUP = "profile_group"

    /** The ISU line, which copies the number. */
    const val PROFILE_META = "profile_meta"
    const val CONTACTS_ROW = "contacts_row"
    const val SHARE = "profile_share_button"
    const val FRIENDS_ROW = "friends_row"

    /** `Подключить` on the friends row without the connection. */
    const val CONNECT = "friends_connect_button"
    const val WIDGETS_ROW = "widgets_row"
    const val MAP_ROW = "map_row"
    const val ITMO_SERVICES_ROW = "itmo_services_row"
    const val SETTINGS_ROW = "settings_row"
    const val DEVICES_ROW = "devices_row"
    const val DEBUG_TOOLS_ROW = "debug_tools_row"
    const val ABOUT_ROW = "about_row"
    const val TELEGRAM = "telegram_button"
    const val GITHUB = "github_button"
    const val FEEDBACK = "feedback_button"
    const val SIGN_OUT = "sign_out_row"

    /** A feature's row (`ProfileEntry.id`). */
    fun entry(id: String) = "profile_entry_$id"

    /** A website's button on the services row. */
    fun service(service: MeService) = "service_${service.name.lowercase()}_button"
}

/**
 * The Профиль tab (docs/features/me.md): the one-line root header with `Поделиться`, then four groups of rows with
 * no titles between them and no lines under the rows' names. The first is the user: the identity, which opens their
 * own person card, and `Мои контакты`. The second is people and the university: friends with their count and the
 * requests as a badge (without the connection the row offers `Подключить`), `Сервисы ИТМО` with My ITMO and ISU as
 * buttons, the map and the rows features add. The third is the app: widgets, devices, settings, the developer tools
 * when [showDebugTools] (Android debug builds) and `О проекте` with the project's pages as buttons. The last is the
 * sign-out, which asks first. A row's state stands at its end. Stateless; [MeRoute] feeds it.
 */
@Composable
fun MeScreen(
    state: MeUiState,
    showDebugTools: Boolean,
    actions: MeActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var confirmingSignOut by rememberSaveable { mutableStateOf(false) }
    val name = state.header.name.asString()
    ItmoRootScreen(
        title = text(CoreStrings.tab_profile),
        modifier = modifier,
        actions = {
            val isu = state.header.isu
            if (state.header.shareable && isu != null) {
                HeaderAction(
                    painterResource(Res.drawable.ic_share),
                    text(CoreStrings.share_action),
                    onClick = { actions.onShareProfile(name, isu) },
                    modifier = Modifier.testTag(MeTestTags.SHARE),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                Modifier.fillMaxSize().testTag(MeTestTags.ROOT),
                contentPadding = PaddingValues(
                    start = ItmoTheme.spacing.screenMargin,
                    end = ItmoTheme.spacing.screenMargin,
                    bottom = ItmoTheme.spacing.section,
                ),
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
            ) {
                item(key = "user") { User(state.header, state.contacts, name, actions) }
                item(key = "university") { University(state, actions) }
                item(key = "app") { App(state.devices, showDebugTools, actions) }
                item(key = "sign-out") {
                    ListGroup {
                        item {
                            ListRow(
                                text(AccountStrings.me_sign_out),
                                Modifier.testTag(MeTestTags.SIGN_OUT),
                                icon = painterResource(Res.drawable.ic_logout),
                                danger = true,
                                onClick = { if (!state.signOutInProgress) confirmingSignOut = true },
                            )
                        }
                    }
                }
            }
            ItmoSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
        }
    }
    if (confirmingSignOut) {
        ConfirmDialog(
            title = text(AccountStrings.me_sign_out_confirm_title),
            text = text(AccountStrings.me_sign_out_confirm_message),
            confirmLabel = text(AccountStrings.me_sign_out),
            dismissLabel = text(CoreStrings.common_cancel),
            onConfirm = {
                confirmingSignOut = false
                actions.onSignOut()
            },
            onDismiss = { confirmingSignOut = false },
            danger = true,
        )
    }
}

/** The identity and `Мои контакты` as one group. */
@Composable
private fun User(header: MeHeader, contacts: MeContacts, name: String, actions: MeActions) {
    ListGroup {
        item { Identity(header, name, actions) }
        item { Contacts(contacts, actions.onEditContacts) }
    }
}

/**
 * Avatar, the full name, the study group and the ISU, which a tap copies. With a known ISU the row opens the
 * user's own person card and says so with a chevron; without one it is no target.
 */
@Composable
private fun Identity(header: MeHeader, name: String, actions: MeActions) {
    val card = header.card
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (card != null) Modifier.clickable(role = Role.Button) { actions.onOpenRoute(card) } else Modifier)
            .testTag(MeTestTags.HEADER)
            .padding(ItmoTheme.spacing.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(IdentityGap),
    ) {
        Avatar(name, header.pictureUrl, size = AvatarSize, initials = header.initials)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(IdentityLineGap)) {
            Text(
                name,
                Modifier.testTag(MeTestTags.PROFILE_NAME),
                // A long double surname breaks at its hyphen or by syllables, never mid-word.
                style = ItmoTheme.emphasizedTypography.titleMedium.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
            )
            header.group?.let {
                Text(
                    it.asString(),
                    Modifier.testTag(MeTestTags.PROFILE_GROUP),
                    color = ItmoTheme.colorScheme.onSurfaceVariant,
                    style = ItmoTheme.typography.bodySmall,
                )
            }
            header.isu?.let { IsuLine(it, actions.onCopyIsu) }
        }
        if (card != null) {
            Icon(painterResource(Res.drawable.ic_chevron_right), contentDescription = null, tint = ItmoTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * `ИСУ 284731 ⧉`: a tap copies the number, which the host confirms. The line takes only its own height in the
 * header; its target is laid over it, 48 dp tall, and is an element of its own inside the header's.
 */
@Composable
private fun IsuLine(isu: Int, onCopy: (Int) -> Unit) {
    val label = text(AccountStrings.me_isu_copy, isu)
    val side = ItmoTheme.spacing.compact
    val target = ItmoTheme.spacing.touchTarget
    Layout(
        content = {
            Row(
                Modifier.clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
            ) {
                Text(
                    text(AccountStrings.me_isu, isu),
                    color = ItmoTheme.colorScheme.onSurfaceVariant,
                    style = ItmoTheme.typography.bodySmall,
                )
                Icon(
                    painterResource(Res.drawable.ic_content_copy),
                    contentDescription = null,
                    Modifier.size(CopyIconSize),
                    tint = ItmoTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                Modifier
                    .clip(ItmoTheme.shapes.full)
                    .clickable(role = Role.Button) { onCopy(isu) }
                    .testTag(MeTestTags.PROFILE_META)
                    .semantics { contentDescription = label },
            )
        },
    ) { (line, touch), constraints ->
        val shown = line.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val height = maxOf(shown.height, target.roundToPx())
        val over = touch.measure(Constraints.fixed(shown.width + 2 * side.roundToPx(), height))
        layout(shown.width, shown.height) {
            shown.placeRelative(0, 0)
            over.placeRelative(-side.roundToPx(), (shown.height - height) / 2)
        }
    }
}

/**
 * `Мои контакты`: the kinds of contacts the directory lists as small marks, then `Изменить` (`Добавить` when it
 * lists none). The whole row is the target and opens `Мои контакты`, which edits them. The name stays on one line and
 * the action is never cut: on a narrow screen with a large font the marks that do not fit beside them are left out.
 */
@Composable
private fun Contacts(contacts: MeContacts, onEdit: (AppRoute) -> Unit) {
    val spacing = ItmoTheme.spacing
    val icons = contacts.icons
    Layout(
        content = {
            Text(text(AccountStrings.me_contacts), style = ItmoTheme.typography.bodyLarge)
            Text(
                contacts.action.asString(),
                color = ItmoTheme.colorScheme.primary,
                style = ItmoTheme.typography.labelLarge,
                maxLines = 1,
            )
            icons.forEach {
                Icon(painterResource(it.drawable), contentDescription = null, Modifier.size(ContactIconSize), tint = ItmoTheme.colorScheme.onSurfaceVariant)
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onEdit(contacts.route) }
            .testTag(MeTestTags.CONTACTS_ROW),
    ) { measurables, constraints ->
        val side = spacing.cardPadding.roundToPx()
        val gap = spacing.content.roundToPx()
        val between = spacing.compact.roundToPx()
        val width = constraints.maxWidth
        val action = measurables[1].measure(Constraints(maxWidth = (width - 2 * side) / 2))
        val room = width - 2 * side - action.width - gap
        val marks = measurables.drop(2)
        val mark = ContactIconSize.roundToPx()
        // The marks get what the name's single line leaves, and none of them is drawn in part.
        val markRoom = room - measurables[0].maxIntrinsicWidth(Constraints.Infinity) - gap
        val shown = ((markRoom + between) / (mark + between)).coerceIn(0, marks.size)
        val marksWidth = if (shown == 0) 0 else shown * mark + (shown - 1) * between
        val name = measurables[0].measure(Constraints(maxWidth = (room - if (shown == 0) 0 else marksWidth + gap).coerceAtLeast(0)))
        val placed = marks.take(shown).map { it.measure(Constraints.fixed(mark, mark)) }
        val height = maxOf(spacing.touchTarget.roundToPx(), name.height + 2 * between, action.height + 2 * between)
        layout(width, height) {
            name.placeRelative(side, (height - name.height) / 2)
            action.placeRelative(width - side - action.width, (height - action.height) / 2)
            var x = width - side - action.width - gap - marksWidth
            placed.forEach {
                it.placeRelative(x, (height - mark) / 2)
                x += mark + between
            }
        }
    }
}

/**
 * Friends (their count at the end, the incoming requests as a badge; without the connection the row says so and
 * offers `Подключить`), `Сервисы ИТМО` with My ITMO and ISU as buttons, the campus map, then the rows
 * features add (`Общежитие`), each with its state at the end.
 */
@Composable
private fun University(state: MeUiState, actions: MeActions) {
    val requests = state.incomingRequests
    val badge = text(AccountStrings.me_requests_badge_accessibility, requests)
    ListGroup {
        item {
            if (state.friendsNeedServer) {
                AdaptiveListRow(
                    text(AccountStrings.me_friends_title),
                    Modifier.testTag(MeTestTags.FRIENDS_ROW),
                    subtitle = text(AccountStrings.me_friends_no_server),
                    icon = painterResource(Res.drawable.ic_group),
                    iconTone = null,
                ) {
                    SmallButton(
                        text(AccountStrings.me_gate_fix),
                        onClick = actions.onOpenConnection,
                        modifier = Modifier.testTag(MeTestTags.CONNECT),
                        tonal = true,
                    )
                }
            } else {
                AdaptiveListRow(
                    text(AccountStrings.me_friends_title),
                    Modifier.testTag(MeTestTags.FRIENDS_ROW).semantics { if (requests > 0) contentDescription = badge },
                    icon = painterResource(Res.drawable.ic_group),
                    iconTone = null,
                    badge = requests,
                    status = state.friendsStatus?.asString(),
                    chevron = true,
                    onClick = actions.onOpenFriends,
                )
            }
        }
        item {
            AdaptiveListRow(
                text(AccountStrings.me_itmo_services),
                Modifier.testTag(MeTestTags.ITMO_SERVICES_ROW),
                icon = painterResource(Res.drawable.ic_language),
                iconTone = null,
                chevron = true,
                actionsInset = RowIconButtonInset,
                onClick = actions.onOpenItmoServices,
            ) {
                MeService.entries.forEach { service ->
                    RowIconButton(
                        painterResource(service.icon.drawable),
                        service.title.asString(),
                        onClick = { actions.onOpenRoute(service.route) },
                        modifier = Modifier.testTag(MeTestTags.service(service)),
                        accent = true,
                    )
                }
            }
        }
        item { OpenRow(AccountStrings.me_map, Res.drawable.ic_map, MeTestTags.MAP_ROW, onClick = actions.onOpenMap) }
        state.entries.forEach { entry -> item { EntryRow(entry, actions.onOpenRoute) } }
    }
}

@Composable
private fun EntryRow(entry: ProfileEntry, onOpen: (AppRoute) -> Unit) {
    AdaptiveListRow(
        entry.title.asString(),
        Modifier.testTag(MeTestTags.entry(entry.id)),
        icon = painterResource(entry.icon.drawable),
        iconTone = null,
        status = entry.status?.asString(),
        chevron = true,
        onClick = { onOpen(entry.route) },
    )
}

/**
 * The widgets gallery, «Устройства», the settings, in debug builds the developer tools, and `О проекте`: the row
 * opens «О приложении», its buttons the channel, the repository and the feedback form.
 */
@Composable
private fun App(devices: DevicesSummary, showDebugTools: Boolean, actions: MeActions) {
    ListGroup {
        item {
            OpenRow(AccountStrings.me_widgets_title, Res.drawable.ic_widgets, MeTestTags.WIDGETS_ROW, onClick = actions.onOpenWidgets)
        }
        item {
            ListRow(
                text(AccountStrings.devices_title),
                Modifier.testTag(MeTestTags.DEVICES_ROW),
                icon = painterResource(Res.drawable.ic_devices),
                trailing = devices.count?.toString(),
                chevron = true,
                below = devices.warning?.let { warning ->
                    { Text(warning.asString(), color = Tone.Warning.ink(), style = ItmoTheme.typography.labelLarge) }
                },
                onClick = actions.onOpenDevices,
            )
        }
        item { OpenRow(CoreStrings.settings_title, Res.drawable.ic_settings, MeTestTags.SETTINGS_ROW, onClick = actions.onOpenSettings) }
        if (showDebugTools) {
            item {
                OpenRow(CoreStrings.debug_tools_title, Res.drawable.ic_code_blocks, MeTestTags.DEBUG_TOOLS_ROW, onClick = actions.onOpenDebugTools)
            }
        }
        item {
            AdaptiveListRow(
                text(AccountStrings.me_about),
                Modifier.testTag(MeTestTags.ABOUT_ROW),
                icon = painterResource(Res.drawable.ic_info),
                iconTone = null,
                actionsInset = RowIconButtonInset,
                onClick = actions.onOpenAbout,
            ) {
                ProjectButton(AccountStrings.me_telegram, Res.drawable.ic_brand_telegram, MeTestTags.TELEGRAM) {
                    actions.onOpenProjectLink(MeProjectLink.TELEGRAM)
                }
                ProjectButton(AccountStrings.me_github, Res.drawable.ic_brand_github, MeTestTags.GITHUB) {
                    actions.onOpenProjectLink(MeProjectLink.GITHUB)
                }
                ProjectButton(AccountStrings.me_feedback, Res.drawable.ic_feedback, MeTestTags.FEEDBACK) {
                    actions.onOpenProjectLink(MeProjectLink.FEEDBACK)
                }
            }
        }
    }
}

@Composable
private fun ProjectButton(label: String, icon: DrawableResource, tag: String, onClick: () -> Unit) {
    RowIconButton(painterResource(icon), text(label), onClick = onClick, modifier = Modifier.testTag(tag))
}

/** A row that only opens a screen. */
@Composable
private fun OpenRow(title: String, icon: DrawableResource, tag: String, onClick: () -> Unit) {
    ListRow(
        text(title),
        Modifier.testTag(tag),
        icon = painterResource(icon),
        chevron = true,
        onClick = onClick,
    )
}

@Composable
private fun text(key: String, vararg arguments: Any): String = UiText.Res(key, arguments.toList()).asString()

/** The identity row's avatar. */
private val AvatarSize = 48.dp
private val IdentityGap = 14.dp
private val IdentityLineGap = 2.dp
private val CopyIconSize = 14.dp
private val ContactIconSize = 18.dp
