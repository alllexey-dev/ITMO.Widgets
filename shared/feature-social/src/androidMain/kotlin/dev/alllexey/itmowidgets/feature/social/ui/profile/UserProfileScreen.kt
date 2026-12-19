package dev.alllexey.itmowidgets.feature.social.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.presentation.GroupPosition
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.designsystem.components.avatar.Avatar
import dev.alllexey.itmowidgets.designsystem.components.expressive.ItmoMark
import dev.alllexey.itmowidgets.designsystem.components.state.AppRefreshBox
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.Skeleton
import dev.alllexey.itmowidgets.designsystem.components.state.SkeletonStyle
import dev.alllexey.itmowidgets.designsystem.icons.drawable
import dev.alllexey.itmowidgets.designsystem.kit.CompactButton
import dev.alllexey.itmowidgets.designsystem.kit.CompactButtonIconSize
import dev.alllexey.itmowidgets.designsystem.kit.CompactButtonRow
import dev.alllexey.itmowidgets.designsystem.kit.HeaderAction
import dev.alllexey.itmowidgets.designsystem.kit.ItmoCard
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupScope
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.social.presentation.CardAction
import dev.alllexey.itmowidgets.feature.social.presentation.ProfileContact
import dev.alllexey.itmowidgets.feature.social.presentation.ProfileFact
import dev.alllexey.itmowidgets.feature.social.presentation.ProfileFactKind
import dev.alllexey.itmowidgets.feature.social.presentation.ProfileReviews
import dev.alllexey.itmowidgets.feature.social.presentation.UserProfileUiState
import dev.alllexey.itmowidgets.feature.social.ui.reviews.OwnTeacherReviewRow
import dev.alllexey.itmowidgets.feature.social.ui.reviews.TeacherReviewActions
import dev.alllexey.itmowidgets.feature.social.ui.reviews.TeacherReviewRow
import dev.alllexey.itmowidgets.feature.social.ui.reviews.TeacherSummaryCard
import dev.alllexey.itmowidgets.feature.social.ui.text
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_cake
import dev.alllexey.itmowidgets.shared.designsystem.ic_calendar_month
import dev.alllexey.itmowidgets.shared.designsystem.ic_check
import dev.alllexey.itmowidgets.shared.designsystem.ic_content_copy
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_group
import dev.alllexey.itmowidgets.shared.designsystem.ic_location_on
import dev.alllexey.itmowidgets.shared.designsystem.ic_person
import dev.alllexey.itmowidgets.shared.designsystem.ic_person_add
import dev.alllexey.itmowidgets.shared.designsystem.ic_schedule
import dev.alllexey.itmowidgets.shared.designsystem.ic_school
import dev.alllexey.itmowidgets.shared.designsystem.ic_share
import dev.alllexey.itmowidgets.shared.designsystem.ic_sprint
import dev.alllexey.itmowidgets.shared.designsystem.ic_summary_collapse
import dev.alllexey.itmowidgets.shared.designsystem.ic_summary_expand
import dev.alllexey.itmowidgets.shared.feature.social.SocialStrings
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * What the person card reports, in `UserProfileViewModel`'s terms: [onAction] is one of the two buttons (the host
 * opens the contact of `Написать`; the ViewModel confirms `В друзьях` before it removes the friend). [onFriends],
 * [onSchedule] and [onSport] fire only for open rows. [onService] gets the address of the person's page of a
 * university service, [onContact] a contact's destination, [onCopyContact] the value a contact shows. Every effect
 * (share, clipboard, navigation) belongs to the host.
 */
class UserProfileActions(
    val onBack: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onCopyIsu: (isu: Int) -> Unit = {},
    val onAction: (CardAction) -> Unit = {},
    val onFriends: () -> Unit = {},
    val onSchedule: () -> Unit = {},
    val onTeacherSchedule: () -> Unit = {},
    val onSport: () -> Unit = {},
    val onToggleSummary: () -> Unit = {},
    val onToggleDetails: () -> Unit = {},
    /** `Ещё 2 контакта`: the facts card opens every contact. */
    val onMoreContacts: () -> Unit = {},
    val onContact: (String) -> Unit = {},
    val onCopyContact: (String) -> Unit = {},
    val onService: (url: String) -> Unit = {},
    val review: TeacherReviewActions = TeacherReviewActions(),
    val onRefresh: () -> Unit = {},
)

