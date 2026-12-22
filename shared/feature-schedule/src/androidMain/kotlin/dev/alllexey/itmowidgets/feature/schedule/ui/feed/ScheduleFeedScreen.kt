package dev.alllexey.itmowidgets.feature.schedule.ui.feed

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.lesson.TimelineItem
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.designsystem.components.state.AppRefreshBox
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.Skeleton
import dev.alllexey.itmowidgets.designsystem.components.state.SkeletonStyle
import dev.alllexey.itmowidgets.designsystem.kit.HeaderAction
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ItmoRootScreen
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.kit.LessonTimeline
import dev.alllexey.itmowidgets.designsystem.kit.PillSpec
import dev.alllexey.itmowidgets.designsystem.kit.StatusPill
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.kit.WeekStrip
import dev.alllexey.itmowidgets.designsystem.kit.WeekStripDay
import dev.alllexey.itmowidgets.designsystem.kit.WeekStripDot
import dev.alllexey.itmowidgets.designsystem.kit.toTimelineRows
import dev.alllexey.itmowidgets.designsystem.kit.contentColumn
import dev.alllexey.itmowidgets.designsystem.kit.fullBleed
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.schedule.presentation.feed.FeedRow
import dev.alllexey.itmowidgets.feature.schedule.presentation.feed.ScheduleFeedBody
import dev.alllexey.itmowidgets.feature.schedule.presentation.feed.ScheduleFeedPresenter
import dev.alllexey.itmowidgets.feature.schedule.presentation.feed.ScheduleFeedUiState
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.common_back
import dev.alllexey.itmowidgets.shared.compose.strings.common_load_error_title
import dev.alllexey.itmowidgets.shared.compose.strings.common_retry
import dev.alllexey.itmowidgets.shared.compose.strings.schedule_friends_action
import dev.alllexey.itmowidgets.shared.compose.strings.schedule_month_action
import dev.alllexey.itmowidgets.shared.compose.strings.schedule_return_to_mine
import dev.alllexey.itmowidgets.shared.compose.strings.schedule_today
import dev.alllexey.itmowidgets.shared.compose.strings.schedule_today_pill
import dev.alllexey.itmowidgets.shared.designsystem.ic_arrow_upward
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_event_available
import dev.alllexey.itmowidgets.shared.designsystem.ic_group
import dev.alllexey.itmowidgets.shared.designsystem.ic_star_shine
import dev.alllexey.itmowidgets.shared.designsystem.ic_undo
import dev.alllexey.itmowidgets.shared.designsystem.ic_weekend
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import dev.alllexey.itmowidgets.shared.designsystem.Res as KitRes

/** Test tags of [ScheduleFeedScreen]. */
object ScheduleFeedTestTags {
    const val LIST = "schedule:list"
    const val STRIP = "schedule:strip"
    const val LOADING = "schedule:loading"
    const val ERROR = "schedule:error"
    const val TODAY = "schedule:today"
    const val BACK_TO_MINE = "schedule:back_to_mine"
    const val FRIENDS = "schedule:friends"
    const val LESSON_PREFIX = "schedule:lesson:"

    fun week(monday: LocalDate) = "schedule:week:$monday"

    fun row(key: String) = "schedule:row:$key"

    /** The lesson at [index] of the timeline of [date]. */
    fun lesson(date: LocalDate, index: Int) = "$LESSON_PREFIX$date:$index"
}

/** What the feed asks its host to do; [onBack] makes it a pushed screen (another user's schedule). */
data class ScheduleFeedActions(
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onVisibleDate: (LocalDate) -> Unit = {},
    val onNearStart: () -> Unit = {},
    val onNearEnd: () -> Unit = {},
    val onDay: (LocalDate) -> Unit = {},
    val onWeek: (LocalDate) -> Unit = {},
    val onWeekPagingStarted: () -> Unit = {},
    val onToday: () -> Unit = {},
    val onJumped: (Int) -> Unit = {},
    val onMonth: () -> Unit = {},
    val onPickFriend: () -> Unit = {},
    val onBackToMine: () -> Unit = {},
    val onLesson: (LessonTarget) -> Unit = {},
    val onBack: (() -> Unit)? = null,
)

/**
 * Расписание (docs/features/schedule.md): the static root header (`Сентябрь ▾` opens the month sheet, the friends
 * button the picker), the week strip that swipes by weeks, and the feed of days under it: sticky day headers over the
 * kit's timeline, short `пар нет` rows, collapsed weekends. `Сегодня` floats while the feed is off the current week,
 * `Вернуться к своему` while a friend's schedule is shown. Stateless; [ScheduleFeedRoute] feeds it.
 */
