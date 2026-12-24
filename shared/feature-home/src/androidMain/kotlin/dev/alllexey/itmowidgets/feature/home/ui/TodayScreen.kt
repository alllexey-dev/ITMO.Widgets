package dev.alllexey.itmowidgets.feature.home.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.lesson.TimelineItem
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.designsystem.components.state.AppRefreshBox
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.Skeleton
import dev.alllexey.itmowidgets.designsystem.components.state.SkeletonStyle
import dev.alllexey.itmowidgets.designsystem.icons.drawable
import dev.alllexey.itmowidgets.designsystem.kit.LessonTimeline
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.PersonListRow
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.kit.SmallButton
import dev.alllexey.itmowidgets.designsystem.kit.StaleContent
import dev.alllexey.itmowidgets.designsystem.kit.StatusPill
import dev.alllexey.itmowidgets.designsystem.kit.TimelineAction
import dev.alllexey.itmowidgets.designsystem.kit.TimelineLink
import dev.alllexey.itmowidgets.designsystem.kit.TimelineRow
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.kit.lessonTypeAccent
import dev.alllexey.itmowidgets.designsystem.kit.toTimelineRows
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.home.presentation.TodayBirthday
import dev.alllexey.itmowidgets.feature.home.presentation.TodayDay
import dev.alllexey.itmowidgets.feature.home.presentation.TodayFree
import dev.alllexey.itmowidgets.feature.home.presentation.TodayLessonAction
import dev.alllexey.itmowidgets.feature.home.presentation.TodayPast
import dev.alllexey.itmowidgets.feature.home.presentation.TodayTomorrow
import dev.alllexey.itmowidgets.feature.home.presentation.TodayUiState
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.common_load_error_title
import dev.alllexey.itmowidgets.shared.compose.strings.common_retry
import dev.alllexey.itmowidgets.shared.compose.strings.today_birthday_today
import dev.alllexey.itmowidgets.shared.compose.strings.today_birthdays_more
import dev.alllexey.itmowidgets.shared.compose.strings.today_birthdays_title
import dev.alllexey.itmowidgets.shared.compose.strings.today_join
import dev.alllexey.itmowidgets.shared.compose.strings.today_todo_title
import dev.alllexey.itmowidgets.shared.designsystem.ic_calendar_month
import dev.alllexey.itmowidgets.shared.designsystem.ic_directions
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_videocam
import dev.alllexey.itmowidgets.shared.designsystem.ic_weekend
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import dev.alllexey.itmowidgets.shared.designsystem.Res as KitRes

/** Test tags of [TodayScreen]. */
object TodayTestTags {
    const val LIST = "today:list"
    const val LOADING = "today:loading"
    const val ERROR = "today:error"
    const val FREE = "today:free"
    const val DAY = "today:day"
    const val TOMORROW = "today:tomorrow"
    const val TOMORROW_DAY = "today:tomorrow-day"
    const val BIRTHDAYS_MORE = "today:birthdays-more"

    /** The row of today's rail at [index] (a past line or a lesson). */
    fun lesson(index: Int) = "today:lesson:$index"

    fun todo(id: String) = "today:todo:$id"

    fun birthday(isu: Int) = "today:birthday:$isu"
}

/**
 * What Сегодня asks its host to do; navigation and the meeting link stay with the platform. [onRoute] opens a screen
 * over Сегодня (the map, a person), [onEntry] runs an entry route (a thing to do, the schedule on tomorrow).
 */
data class TodayActions(
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onLesson: (LessonTarget) -> Unit = {},
    val onJoin: (url: String) -> Unit = {},
    val onRoute: (AppRoute) -> Unit = {},
    val onEntry: (EntryRoute) -> Unit = {},
)

/**
 * Сегодня (docs/features/home.md): the day as one rail, the lessons that are over one line each, the rest with the
 * countdown and the buttons in its rows, tomorrow as its last line; once today is over or free, tomorrow's lessons;
 * then `Нужно сделать` and `Дни рождения`, each when there is something. Pull to refresh; the shell's `Пропуск`
 * button floats over the bottom end, so the list keeps clear of it. A [banner] of the host goes above the day.
 * Stateless; [TodayRoute] feeds it.
 */