/** Test tags of [UserProfileScreen]; the review rows and the summary carry `TeacherReviewTestTags`. */
object UserProfileTestTags {
    const val LIST = "user_profile_list"
    const val LOADING = "user_profile_loading"

    /** The not-found or error state in the page's place. */
    const val STATE = "user_profile_state"
    const val SHARE = "user_profile_share"
    const val HERO = "user_profile_hero"
    const val ISU = "user_profile_isu"
    const val PRIMARY = "user_profile_primary"
    const val SECONDARY = "user_profile_secondary"

    /** The card of facts; the lesson now is its first line. */
    const val FACTS = "user_profile_facts"
    const val NOW = "user_profile_now"
    const val DETAILS_TOGGLE = "user_profile_details_toggle"
    /** A contact line of the facts: a tap copies its value. */
    const val CONTACT = "user_profile_contact"

    /** `Ещё 2 контакта` after the first contact line: opens the rest. */
    const val MORE_CONTACTS = "user_profile_more_contacts"

    /** The rows that lead on. */
    const val OPENS = "user_profile_opens"
    const val FRIENDS = "user_profile_friends"
    const val SCHEDULE = "user_profile_schedule"
    const val TEACHER_SCHEDULE = "user_profile_teacher_schedule"
    const val SPORT = "user_profile_sport"
    const val REVIEWS = "user_profile_reviews"
}

/**
 * The person card (design lab `profile-2026-12`, take 3), one for any ISU: a skeleton until the parts settle,
 * `Профиль не найден` without an action, `Не удалось загрузить` with the reason and `Повторить`, or the card. The card
 * is a lazy list with stable keys: the header at the leading side (64 dp avatar, the name, the position or group
 * line, the ISU with copy), up to two compact buttons, the centred row of icon links ([ProfileLinkButtons]: My ITMO
 * and ISU, then a contact each), one card of facts as plain lines with `Подробнее` and the contact lines (collapsed
 * to the first of three or more), the rows that lead on and the
 * reviews of a teacher. Someone else's hidden data is simply absent. Stateless; the route feeds it.
 */