@Composable
fun ScheduleFeedScreen(
    state: ScheduleFeedUiState,
    actions: ScheduleFeedActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    snackbars: SnackbarHostState = remember { SnackbarHostState() },
) {
    val title = state.title.asString()
    val subtitle = state.subtitle?.asString()
    val body: @Composable (PaddingValues) -> Unit = { padding -> Body(state, actions, listState, snackbars, padding) }
    val onBack = actions.onBack
    if (onBack != null) {
        ItmoDetailScreen(
            title = title,
            onBack = onBack,
            backLabel = stringResource(Res.string.common_back),
            modifier = modifier,
            subtitle = subtitle,
            floatingActionButton = { Fabs(state, actions) },
            content = body,
        )
    } else {
        ItmoRootScreen(
            title = title,
            modifier = modifier,
            subtitle = subtitle,
            onTitleClick = actions.onMonth.takeIf { state.monthMenu },
            titleClickLabel = stringResource(Res.string.schedule_month_action),
            actions = {
                if (state.canPickFriend) {
                    HeaderAction(
                        painterResource(KitRes.drawable.ic_group),
                        stringResource(Res.string.schedule_friends_action),
                        onClick = actions.onPickFriend,
                        modifier = Modifier.testTag(ScheduleFeedTestTags.FRIENDS),
                    )
                }
            },
            floatingActionButton = { Fabs(state, actions) },
            content = body,
        )
    }
}

@Composable
private fun Fabs(state: ScheduleFeedUiState, actions: ScheduleFeedActions) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content)) {
        if (state.offWeek) {
            Fab(
                stringResource(Res.string.schedule_today),
                painterResource(KitRes.drawable.ic_arrow_upward),
                actions.onToday,
                Modifier.testTag(ScheduleFeedTestTags.TODAY),
                tonal = true,
            )
        }
        if (state.friend != null) {
            Fab(
                stringResource(Res.string.schedule_return_to_mine),
                painterResource(KitRes.drawable.ic_undo),
                actions.onBackToMine,
                Modifier.testTag(ScheduleFeedTestTags.BACK_TO_MINE),
            )
        }
    }
}

@Composable
private fun Fab(text: String, icon: Painter, onClick: () -> Unit, modifier: Modifier, tonal: Boolean = false) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        icon = { Icon(icon, contentDescription = null) },
        text = { Text(text) },
        containerColor = if (tonal) ItmoTheme.colorScheme.tertiaryContainer else ItmoTheme.colorScheme.primaryContainer,
        contentColor = if (tonal) ItmoTheme.colorScheme.onTertiaryContainer else ItmoTheme.colorScheme.onPrimaryContainer,
    )
}

