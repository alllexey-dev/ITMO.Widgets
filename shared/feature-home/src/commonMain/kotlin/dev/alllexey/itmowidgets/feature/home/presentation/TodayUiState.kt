package dev.alllexey.itmowidgets.feature.home.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.lesson.TimelineItem
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.today.TodayTodo

sealed interface TodayUiState {
    /** Nothing cached and the first refresh still runs. */
    data object Loading : TodayUiState

    /** Nothing cached and the refresh failed: `Не удалось загрузить` with `Повторить`. */
    data class Failed(val error: AppError, val retrying: Boolean) : TodayUiState

    /**
     * The day as one rail (docs/features/home.md): the lessons that are over one line each ([past]), the rest of today
     * on the timeline with the countdowns and the buttons in its rows ([day]), and tomorrow as the rail's last line
     * ([tomorrow]); once today is over or free, tomorrow's lessons as their own timeline ([tomorrowDay]). [free] says
     * there is nothing (`Сегодня пар нет`, `Завтра пар нет`). Then `Нужно сделать` ([todos]) and `Дни рождения`
     * ([birthdays]), each only when there is something. [stale] (`Данные на 11:44`) dims the lessons after a failed
     * refresh; [refreshing] is a pull's indicator.
     */
    data class Content(
        val past: TodayPast? = null,
        val day: TodayDay? = null,
        val tomorrow: TodayTomorrow? = null,
        val tomorrowDay: TodayDay? = null,
        val free: TodayFree? = null,
        val todos: List<TodayTodo> = emptyList(),
        val birthdays: List<TodayBirthday> = emptyList(),
        val stale: UiText? = null,
        val refreshing: Boolean = false,
    ) : TodayUiState
}

/**
 * Today's lessons that are over, one quiet line each on the rail above the [TodayDay]; once the whole day is over the
 * rail ends in [end] (`18:30`) with [endLabel] `Пары закончились`.
 */
data class TodayPast(val lessons: List<TodayPastLesson>, val end: String? = null, val endLabel: UiText? = null)

/** A lesson that is over: [start] `08:20`, the [subject], the short [place] `331` (null online), its [typeId]'s colour. */
data class TodayPastLesson(
    val start: String,
    val subject: String,
    val place: UiText?,
    val typeId: Int,
    val cancelled: Boolean,
)

/**
 * A day on the rail: today's lessons from the first one that is not over, or tomorrow's under [title]
 * (`Завтра, вторник`) with [count] (`2 пары`). The lesson to go to soon says `через 15 мин` and a window the day is in
 * says `Окно, ещё 1 ч 40 мин`; [actions] are the buttons of its rows, each with the index of its lesson in [items];
 * [showNow] for today.
 */
data class TodayDay(
    val items: List<TimelineItem>,
    val showNow: Boolean,
    val actions: List<TodayLessonAction> = emptyList(),
    val title: UiText? = null,
    val count: UiText? = null,
)

/**
 * The button of a row: the place to go as the button that opens the route (`1506, Кронверкский пр., 49`), or `Войти
 * в пару` with the meeting link, [now] (filled) while the lesson runs. The row it belongs to has no place line and no
 * `онлайн` pill then: the button says both.
 */
sealed interface TodayLessonAction {
    val index: Int

    data class Route(override val index: Int, val place: UiText, val route: AppRoute) : TodayLessonAction

    data class Join(override val index: Int, val url: String, val now: Boolean) : TodayLessonAction
}

/** The rail's last line `Завтра 2 пары, с 10:00, 1404` while today has lessons; [target] is the schedule on tomorrow. */
data class TodayTomorrow(val text: UiText, val target: EntryRoute)

/** Nothing to show: `Сегодня пар нет`, `Пар нет` over `Сегодня и завтра свободны`, or `Завтра пар нет` after today. */
data class TodayFree(val title: UiText, val text: UiText? = null)

/**
 * A friend whose birthday is within a week: [title] is the name, [name], [initials] and [pictureUrl] are the avatar's,
 * [text] the day (`7 сентября`, `Завтра, 8 сентября`, `В пятницу, 11 сентября`); [today] adds the `сегодня` pill.
 * [target] is the person.
 */
data class TodayBirthday(
    val isu: Int,
    val title: UiText,
    val name: String,
    val initials: String,
    val pictureUrl: String?,
    val text: UiText,
    val today: Boolean,
    val target: AppRoute,
)
