package dev.alllexey.itmowidgets.feature.recordbook.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.designsystem.components.expressive.ItmoWavyProgress
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenu
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuGroup
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuItem
import dev.alllexey.itmowidgets.designsystem.components.state.AppRefreshBox
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.LoadingPulse
import dev.alllexey.itmowidgets.designsystem.components.state.Skeleton
import dev.alllexey.itmowidgets.designsystem.components.state.SkeletonStyle
import dev.alllexey.itmowidgets.designsystem.kit.ItmoCard
import dev.alllexey.itmowidgets.designsystem.kit.ItmoRootScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupNote
import dev.alllexey.itmowidgets.designsystem.kit.PointsMeter
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.kit.SportRing
import dev.alllexey.itmowidgets.designsystem.kit.StatusPill
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.kit.ValueWithSource
import dev.alllexey.itmowidgets.designsystem.kit.ink
import dev.alllexey.itmowidgets.designsystem.kit.overlap
import dev.alllexey.itmowidgets.designsystem.kit.tabular
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookBarsNotice
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookBody
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookNextExam
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookPeriods
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookPrograms
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookRow
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookSummary
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookTarget
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookTone
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookUiState
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookValue
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.common_load_error_title
import dev.alllexey.itmowidgets.shared.compose.strings.common_retry
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_bars_connect
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_bars_expired
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_bars_failed
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_bars_hide
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_bars_loading
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_bars_offer
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_bars_sign_in
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_empty_description
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_empty_title
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_period_label
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_program_label
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_refresh_error
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_score_pending
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_session_title
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_sources_action
import dev.alllexey.itmowidgets.shared.compose.strings.recordbook_subject_new
import dev.alllexey.itmowidgets.shared.designsystem.ic_arrow_drop_down
import dev.alllexey.itmowidgets.shared.designsystem.ic_assignment
import dev.alllexey.itmowidgets.shared.designsystem.ic_book_2
import dev.alllexey.itmowidgets.shared.designsystem.ic_chevron_right
import dev.alllexey.itmowidgets.shared.designsystem.ic_close
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_history
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.kit.IconTile
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import dev.alllexey.itmowidgets.shared.designsystem.Res as KitRes

/** Test tags of [RecordbookScreen]. */
object RecordbookTestTags {
    const val LIST = "recordbook:list"
    const val LOADING = "recordbook:loading"
    const val ERROR = "recordbook:error"
    const val EMPTY = "recordbook:empty"
    const val PERIOD = "recordbook:period"
    const val PROGRAM = "recordbook:program"
    const val SUMMARY = "recordbook:summary"
    const val NEXT_EXAM = "recordbook:next_exam"
    const val BARS_OFFER = "recordbook:bars_offer"
    const val BARS_NOTICE = "recordbook:bars_notice"
    const val NEW_MARK = "recordbook:new_mark"

    fun row(id: Long) = "recordbook:row:$id"
    fun source(id: Long) = "recordbook:source:$id"
}

/**
 * What Зачётка asks of its host and its ViewModel. The host opens a [RecordbookTarget] (the subject page or the Спорт
 * tab) and the BARS sign-in; [RecordbookRoute] wires the rest to the ViewModel.
 */
data class RecordbookActions(
    val onOpen: (RecordbookTarget) -> Unit = {},
    val onBarsSignIn: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSelectPeriod: (programId: Long, semester: Int) -> Unit = { _, _ -> },
    val onSelectProgram: (programId: Long) -> Unit = {},
    val onHideOffer: () -> Unit = {},
    val onOpenSources: (key: String) -> Unit = {},
    val onCloseSources: () -> Unit = {},
)

/**
 * Зачётка (docs/features/recordbook.md): the root header with [title], the period's subtitle and the period action,
 * one list: the programme to pick when there are several, the session's hero near the end of the semester, then what
 * needs action first and the rest, each number over its quiet source. A source opens `Откуда баллы`. Stateless; [RecordbookRoute] feeds it.
 */
@Composable
fun RecordbookScreen(
    title: String,
    state: RecordbookUiState,
    actions: RecordbookActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    ItmoRootScreen(
        title = title,
        modifier = modifier,
        subtitle = state.subtitle?.asString(),
        actions = { state.periods?.let { PeriodAction(it, actions.onSelectPeriod) } },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) { Body(state.body, state.programs, actions, listState) }
    }
    val sources = (state.body as? RecordbookBody.Content)?.sources
    if (sources != null) RecordbookSourcesSheet(sources, actions)
}