@Composable
fun UserProfileScreen(
    state: UserProfileUiState,
    actions: UserProfileActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    refreshing: Boolean = false,
) {
    // The header carries the name, so the bar shows only back and share, as a contact card does.
    ItmoDetailScreen(
        title = "",
        onBack = actions.onBack,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier,
        actions = {
            if (state is UserProfileUiState.Content) {
                HeaderAction(
                    painterResource(Res.drawable.ic_share),
                    text(CoreStrings.share_action),
                    onClick = actions.onShare,
                    modifier = Modifier.testTag(UserProfileTestTags.SHARE),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state) {
                UserProfileUiState.Loading -> Skeleton(
                    SkeletonStyle.List,
                    Modifier.testTag(UserProfileTestTags.LOADING),
                    rows = SKELETON_ROWS,
                )
                is UserProfileUiState.Error -> ProfileError(state.error, actions.onRetry)
                is UserProfileUiState.Content -> AppRefreshBox(refreshing, actions.onRefresh, Modifier.fillMaxSize()) {
                    Card(state, actions, listState)
                }
            }
            ItmoSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** A missing person has nothing to retry; any other failure says why and offers `Повторить`. */
@Composable
private fun ProfileError(error: AppError, onRetry: () -> Unit) {
    val notFound = error == AppError.NotFound
    ContentState(
        title = text(if (notFound) SocialStrings.user_profile_not_found_title else CoreStrings.common_load_error_title),
        modifier = Modifier.fillMaxSize().testTag(UserProfileTestTags.STATE),
        icon = painterResource(if (notFound) Res.drawable.ic_person else Res.drawable.ic_error),
        description = if (notFound) null else error.toUiText().asString(),
        action = if (notFound) null else ContentStateAction(text(CoreStrings.common_retry), onRetry),
    )
}

@Composable
private fun Card(state: UserProfileUiState.Content, actions: UserProfileActions, listState: LazyListState) {
    LazyColumn(
        Modifier.fillMaxSize().testTag(UserProfileTestTags.LIST),
        state = listState,
        contentPadding = PaddingValues(
            start = ItmoTheme.spacing.screenMargin,
            end = ItmoTheme.spacing.screenMargin,
            bottom = ItmoTheme.spacing.section,
        ),
        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        item(key = "header", contentType = "header") { Header(state, actions) }
        if (state.actions.isNotEmpty() || state.links.isNotEmpty()) {
            // One item without a gap: the 48 dp targets of the buttons and of the icons already keep them apart.
            item(key = "actions", contentType = "actions") {
                Column {
                    if (state.actions.isNotEmpty()) ActionButtons(state, actions.onAction)
                    ProfileLinkButtons(
                        state.links,
                        onOpen = { link -> if (link.service != null) actions.onService(link.url) else actions.onContact(link.url) },
                        onCopy = actions.onCopyContact,
                    )
                }
            }
        }
        if (state.hasFactsCard) {
            item(key = "facts", contentType = "facts") { Facts(state, actions) }
        }
        opens(state, actions)
        if (state.teaching != null) state.reviews?.let { reviews(it, actions) }
    }
}

/** The avatar, then the name over the position or group lines and the ISU with copy, all at the leading side. */
@Composable
private fun Header(state: UserProfileUiState.Content, actions: UserProfileActions) {
    val name = state.displayName.asString()
    Row(
        Modifier.fillMaxWidth().padding(top = ItmoTheme.spacing.compact).testTag(UserProfileTestTags.HERO),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        Avatar(name, state.pictureUrl, size = AvatarSize, initials = state.initials)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(HeaderLineGap)) {
            Text(
                name,
                Modifier.semantics { heading() },
                // A long double surname breaks at its hyphen or by syllables, never mid-word.
                style = ItmoTheme.typography.titleLarge.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
            )
            state.headline.forEach { line ->
                Text(line.asString(), color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
            }
            IsuLine(state.isu, actions.onCopyIsu)
        }
    }
}

/**
 * `ИСУ 288104 ⧉`: a tap copies the number, which the host confirms. The line takes only its own height in the
 * header; its target is laid over it, is 48 dp tall and reaches up over the lines above, which are no buttons.
 */
@Composable
private fun IsuLine(isu: Int, onCopy: (Int) -> Unit) {
    val label = text(SocialStrings.person_isu_copy, isu)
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
                    text(SocialStrings.user_subtitle_isu, isu),
                    color = ItmoTheme.colorScheme.onSurfaceVariant,
                    style = ItmoTheme.typography.bodyMedium,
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
                    .clickable(onClickLabel = label, role = Role.Button) { onCopy(isu) }
                    .testTag(UserProfileTestTags.ISU)
                    .semantics { contentDescription = label },
            )
        },
    ) { (line, touch), constraints ->
        val shown = line.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val height = maxOf(shown.height, target.roundToPx())
        val over = touch.measure(Constraints.fixed(shown.width + 2 * side.roundToPx(), height))
        layout(shown.width, shown.height) {
            shown.placeRelative(0, 0)
            // Mostly upwards, over the quiet lines: below it would reach the buttons' targets.
            over.placeRelative(-side.roundToPx(), shown.height + side.roundToPx() - height)
        }
    }
}

/**
 * The two compact buttons: the first is filled unless its action is a quiet one. Each says its full action to a
 * screen reader (`Добавить в друзья` on `В друзья`, `Написать: Telegram`).
 */
@Composable
private fun ActionButtons(state: UserProfileUiState.Content, onAction: (CardAction) -> Unit) {
    CompactButtonRow(Modifier.fillMaxWidth()) {
        state.actions.forEachIndexed { index, action ->
            val spoken = state.spokenLabel(action).asString()
            CompactButton(
                onClick = { onAction(action) },
                modifier = Modifier
                    .testTag(if (index == 0) UserProfileTestTags.PRIMARY else UserProfileTestTags.SECONDARY)
                    .semantics { contentDescription = spoken },
                filled = index == 0 && !action.quiet,
                enabled = !state.busy,
                onClickLabel = if (action == CardAction.FRIENDS) text(SocialStrings.user_profile_remove_friend) else null,
            ) {
                ActionLabel(action, state.write)
            }
        }
    }
}

/** The short label after the action's small icon: `Написать` has the icon of where it writes, the invite the app mark. */
@Composable
private fun RowScope.ActionLabel(action: CardAction, write: ProfileContact?) {
    if (action == CardAction.INVITE) {
        Text(text(SocialStrings.user_profile_invite_prefix), Modifier.weight(1f, fill = false), maxLines = 1)
        ItmoMark(Modifier.size(InviteMarkSize).background(Color.White, CircleShape))
        return
    }
    val icon = when (action) {
        CardAction.ADD_FRIEND -> Res.drawable.ic_person_add
        CardAction.ACCEPT_REQUEST, CardAction.FRIENDS -> Res.drawable.ic_check
        CardAction.WRITE -> write?.icon?.drawable
        else -> null
    }
    if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(CompactButtonIconSize))
    // One line wherever it fits: the row stacks first, and only a label wider than the screen wraps.
    Text(action.label.asString())
}