@Composable
private fun Body(
    state: ScheduleFeedUiState,
    actions: ScheduleFeedActions,
    listState: LazyListState,
    snackbars: SnackbarHostState,
    padding: PaddingValues,
) {
    // The week strip swipes from either edge and the divider spans the width; the strip's weeks and the feed are capped.
    Column(Modifier.fillMaxSize().padding(padding.fullBleed())) {
        ScheduleWeekPager(state, actions)
        HorizontalDivider(color = ItmoTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f).contentColumn()) {
            when (val body = state.body) {
                ScheduleFeedBody.Loading -> Skeleton(SkeletonStyle.Cards, Modifier.testTag(ScheduleFeedTestTags.LOADING))
                is ScheduleFeedBody.Failed -> AppRefreshBox(state.refreshing, actions.onRetry, Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        ContentState(
                            title = stringResource(Res.string.common_load_error_title),
                            modifier = Modifier.testTag(ScheduleFeedTestTags.ERROR),
                            icon = painterResource(KitRes.drawable.ic_error),
                            description = body.error.toUiText().asString(),
                            action = ContentStateAction(stringResource(Res.string.common_retry), actions.onRetry),
                        )
                    }
                }
                is ScheduleFeedBody.Days -> AppRefreshBox(state.refreshing, actions.onRefresh, Modifier.fillMaxSize()) {
                    Feed(state, body, actions, listState)
                }
            }
            ItmoSnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** The strip pages by weeks; a swipe that settles on another week moves the feed there, the feed's week moves it. */
@Composable
internal fun ScheduleWeekPager(state: ScheduleFeedUiState, actions: ScheduleFeedActions) {
    val weeks = state.weeks
    if (weeks.isEmpty()) return
    val pager = rememberPagerState(initialPage = state.selectedWeek) { weeks.size }
    val firstMonday = weeks.first().monday
    val selectedMonday = ScheduleFeedPresenter.monday(state.selected)
    var shownFirst by remember { mutableStateOf(firstMonday) }
    var synchronizing by remember { mutableStateOf(false) }
    var userPaging by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var seenJump by remember { mutableStateOf<Int?>(null) }
    var gesture by remember { mutableStateOf(0) }
    val currentMonday by rememberUpdatedState(selectedMonday)
    val onWeek by rememberUpdatedState(actions.onWeek)
    val onPagingStarted by rememberUpdatedState(actions.onWeekPagingStarted)

    LaunchedEffect(pager) {
        pager.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> { gesture++; dragging = true; userPaging = true; onPagingStarted() }
                is DragInteraction.Stop, is DragInteraction.Cancel -> dragging = false
            }
        }
    }
    LaunchedEffect(firstMonday, selectedMonday, state.jump?.id) {
        val explicit = state.jump?.id?.let { it != seenJump } == true
        state.jump?.id?.let { seenJump = it }
        val prepended = shownFirst != firstMonday
        shownFirst = firstMonday
        if (userPaging && !explicit) return@LaunchedEffect
        val interrupted = explicit && (pager.isScrollInProgress || dragging)
        if (explicit) { gesture++; userPaging = false }
        val target = weeks.indexOfFirst { it.monday == selectedMonday }
        if (target < 0 || (!interrupted && pager.currentPage == target && pager.currentPageOffsetFraction == 0f)) return@LaunchedEffect
        synchronizing = true
        try {
            if (interrupted) pager.stopScroll(MutatePriority.PreventUserInput)
            // Stable keys already preserve the week on prepend; never add a manual index shift.
            if (prepended) pager.scrollToPage(target) else pager.animateScrollToPage(target)
        } finally {
            synchronizing = false
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow {
            val key = pager.layoutInfo.visiblePagesInfo.firstOrNull { it.index == pager.settledPage }?.key as? String
            Triple(key, pager.isScrollInProgress || dragging, gesture)
        }.collectLatest { (key, moving, epoch) ->
            if (moving) {
                // Includes accessibility paging, which has no DragInteraction.
                if (!synchronizing && !userPaging) { gesture++; userPaging = true; onPagingStarted() }
                return@collectLatest
            }
            if (!userPaging || synchronizing || key == null) return@collectLatest
            // Drag completion can briefly look idle before its fling starts on the next frame.
            withFrameNanos { }
            val settledKey = pager.layoutInfo.visiblePagesInfo.firstOrNull { it.index == pager.settledPage }?.key
            if (!userPaging || synchronizing || gesture != epoch || pager.isScrollInProgress || dragging || settledKey != key) return@collectLatest
            userPaging = false
            val monday = LocalDate.parse(key)
            if (monday != currentMonday) onWeek(monday)
        }
    }
    HorizontalPager(
        pager,
        Modifier.fillMaxWidth().testTag(ScheduleFeedTestTags.STRIP),
        contentPadding = PaddingValues(horizontal = ItmoTheme.spacing.related),
        key = { weeks[it].monday.toString() },
    ) { page ->
        val week = weeks[page]
        WeekStrip(
            week.days.map {
                WeekStripDay(
                    weekday = it.weekday,
                    number = it.number,
                    today = it.today,
                    past = it.past,
                    dots = it.dots.map { dot -> WeekStripDot(dot.typeId, dot.changed) },
                )
            },
            selected = week.days.indexOfFirst { it.date == state.selected }.takeIf { it >= 0 },
            onDayClick = { index -> actions.onDay(week.days[index].date) },
            modifier = Modifier
                .contentColumn()
                .padding(vertical = ItmoTheme.spacing.compact)
                .testTag(ScheduleFeedTestTags.week(week.monday)),
        )
    }
}