/** `3 семестр ▾` and its menu: the periods of the open programme, newest first, the chosen one checked. */
@Composable
private fun PeriodAction(periods: RecordbookPeriods, onSelect: (Long, Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, modifier = Modifier.testTag(RecordbookTestTags.PERIOD)) {
            Text(periods.label.asString())
            Icon(painterResource(KitRes.drawable.ic_arrow_drop_down), contentDescription = stringResource(Res.string.recordbook_period_label))
        }
        ItmoMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            groups = listOf(
                ItmoMenuGroup(
                    periods.options.map { option ->
                        ItmoMenuItem(
                            option.title.asString(),
                            { onSelect(option.programId, option.semester) },
                            supportingText = option.detail.asString(),
                            selected = option.selected,
                        )
                    },
                ),
            ),
        )
    }
}

/**
 * `Программная инженерия ▾`, the open programme of several, and the menu of them; the choice is remembered. A line of
 * text, not a card: it stands over the list on every visit, and a long name needs the whole width.
 */
@Composable
private fun ProgramRow(programs: RecordbookPrograms, onSelect: (Long) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                // No rounded clip: the text is flush with the cards' edge, so a clip would cut the corner glyphs.
                .clickable(onClickLabel = stringResource(Res.string.recordbook_program_label), role = Role.DropdownList) {
                    expanded = true
                }
                // The target takes 4 dp more above and below, from the gaps around the line.
                .heightIn(min = 40.dp)
                .testTag(RecordbookTestTags.PROGRAM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                programs.name.asString(),
                Modifier.weight(1f, fill = false),
                color = ItmoTheme.colorScheme.primary,
                style = ItmoTheme.typography.labelLarge,
            )
            Icon(
                painterResource(KitRes.drawable.ic_arrow_drop_down),
                contentDescription = null,
                tint = ItmoTheme.colorScheme.primary,
            )
        }
        ItmoMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            groups = listOf(
                ItmoMenuGroup(
                    programs.options.map { option ->
                        ItmoMenuItem(option.name.asString(), { onSelect(option.id) }, supportingText = option.years, selected = option.selected)
                    },
                ),
            ),
        )
    }
}