/**
 * One card of plain lines: the facts, then, once `Подробнее` is open, the rest, then the contacts as text that a tap
 * copies: every one of up to two, else the first and `Ещё 2 контакта` until that row opens the rest.
 */
@Composable
private fun Facts(state: UserProfileUiState.Content, actions: UserProfileActions) {
    ItmoCard(Modifier.testTag(UserProfileTestTags.FACTS)) {
        val lines = if (state.detailsExpanded) state.facts + state.details else state.facts
        val contacts = state.contactLines
        // The contacts close the list as lines of the same height and at the same gap as the facts above them.
        Column(verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact)) {
            (lines + contacts.shown).forEach { FactLine(it, actions.onCopyContact) }
            contacts.more?.let { MoreContactsLine(it.asString(), actions.onMoreContacts) }
        }
        if (state.details.isNotEmpty()) DetailsToggle(state.detailsExpanded, actions.onToggleDetails)
    }
}

/**
 * A small glyph (a dot for the lesson now), the text and its quieter notes. A contact shows the name of its kind
 * before the value and a small copy mark after it, and the whole line is a button that copies the value
 * ([DenseLineButton]).
 */
@Composable
private fun FactLine(fact: ProfileFact, onCopy: (String) -> Unit) {
    val contact = fact.contact
    if (contact == null) {
        val tag = if (fact.kind == ProfileFactKind.NOW) Modifier.testTag(UserProfileTestTags.NOW) else Modifier
        FactLineContent(fact, Modifier.fillMaxWidth().then(tag))
        return
    }
    DenseLineButton(UserProfileTestTags.CONTACT, text(SocialStrings.person_contact_copy), { onCopy(contact.value) }) {
        FactLineContent(fact, it)
    }
}

/**
 * `Ещё 2 контакта` with a chevron, in line with the text of the contact above it and in the colour of `Подробнее`:
 * a line of the list that is a button ([DenseLineButton]) and goes away once it has opened the rest.
 */
@Composable
private fun MoreContactsLine(label: String, onClick: () -> Unit) {
    DenseLineButton(UserProfileTestTags.MORE_CONTACTS, onClickLabel = null, onClick) { modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(FactGlyphSize))
            Text(
                label,
                Modifier.padding(start = ItmoTheme.spacing.content, end = ItmoTheme.spacing.related),
                color = ItmoTheme.colorScheme.primary,
                style = ItmoTheme.typography.labelLarge,
            )
            Icon(
                painterResource(Res.drawable.ic_summary_expand),
                contentDescription = null,
                Modifier.size(ToggleIconSize),
                tint = ItmoTheme.colorScheme.primary,
            )
        }
    }
}

/**
 * A line of the facts that is one button and as dense as the other lines: its target is the line and half of the
 * gap to each neighbour, below 48 dp on purpose (docs/design.md, the person card's exceptions). [content] lays the
 * line out with the modifier it gets.
 */
@Composable
private fun DenseLineButton(
    tag: String,
    onClickLabel: String?,
    onClick: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    val bleed = ItmoTheme.spacing.compact / 2
    // The button is taller than the space the line takes by half a gap on each side; the box around it keeps the
    // line's own height, so the lines stay as close as plain facts.
    Box(
        Modifier.fillMaxWidth().layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val inset = bleed.roundToPx()
            layout(placeable.width, placeable.height - 2 * inset) { placeable.placeRelative(0, -inset) }
        },
    ) {
        content(
            Modifier
                .fillMaxWidth()
                .clip(ItmoTheme.shapes.small)
                .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                .testTag(tag)
                .padding(vertical = bleed),
        )
    }
}