@Composable
private fun Feed(state: ScheduleFeedUiState, body: ScheduleFeedBody.Days, actions: ScheduleFeedActions, listState: LazyListState) {
    val rows by rememberUpdatedState(body.rows)
    val callbacks by rememberUpdatedState(actions)
    LaunchedEffect(state.jump, rows, state.loading) {
        val jump = state.jump ?: return@LaunchedEffect
        // While the day's week loads its row may still arrive; jump to it then.
        if (rows.none { jump.date in it.dates } && state.loading) return@LaunchedEffect
        val index = body.indexOf(jump.date)
        if (index >= 0) listState.scrollToItem(index)
        callbacks.onJumped(jump.id)
    }
    val jumping by rememberUpdatedState(state.jump != null)
    val selected by rememberUpdatedState(state.selected)
    LaunchedEffect(listState) {
        snapshotFlow {
            if (jumping) return@snapshotFlow null
            val row = rows.getOrNull(listState.firstVisibleItemIndex) ?: return@snapshotFlow null
            // A tap on Sunday or the middle of a break must not snap the strip back to the first day.
            if (selected in row.dates) selected else row.date
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { callbacks.onVisibleDate(it) }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            !jumping && rows.isNotEmpty() &&
                (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - EDGE_ROWS
        }.distinctUntilChanged().filter { it }.collect { callbacks.onNearEnd() }
    }
    LaunchedEffect(listState) {
        snapshotFlow { !jumping && rows.isNotEmpty() && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
            .distinctUntilChanged()
            .filter { it }
            .collect { callbacks.onNearStart() }
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag(ScheduleFeedTestTags.LIST),
        state = listState,
        contentPadding = PaddingValues(bottom = ItmoTheme.spacing.fabClearance),
    ) {
        rows.forEach { row ->
            when (row) {
                // Every row that starts a day (and a week) is a sticky header, so a day's header never stays pinned over
                // the free days after it.
                is FeedRow.WeekLabel -> stickyHeader(row.key) { WeekLabel(row.text.asString()) }
                is FeedRow.DayHeader -> stickyHeader(row.key) { DayHeader(row) }
                is FeedRow.Lessons -> item(row.key) {
                    LessonTimeline(
                        row.items.toTimelineRows(),
                        Modifier
                            .padding(horizontal = ItmoTheme.spacing.screenMargin)
                            .padding(bottom = ItmoTheme.spacing.related)
                            .testTag(ScheduleFeedTestTags.row(row.key)),
                        showNow = row.showNow,
                        onLessonClick = { index ->
                            (row.items[index] as? TimelineItem.Lesson)?.let { actions.onLesson(it.lesson.target) }
                        },
                        lessonTag = { index -> ScheduleFeedTestTags.lesson(row.date, index) },
                    )
                }
                is FeedRow.TimeOff -> stickyHeader(row.key) { TimeOffRow(row) }
                is FeedRow.NoLessons -> stickyHeader(row.key) {
                    QuietRow(painterResource(KitRes.drawable.ic_event_available), row.text.asString(), row.key)
                }
                is FeedRow.Weekend -> stickyHeader(row.key) {
                    QuietRow(painterResource(KitRes.drawable.ic_weekend), row.text.asString(), row.key)
                }
            }
        }
    }
}

@Composable
private fun WeekLabel(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(ItmoTheme.colorScheme.background)
            .padding(horizontal = ItmoTheme.spacing.screenMargin)
            .padding(top = ItmoTheme.spacing.group, bottom = ItmoTheme.spacing.related),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = ItmoTheme.colorScheme.primary, style = ItmoTheme.typography.labelLarge)
        HorizontalDivider(Modifier.weight(1f).padding(start = ItmoTheme.spacing.content), color = ItmoTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun DayHeader(row: FeedRow.DayHeader) {
    val colors = ItmoTheme.colorScheme
    // A past day reads as the strip's past days (WeekStrip's PAST_LABEL_ALPHA).
    val emphasis = if (row.past) PAST_HEADER_ALPHA else 1f
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(horizontal = ItmoTheme.spacing.screenMargin)
            .padding(top = ItmoTheme.spacing.content, bottom = ItmoTheme.spacing.compact)
            .semantics(mergeDescendants = true) { heading() }
            .testTag(ScheduleFeedTestTags.row(row.key)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
    ) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
        ) {
            Text(
                row.title,
                Modifier.weight(1f, fill = false),
                color = if (row.today) colors.primary else colors.onSurface.copy(alpha = emphasis),
                style = ItmoTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (row.today) StatusPill(PillSpec(stringResource(Res.string.schedule_today_pill), Tone.Primary, solid = true))
        }
        Text(row.count.asString(), color = colors.onSurfaceVariant.copy(alpha = emphasis), style = ItmoTheme.typography.labelLarge)
    }
}

@Composable
private fun TimeOffRow(row: FeedRow.TimeOff) {
    val colors = ItmoTheme.colorScheme
    val accent = if (row.vacation) colors.primary else colors.tertiary
    Row(
        Modifier.fillMaxWidth().background(colors.surface)
            .padding(horizontal = ItmoTheme.spacing.screenMargin, vertical = ItmoTheme.spacing.content)
            .semantics(mergeDescendants = true) {}
            .testTag(ScheduleFeedTestTags.row(row.key)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        Icon(
            painterResource(if (row.vacation) KitRes.drawable.ic_weekend else KitRes.drawable.ic_star_shine),
            contentDescription = null,
            tint = accent,
        )
        Column {
            Text(row.title.asString(), color = accent, style = ItmoTheme.emphasizedTypography.titleMedium)
            Text(row.range, color = colors.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
        }
    }
}

/** `пар нет` and a free weekend: one quiet row each. */
@Composable
private fun QuietRow(icon: Painter, text: String, key: String) {
    val colors = ItmoTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .testTag(ScheduleFeedTestTags.row(key))
            .padding(horizontal = ItmoTheme.spacing.screenMargin, vertical = ItmoTheme.spacing.content),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant)
        Text(text, color = colors.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
    }
}

/** The feed asks for more weeks this many rows before its end. */
private const val EDGE_ROWS = 4

private const val PAST_HEADER_ALPHA = 0.65f