/** The programme row scrolls with the list; over a list that is empty, failed or loading it stands on its own. */
@Composable
private fun Body(body: RecordbookBody, programs: RecordbookPrograms?, actions: RecordbookActions, listState: LazyListState) {
    if (body is RecordbookBody.Content) {
        AppRefreshBox(body.refreshing, actions.onRefresh, Modifier.fillMaxSize()) { Content(body, programs, actions, listState) }
        return
    }
    Column(Modifier.fillMaxSize()) {
        if (programs != null) {
            ProgramRow(
                programs,
                actions.onSelectProgram,
                Modifier.padding(horizontal = ItmoTheme.spacing.screenMargin, vertical = ItmoTheme.spacing.related),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { ListState(body, actions) }
    }
}

@Composable
private fun ListState(body: RecordbookBody, actions: RecordbookActions) {
    when (body) {
        RecordbookBody.Loading -> Skeleton(SkeletonStyle.Cards, Modifier.testTag(RecordbookTestTags.LOADING))
        is RecordbookBody.Failed -> AppRefreshBox(body.retrying, actions.onRetry, Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                ContentState(
                    title = stringResource(Res.string.common_load_error_title),
                    modifier = Modifier.testTag(RecordbookTestTags.ERROR),
                    icon = painterResource(KitRes.drawable.ic_error),
                    description = body.error.toUiText().asString(),
                    action = ContentStateAction(stringResource(Res.string.common_retry), actions.onRetry),
                )
            }
        }
        RecordbookBody.Empty -> ContentState(
            title = stringResource(Res.string.recordbook_empty_title),
            modifier = Modifier.testTag(RecordbookTestTags.EMPTY),
            icon = painterResource(KitRes.drawable.ic_book_2),
            description = stringResource(Res.string.recordbook_empty_description),
        )
        is RecordbookBody.Content -> Unit
    }
}

@Composable
private fun Content(
    body: RecordbookBody.Content,
    programs: RecordbookPrograms?,
    actions: RecordbookActions,
    listState: LazyListState,
) {
    LazyColumn(
        Modifier.fillMaxSize().testTag(RecordbookTestTags.LIST),
        state = listState,
        contentPadding = PaddingValues(
            start = ItmoTheme.spacing.screenMargin,
            end = ItmoTheme.spacing.screenMargin,
            top = ItmoTheme.spacing.related,
            bottom = ItmoTheme.spacing.section,
        ),
        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        if (programs != null) item(key = "program") { ProgramRow(programs, actions.onSelectProgram) }
        body.refreshError?.let { error ->
            item(key = "refresh-error") {
                ListGroupNote(stringResource(Res.string.recordbook_refresh_error, error.toUiText().asString()))
            }
        }
        body.summary?.let { summary -> item(key = "summary") { SessionHero(summary, actions.onOpen) } }
        body.barsNotice?.let { notice -> item(key = "bars-notice") { BarsNotice(notice, actions.onBarsSignIn, actions.onRefresh) } }
        body.sections.forEach { section ->
            item(key = "title-${section.title}") { SectionHeader(section.title.asString()) }
            item(key = "section-${section.title}") {
                ListGroup { section.rows.forEach { row -> item { key(row.key) { RecordRow(row, actions) } } } }
            }
        }
        if (body.barsOffer) item(key = "bars-offer") { BarsOffer(actions) }
    }
}

/** The session: `Сдано 3 из 6` on a wavy progress, the average and the next exam; the one hero of the list. */
@Composable
private fun SessionHero(summary: RecordbookSummary, onOpen: (RecordbookTarget) -> Unit) {
    ItmoCard(Modifier.testTag(RecordbookTestTags.SUMMARY), tone = Tone.Primary, hero = true) {
        Text(stringResource(Res.string.recordbook_session_title), style = ItmoTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact)) {
            Text(summary.passed.asString(), style = ItmoTheme.typography.displaySmall.tabular())
            Text(summary.of.asString(), Modifier.padding(bottom = ItmoTheme.spacing.compact), style = ItmoTheme.typography.titleMedium)
        }
        ItmoWavyProgress({ summary.share }, Modifier.fillMaxWidth().padding(vertical = ItmoTheme.spacing.related))
        summary.average?.let { Text(it.asString(), style = ItmoTheme.typography.bodyMedium) }
        summary.next?.let { NextExam(it, onOpen) }
    }
}

/**
 * The next exam under a hairline: its kind, the subject in up to two lines, when and where, the consultation; a tap
 * opens the subject's page.
 */
@Composable
private fun NextExam(next: RecordbookNextExam, onOpen: (RecordbookTarget) -> Unit) {
    HorizontalDivider(Modifier.padding(vertical = ItmoTheme.spacing.compact), color = ItmoTheme.colorScheme.outlineVariant)
    Row(
        Modifier
            .fillMaxWidth()
            // No rounded clip: the row is flush with the hero text, so a clip would cut the corner glyphs.
            .clickable { onOpen(next.target) }
            .testTag(RecordbookTestTags.NEXT_EXAM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related)) {
            Text(next.title.asString(), style = ItmoTheme.typography.labelLarge)
            Text(next.subject, style = ItmoTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(next.line.asString(), style = ItmoTheme.typography.bodyMedium)
            next.consultation?.let { Text(it.asString(), style = ItmoTheme.typography.bodySmall) }
        }
        Icon(painterResource(KitRes.drawable.ic_chevron_right), contentDescription = null)
    }
}

/** BARS over the list: one quiet row with `Войти` or `Повторить`, never a card. */
@Composable
internal fun BarsNotice(notice: RecordbookBarsNotice, onSignIn: () -> Unit, onRetry: () -> Unit) {
    val expired = notice is RecordbookBarsNotice.Expired
    ListGroup(Modifier.testTag(RecordbookTestTags.BARS_NOTICE)) {
        item {
            BarsRow(
                title = stringResource(if (expired) Res.string.recordbook_bars_expired else Res.string.recordbook_bars_failed),
                subtitle = (notice as? RecordbookBarsNotice.Failed)?.error?.toUiText()?.asString(),
                icon = painterResource(if (expired) KitRes.drawable.ic_history else KitRes.drawable.ic_error),
                iconTone = Tone.Warning,
                action = stringResource(if (expired) Res.string.recordbook_bars_sign_in else Res.string.common_retry),
                onAction = if (expired) onSignIn else onRetry,
            )
        }
    }
}