@Composable
fun TodayScreen(
    state: TodayUiState,
    actions: TodayActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    banner: (@Composable () -> Unit)? = null,
) {
    when (state) {
        TodayUiState.Loading -> Skeleton(SkeletonStyle.Cards, modifier.testTag(TodayTestTags.LOADING))
        is TodayUiState.Failed -> AppRefreshBox(state.retrying, actions.onRetry, modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                ContentState(
                    title = stringResource(Res.string.common_load_error_title),
                    modifier = Modifier.testTag(TodayTestTags.ERROR),
                    icon = painterResource(KitRes.drawable.ic_error),
                    description = state.error.toUiText().asString(),
                    action = ContentStateAction(stringResource(Res.string.common_retry), actions.onRetry),
                )
            }
        }
        is TodayUiState.Content -> AppRefreshBox(state.refreshing, actions.onRefresh, modifier.fillMaxSize()) {
            Content(state, actions, listState, banner)
        }
    }
}

@Composable
private fun Content(
    state: TodayUiState.Content,
    actions: TodayActions,
    listState: LazyListState,
    banner: (@Composable () -> Unit)?,
) {
    // The list keeps its first row in place when one appears above it: at the top the new one is to be seen.
    LaunchedEffect(banner != null) {
        if (banner != null && listState.firstVisibleItemIndex <= 1 && listState.firstVisibleItemScrollOffset == 0) {
            listState.scrollToItem(0)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag(TodayTestTags.LIST),
        state = listState,
        contentPadding = PaddingValues(
            start = ItmoTheme.spacing.screenMargin,
            end = ItmoTheme.spacing.screenMargin,
            top = ItmoTheme.spacing.related,
            bottom = ItmoTheme.spacing.fabClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        if (banner != null) item(key = "banner") { banner() }
        val stale = state.stale
        // A free day says so first; after a day that is over it follows the day (`Завтра пар нет`).
        val free = state.free
        if (free != null && state.past == null) item(key = "free") {
            val alone = state.tomorrowDay == null && state.todos.isEmpty() && state.birthdays.isEmpty() && banner == null
            if (alone && stale == null) {
                ContentState(
                    title = free.title.asString(),
                    description = free.text?.asString(),
                    icon = painterResource(KitRes.drawable.ic_weekend),
                    modifier = Modifier.fillParentMaxHeight().testTag(TodayTestTags.FREE),
                )
            } else {
                Free(free)
            }
        }
        if (state.past != null || state.day != null) {
            item(key = "day") {
                val today: @Composable () -> Unit = { Today(state.past, state.day, state.tomorrow, actions) }
                if (stale == null) today() else StaleContent(stale.asString()) { today() }
            }
        } else if (stale != null && state.tomorrowDay == null) {
            item(key = "stale") { StaleContent(stale.asString()) {} }
        }
        if (free != null && state.past != null) item(key = "free") { Free(free) }
        state.tomorrowDay?.let { day ->
            item(key = "tomorrow-title") { SectionHeader(day.title?.asString().orEmpty(), count = day.count?.asString()) }
            item(key = "tomorrow-day") {
                val timeline: @Composable () -> Unit = { TomorrowDay(day, actions) }
                if (stale != null && state.past == null) StaleContent(stale.asString()) { timeline() } else timeline()
            }
        }
        if (state.todos.isNotEmpty()) {
            item(key = "todo-title") { SectionHeader(stringResource(Res.string.today_todo_title)) }
            item(key = "todos") {
                ListGroup {
                    state.todos.forEach { todo ->
                        item {
                            ListRow(
                                title = todo.title.asString(),
                                modifier = Modifier.testTag(TodayTestTags.todo(todo.id)),
                                subtitle = todo.reason.asString(),
                                icon = painterResource(todo.icon.drawable),
                                iconTone = Tone.Warning,
                                accessory = { SmallButton(todo.action.asString(), onClick = { actions.onEntry(todo.target) }, tonal = true) },
                            )
                        }
                    }
                }
            }
        }
        if (state.birthdays.isNotEmpty()) {
            item(key = "birthdays-title") { SectionHeader(stringResource(Res.string.today_birthdays_title)) }
            item(key = "birthdays") { Birthdays(state.birthdays, actions) }
        }
    }
}

/** `Сегодня пар нет`, or `Пар нет` over `Сегодня и завтра свободны`: the screen's only words about the day then. */
@Composable
private fun Free(free: TodayFree) {
    Column(Modifier.padding(horizontal = ItmoTheme.spacing.related).testTag(TodayTestTags.FREE)) {
        Text(free.title.asString(), style = ItmoTheme.typography.titleLarge)
        free.text?.let { Text(it.asString(), color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium) }
    }
}

/**
 * Today on one rail: the [past] lines, then the [day] (or the end mark once it is over), then [tomorrow] as its last
 * line. A lesson row opens its lesson's sheet; the rows that matter now carry their button.
 */
@Composable
private fun Today(past: TodayPast?, day: TodayDay?, tomorrow: TodayTomorrow?, actions: TodayActions) {
    val briefs = past?.lessons.orEmpty().map { lesson ->
        TimelineRow.Brief(
            start = lesson.start,
            text = listOfNotNull(lesson.subject, lesson.place?.asString()).joinToString(BRIEF_SEPARATOR),
            accent = lessonTypeAccent(lesson.typeId),
            cancelled = lesson.cancelled,
        )
    }
    val end = past?.end?.let { listOf(TimelineRow.End(it, reached = true, label = past.endLabel?.asString())) }.orEmpty()
    val rows = briefs + (day?.items?.toTimelineRows() ?: end)
    val join = stringResource(Res.string.today_join)
    val route = painterResource(KitRes.drawable.ic_directions)
    val video = painterResource(KitRes.drawable.ic_videocam)
    // Each button by its row on the rail, the briefs above the day counted in.
    val buttons = day?.actions.orEmpty().associate { action ->
        briefs.size + action.index to when (action) {
            is TodayLessonAction.Route -> TimelineAction(action.place.asString(), route, prominent = false) { actions.onRoute(action.route) }
            is TodayLessonAction.Join -> TimelineAction(join, video, prominent = action.now) { actions.onJoin(action.url) }
        }
    }
    Column {
        LessonTimeline(
            rows,
            Modifier.testTag(TodayTestTags.DAY),
            showNow = true,
            onLessonClick = { index ->
                (day?.items?.getOrNull(index - briefs.size) as? TimelineItem.Lesson)?.let { actions.onLesson(it.lesson.target) }
            },
            lessonTag = TodayTestTags::lesson,
            lessonAction = buttons::get,
        )
        tomorrow?.let {
            TimelineLink(
                it.text.asString(),
                painterResource(KitRes.drawable.ic_calendar_month),
                onClick = { actions.onEntry(it.target) },
                modifier = Modifier.testTag(TodayTestTags.TOMORROW),
            )
        }
    }
}

/** Tomorrow's lessons once today is over or free: a plain timeline, no countdown and no buttons. */
@Composable
private fun TomorrowDay(day: TodayDay, actions: TodayActions) {
    LessonTimeline(
        day.items.toTimelineRows(),
        Modifier.testTag(TodayTestTags.TOMORROW_DAY),
        onLessonClick = { index -> (day.items[index] as? TimelineItem.Lesson)?.let { actions.onLesson(it.lesson.target) } },
    )
}

/**
 * Friends whose birthday is within a week: the person, the day, `сегодня` on the day itself; a row opens the person.
 * Past [VISIBLE_BIRTHDAYS] the rest fold into `Ещё 2 на неделе` with their names, which opens them in place.
 */
@Composable
private fun Birthdays(birthdays: List<TodayBirthday>, actions: TodayActions) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val folded = !expanded && birthdays.size > VISIBLE_BIRTHDAYS + 1
    val shown = if (folded) birthdays.take(VISIBLE_BIRTHDAYS) else birthdays
    val today = stringResource(Res.string.today_birthday_today)
    ListGroup {
        shown.forEach { person ->
            item {
                PersonListRow(
                    title = person.title.asString(),
                    pictureUrl = person.pictureUrl,
                    modifier = Modifier.testTag(TodayTestTags.birthday(person.isu)),
                    name = person.name,
                    initials = person.initials,
                    subtitle = person.text.asString(),
                    accessory = if (person.today) {
                        { StatusPill(today, tone = Tone.Primary) }
                    } else {
                        null
                    },
                    chevron = true,
                    onClick = { actions.onRoute(person.target) },
                )
            }
        }
        if (folded) {
            val rest = birthdays.drop(VISIBLE_BIRTHDAYS)
            item {
                ListRow(
                    title = stringResource(Res.string.today_birthdays_more, rest.size),
                    modifier = Modifier.testTag(TodayTestTags.BIRTHDAYS_MORE),
                    subtitle = rest.map { it.title.asString() }.joinToString(BRIEF_LIST_SEPARATOR),
                    chevron = true,
                    onClick = { expanded = true },
                )
            }
        }
    }
}

/** The birthdays shown before the rest fold into one row; a single one more is shown as itself. */
private const val VISIBLE_BIRTHDAYS = 2

private const val BRIEF_SEPARATOR = " · "
private const val BRIEF_LIST_SEPARATOR = ", "
