package dev.alllexey.itmowidgets.feature.home.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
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
     * The [hero] (the lesson to go to now, or tomorrow's first in the evening), under it what is left of its [day],
     * `Нужно сделать` ([todos]), `Дни рождения` ([birthdays]) and the [tomorrow] row, each only when there is
     * something. Without a hero and a day the [free] card says that there are no lessons. [stale] (`Данные на 11:44`)
     * dims the day after a failed refresh; [refreshing] is a pull's indicator. Android uses
     * [dayWithConcurrentLessons] in place of the hero and day when the hero can share the current highlight.
     */
    data class Content(
        val hero: TodayHero?,
        val day: TodayDay?,
        val todos: List<TodayTodo>,
        val birthdays: List<TodayBirthday> = emptyList(),
        val tomorrow: TodayTomorrow? = null,
        val free: TodayFree? = null,
        val stale: UiText? = null,
        val refreshing: Boolean = false,
        val dayWithConcurrentLessons: TodayDay? = null,
    ) : TodayUiState
}

/**
 * The lesson to go to now: [label] (`Сейчас`, `Первая пара`, `Далее`, `Завтра`) and [countdown] (`ещё 48 мин`,
 * `через 15 мин`, `в 10:00`) over the [subject] and [byline]; the big [room] with the building's full [address], or
 * `Онлайн` with `Войти` for [videoUrl]; [time] `10:00–11:30`, the current lesson's elapsed [progress] between
 * [start] and [end]; the lesson's [note]; [route] the campus map's «Маршрут» to an in-person lesson.
 */
data class TodayHero(
    val label: UiText,
    val countdown: UiText,
    val subject: String,
    val byline: UiText,
    val room: UiText?,
    val address: String?,
    val online: Boolean,
    val videoUrl: String?,
    val start: String,
    val end: String,
    val progress: Float?,
    val note: String?,
    val target: LessonTarget,
    val route: AppRoute? = null,
) {
    val time: String get() = "$start–$end"
}

/**
 * What is left of the hero's day under it: [title] (`Дальше сегодня` or `Дальше завтра`), [count] (`ещё 2 из 5`, null
 * when none of what is left is a lesson to go to) and its [items], without the hero's lesson and the ones that are
 * over; [showNow] for today.
 */
data class TodayDay(val title: UiText, val count: UiText?, val items: List<TimelineItem>, val showNow: Boolean)

/** `Завтра 2 пары` over `С 10:00, Алгоритмы, 1404` while the hero is today's; [target] is the schedule on tomorrow. */
data class TodayTomorrow(val title: UiText, val text: UiText, val target: EntryRoute)

/** No lessons to show: `Пар нет` over `Сегодня и завтра свободны`, or `Пары закончились` over `Завтра пар нет`. */
data class TodayFree(val title: UiText, val text: UiText)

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