/** The quiet offer under the list: what BARS adds, `Подключить` and a cross that hides it for good. */
@Composable
private fun BarsOffer(actions: RecordbookActions) {
    ListGroup(Modifier.testTag(RecordbookTestTags.BARS_OFFER)) { item { BarsOfferRow(actions.onBarsSignIn, actions.onHideOffer) } }
}

/** `Контрольные и минимумы из БАРС` over `Подключить`; with [onHide] also the cross. */
@Composable
internal fun BarsOfferRow(onConnect: () -> Unit, onHide: (() -> Unit)? = null) {
    BarsRow(
        title = stringResource(Res.string.recordbook_bars_offer),
        icon = painterResource(KitRes.drawable.ic_assignment),
        iconTone = Tone.Neutral,
        action = stringResource(Res.string.recordbook_bars_connect),
        onAction = onConnect,
        onHide = onHide,
    )
}

/**
 * A BARS row of a group on the list-row grid, top-aligned as an M3 multi-line item: the icon tile, the [title] (and
 * [subtitle]) and the cross at the end with [onHide] share the top edge; the [action] text button sits under the title
 * with its label on the title's edge, its 48 dp target reaching into the space around it. The text takes the whole
 * width, so a narrow phone or a large font never squeezes the title into a column that breaks inside words.
 */