@Composable
private fun FactLineContent(fact: ProfileFact, modifier: Modifier) {
    val contact = fact.contact
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
        verticalAlignment = Alignment.Top,
    ) {
        FactGlyph(fact)
        Column(Modifier.weight(1f)) {
            val label = contact?.label?.asString()
            val quiet = ItmoTheme.colorScheme.onSurfaceVariant
            Text(
                buildAnnotatedString {
                    if (label != null) withStyle(SpanStyle(color = quiet)) { append("$label: ") }
                    append(fact.text.asString())
                },
                style = ItmoTheme.typography.bodyMedium,
                fontWeight = if (fact.kind == ProfileFactKind.NOW) FontWeight.Medium else null,
            )
            fact.notes.forEach { note ->
                Text(note.asString(), color = quiet, style = ItmoTheme.typography.bodySmall)
            }
        }
        if (contact != null) {
            // Centred on the first line, as the glyph at the start is.
            Box(Modifier.size(FactGlyphSize), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(Res.drawable.ic_content_copy),
                    contentDescription = null,
                    Modifier.size(CopyIconSize),
                    tint = ItmoTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FactGlyph(fact: ProfileFact) {
    Box(Modifier.size(FactGlyphSize), contentAlignment = Alignment.Center) {
        if (fact.kind == ProfileFactKind.NOW) {
            Box(Modifier.size(NowDotSize).background(ItmoTheme.colorScheme.primary, CircleShape))
        } else {
            val icon = when (fact.kind) {
                ProfileFactKind.NEXT -> Res.drawable.ic_schedule
                ProfileFactKind.TEACHES -> Res.drawable.ic_school
                ProfileFactKind.ROOM -> Res.drawable.ic_location_on
                ProfileFactKind.GROUP -> Res.drawable.ic_group
                ProfileFactKind.BIRTHDAY -> Res.drawable.ic_cake
                ProfileFactKind.CONTACT, ProfileFactKind.NOW -> checkNotNull(fact.contact).icon.drawable
            }
            Icon(painterResource(icon), contentDescription = null, tint = ItmoTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * `Подробнее` or `Свернуть` with a chevron under the facts, in line with their text: a 48 dp text button whose
 * label sits one gap of the lines under the last of them.
 */
@Composable
private fun DetailsToggle(expanded: Boolean, onToggle: () -> Unit) {
    val state = text(if (expanded) SocialStrings.person_details_expanded else SocialStrings.person_details_collapsed)
    val below = ItmoTheme.spacing.content
    val above = ToggleRise
    // The target reaches into the card's bottom padding and over the gap above it, so no empty band is left
    // between the last line and the label.
    Box(
        Modifier
            .padding(start = FactGlyphSize + ItmoTheme.spacing.content - ItmoTheme.spacing.compact)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val rise = above.roundToPx()
                layout(placeable.width, placeable.height - below.roundToPx() - rise) { placeable.placeRelative(0, -rise) }
            },
    ) {
        Row(
            Modifier
                .heightIn(min = ItmoTheme.spacing.touchTarget)
                .clip(ItmoTheme.shapes.full)
                .clickable(onClick = onToggle)
                .semantics {
                    role = Role.Button
                    stateDescription = state
                }
                .testTag(UserProfileTestTags.DETAILS_TOGGLE)
                .padding(horizontal = ItmoTheme.spacing.compact),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
        ) {
            Text(
                text(if (expanded) SocialStrings.person_details_less else SocialStrings.person_details_more),
                color = ItmoTheme.colorScheme.primary,
                style = ItmoTheme.typography.labelLarge,
            )
            Icon(
                painterResource(if (expanded) Res.drawable.ic_summary_collapse else Res.drawable.ic_summary_expand),
                contentDescription = null,
                Modifier.size(ToggleIconSize),
                tint = ItmoTheme.colorScheme.primary,
            )
        }
    }
}

/**
 * The rows that lead on, as one group: the schedule, sport and friends the viewer may open and a teacher's
 * timetable, which comes first for someone who teaches the viewer.
 */
private fun LazyListScope.opens(state: UserProfileUiState.Content, actions: UserProfileActions) {
    val study = state.study
    val teacher = state.teaching != null
    if (!teacher && study?.schedule != true && study?.sport != true && study?.friends != true) return
    item(key = "opens", contentType = "rows") {
        ListGroup(Modifier.testTag(UserProfileTestTags.OPENS)) {
            val timetable: ListGroupScope.() -> Unit = {
                item {
                    OpenRow(
                        SocialStrings.person_teacher_schedule,
                        Res.drawable.ic_calendar_month,
                        UserProfileTestTags.TEACHER_SCHEDULE,
                        actions.onTeacherSchedule,
                    )
                }
            }
            if (teacher && state.teachingFirst) timetable()
            if (study?.schedule == true) {
                item {
                    val title = CoreStrings.user_profile_schedule_title
                    OpenRow(title, Res.drawable.ic_calendar_month, UserProfileTestTags.SCHEDULE, actions.onSchedule)
                }
            }
            if (study?.sport == true) {
                item {
                    OpenRow(CoreStrings.user_profile_sport_title, Res.drawable.ic_sprint, UserProfileTestTags.SPORT, actions.onSport)
                }
            }
            if (study?.friends == true) {
                item {
                    // The numbers come when the person's list is known: how many friends, and how many are shared.
                    ListRow(
                        text(SocialStrings.friends_title),
                        Modifier.testTag(UserProfileTestTags.FRIENDS),
                        subtitle = state.mutualFriends?.asString(),
                        icon = painterResource(Res.drawable.ic_group),
                        iconTone = Tone.Primary,
                        trailing = state.friendCount?.toString(),
                        chevron = true,
                        onClick = actions.onFriends,
                    )
                }
            }
            if (teacher && !state.teachingFirst) timetable()
        }
    }
}

/** The heading with the count, the AI summary, the own review, then the others' reviews as one group. */
private fun LazyListScope.reviews(reviews: ProfileReviews, actions: UserProfileActions) {
    if (reviews.count == 0 && reviews.summary == null) return
    item(key = "reviews:heading", contentType = "title") {
        SectionHeader(
            text(SocialStrings.teacher_reviews_title),
            Modifier.testTag(UserProfileTestTags.REVIEWS),
            count = reviews.count.takeIf { it > 0 }?.toString(),
        )
    }
    reviews.summary?.let { summary ->
        item(key = "reviews:summary", contentType = "summary") {
            TeacherSummaryCard(summary, reviews.summaryExpanded, actions.onToggleSummary)
        }
    }
    reviews.mine?.let { mine ->
        item(key = "reviews:own", contentType = "own-review") {
            OwnTeacherReviewRow(mine, busy = reviews.busyId == mine.id, actions.review)
        }
    }
    if (reviews.items.isNotEmpty()) {
        // One connected group: its rows sit 2 dp apart, not the column's gap; a vote keeps each row by its id.
        item(key = "reviews:list", contentType = "reviews") {
            Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
                reviews.items.forEachIndexed { index, review ->
                    key(review.id, index) {
                        TeacherReviewRow(
                            review,
                            GroupPosition.of(index, reviews.items.size),
                            canVote = reviews.canVote,
                            canReport = reviews.canReport,
                            busy = reviews.busyId == review.id,
                            actions = actions.review,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenRow(title: String, icon: DrawableResource, tag: String, onClick: () -> Unit) {
    ListRow(
        text(title),
        Modifier.testTag(tag),
        icon = painterResource(icon),
        iconTone = Tone.Primary,
        chevron = true,
        onClick = onClick,
    )
}

private const val SKELETON_ROWS = 3
private val AvatarSize = 64.dp
private val HeaderLineGap = 2.dp
private val CopyIconSize = 16.dp
/**
 * How far the details toggle rises over what is above it: the card's own 6 dp between its parts and 14 dp of the
 * target over the label, less the 8 dp between two lines. The label then sits one gap of the lines under the last.
 */
private val ToggleRise = 12.dp
/** The app mark on its white disc inside the invitation button. */
private val InviteMarkSize = 22.dp
/** The glyph column of a fact line; the lesson now has a dot in it. */
private val FactGlyphSize = 20.dp
private val NowDotSize = 8.dp
private val ToggleIconSize = 18.dp
/** The gap between rows of a connected group (design.md, Connected groups). */
private val GroupGap = 2.dp