@Composable
private fun BarsRow(
    title: String,
    icon: Painter,
    iconTone: Tone,
    action: String,
    onAction: () -> Unit,
    subtitle: String? = null,
    onHide: (() -> Unit)? = null,
) {
    val spacing = ItmoTheme.spacing
    // The text button centres its label in the 48 dp target; this is the space above and below the label.
    val labelInset = with(LocalDensity.current) { (spacing.touchTarget - ItmoTheme.typography.labelLarge.lineHeight.toDp()) / 2 }
        .coerceAtLeast(0.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = spacing.cardPadding, end = if (onHide != null) spacing.related else spacing.cardPadding)
            .padding(vertical = spacing.content),
        horizontalArrangement = Arrangement.spacedBy(spacing.content),
    ) {
        IconTile(icon, iconTone)
        Column(Modifier.weight(1f)) {
            Text(title, style = ItmoTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
            }
            TextButton(
                onClick = onAction,
                Modifier.overlap(
                    top = labelInset - spacing.related,
                    bottom = labelInset,
                    start = ButtonDefaults.TextButtonContentPadding.calculateStartPadding(LayoutDirection.Ltr),
                ),
            ) {
                Text(action)
            }
        }
        if (onHide != null) {
            // The button's 40 dp ring is as tall as the tile and starts with it.
            val ring = (spacing.touchTarget - IconTileHeight) / 2
            IconButton(onClick = onHide, Modifier.overlap(top = ring, bottom = ring)) {
                Icon(
                    painterResource(KitRes.drawable.ic_close),
                    contentDescription = stringResource(Res.string.recordbook_bars_hide),
                    tint = ItmoTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The kit's row icon tile. */
private val IconTileHeight = 40.dp

/**
 * A subject: name and reason or kind on the left, the new-mark dot, the number over its source, the chevron. The number
 * moves under the name when beside it a word would not fit, so a narrow phone or a large font never breaks a word.
 */
@Composable
private fun RecordRow(row: RecordbookRow, actions: RecordbookActions) {
    val meta = row.meta.asString()
    val nameStyle = ItmoTheme.typography.titleMedium
    val metaStyle = ItmoTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    val longestWord = remember(row.name, meta, nameStyle, metaStyle, measurer) {
        maxOf(measurer.longestWord(row.name, nameStyle), measurer.longestWord(meta, metaStyle))
    }
    Row(
        Modifier
            .fillMaxWidth()
            // A number BARS brings may need another line; the row grows smoothly instead of jumping.
            .animateContentSize()
            .clickable { actions.onOpen(row.target) }
            .heightIn(min = ItmoTheme.spacing.touchTarget)
            .padding(start = ItmoTheme.spacing.cardPadding, end = ItmoTheme.spacing.content)
            .padding(vertical = ItmoTheme.spacing.content)
            .testTag(RecordbookTestTags.row(row.id)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        NameAndValue(
            name = {
                Column(verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related)) {
                    Text(row.name, style = nameStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(meta, style = metaStyle, color = row.metaTone.kit().ink())
                }
            },
            value = { RecordValue(row, actions) },
            longestWord = longestWord,
            modifier = Modifier.weight(1f),
        )
        Icon(painterResource(KitRes.drawable.ic_chevron_right), contentDescription = null, tint = ItmoTheme.colorScheme.onSurfaceVariant)
    }
}

/** The new-mark dot and the number over its source, pulsing while BARS has not answered yet. */
@Composable
private fun RecordValue(row: RecordbookRow, actions: RecordbookActions) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content)) {
        if (row.unread) {
            val label = stringResource(Res.string.recordbook_subject_new)
            Box(
                Modifier
                    .size(ItmoTheme.spacing.compact)
                    .clip(CircleShape)
                    .background(ItmoTheme.colorScheme.primary)
                    .semantics { contentDescription = label }
                    .testTag(RecordbookTestTags.NEW_MARK),
            )
        }
        val source = row.source.asString()
        val loading = stringResource(Res.string.recordbook_bars_loading)
        LoadingPulse(row.pending, if (row.pending) Modifier.semantics { stateDescription = loading } else Modifier) {
            ValueWithSource(
                source = source,
                modifier = Modifier.testTag(RecordbookTestTags.source(row.id)),
                stale = row.stale,
                onSourceClick = if (row.hasSources) ({ actions.onOpenSources(row.key) }) else null,
                sourceLabel = stringResource(Res.string.recordbook_sources_action, source),
            ) { RowValue(row.value) }
        }
    }
}

/**
 * [name] beside [value] (both centred) while [longestWord] px still fits beside it; otherwise [value] under [name] at
 * the end, and [name] takes the whole width.
 */
@Composable
private fun NameAndValue(
    name: @Composable () -> Unit,
    value: @Composable () -> Unit,
    longestWord: Int,
    modifier: Modifier = Modifier,
) {
    val gap = ItmoTheme.spacing.content
    Layout(contents = listOf(name, value), modifier) { (names, values), constraints ->
        val gapPx = gap.roundToPx()
        val width = constraints.maxWidth
        val shown = values.single().measure(Constraints(maxWidth = width))
        val beside = width - shown.width - gapPx
        if (beside >= longestWord) {
            val text = names.single().measure(Constraints(maxWidth = beside))
            val height = maxOf(text.height, shown.height)
            layout(width, height) {
                text.place(0, (height - text.height) / 2)
                shown.place(width - shown.width, (height - shown.height) / 2)
            }
        } else {
            val text = names.single().measure(Constraints(maxWidth = width))
            layout(width, text.height + gapPx + shown.height) {
                text.place(0, 0)
                shown.place(width - shown.width, text.height + gapPx)
            }
        }
    }
}

/** The widest single word of [text] in [style], in px. */
private fun TextMeasurer.longestWord(text: String, style: TextStyle): Int =
    text.split(' ').maxOfOrNull { measure(it, style, softWrap = false, maxLines = 1).size.width } ?: 0

@Composable
internal fun RowValue(value: RecordbookValue) {
    when (value) {
        is RecordbookValue.Points -> PointsMeter(value.text, value.share, value.tone.kit())
        is RecordbookValue.Result -> StatusPill(value.text.asString(), tone = value.tone.kit())
        is RecordbookValue.Sport -> SportRing(value.text, value.visits, value.bonus, goalReached = value.goalReached)
        RecordbookValue.None -> Text(
            stringResource(Res.string.recordbook_score_pending),
            style = ItmoTheme.typography.titleLarge,
            color = ItmoTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The kit's tone of a shared one. */
internal fun RecordbookTone.kit(): Tone = when (this) {
    RecordbookTone.NEUTRAL -> Tone.Neutral
    RecordbookTone.PRIMARY -> Tone.Primary
    RecordbookTone.OK -> Tone.Success
    RecordbookTone.WARN -> Tone.Warning
    RecordbookTone.BAD -> Tone.Error
}
