package dev.alllexey.itmowidgets.feature.home.presentation

import dev.alllexey.itmowidgets.core.lesson.LessonPill
import dev.alllexey.itmowidgets.core.lesson.LessonPillKind
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.CampusMapArgs
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.lesson.DayLesson
import dev.alllexey.itmowidgets.core.lesson.DayMoment
import dev.alllexey.itmowidgets.core.lesson.LessonDay
import dev.alllexey.itmowidgets.core.lesson.LessonTimelines
import dev.alllexey.itmowidgets.core.lesson.LessonState
import dev.alllexey.itmowidgets.core.lesson.TimelineItem
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.navigation.TabRequest
import dev.alllexey.itmowidgets.core.text.userDisplayName
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import dev.alllexey.itmowidgets.core.lesson.SportMark
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.buildingShortTitle
import dev.alllexey.itmowidgets.core.text.durationText
import dev.alllexey.itmowidgets.core.text.roomShortTitle
import dev.alllexey.itmowidgets.core.today.TodayTodo
import dev.alllexey.itmowidgets.shared.core.CorePlurals
import dev.alllexey.itmowidgets.shared.feature.home.HomeStrings
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** How the last refresh of Сегодня ended. */
sealed interface TodayRefresh {
    /** None has ended yet. */
    data object Pending : TodayRefresh

    data object Done : TodayRefresh

    data class Failed(val error: AppError) : TodayRefresh
}

/**
 * What Сегодня shows at [now] (docs/features/home.md): today as one rail, the lessons that are over one line each, the
 * rest on the timeline with the countdown and the buttons in its rows, tomorrow as the rail's last line; once today is
 * over or free, tomorrow's lessons as their own timeline. A button is only for a lesson that matters now: an online
 * one while it runs, an in-person one in its first [LATE_MINUTES] minutes, the next one within [SOON_MINUTES] minutes;
 * never tomorrow's. Cancelled lessons and sport queues get neither a countdown nor a button. Friends whose birthday is
 * within a week come from [friends]. Pure: the caller supplies the moment.
 */
object TodayPresenter {

    /** The next lesson's countdown is `primary` and its button shows from this many minutes before it starts. */
    const val SOON_MINUTES = 30

    /** An in-person lesson that runs keeps the way there this long after it starts, for the ones who are late. */
    const val LATE_MINUTES = 15

    /** The next lesson says `через …` from this many minutes before it starts. */
    private const val COUNTDOWN_MINUTES = 60

    fun state(
        now: LocalDateTime,
        days: List<LessonDay>,
        todos: List<TodayTodo>,
        friends: List<UserSummary>,
        refresh: TodayRefresh,
        refreshing: Boolean,
        zone: TimeZone,
    ): TodayUiState {
        val today = days.firstOrNull { it.date == now.date }
        val tomorrow = days.firstOrNull { it.date == now.date.plus(1, DateTimeUnit.DAY) }
        if (today == null && tomorrow == null) {
            when (refresh) {
                TodayRefresh.Pending -> return TodayUiState.Loading
                is TodayRefresh.Failed -> return TodayUiState.Failed(refresh.error, retrying = refreshing)
                TodayRefresh.Done -> Unit
            }
        }
        val stale = (refresh as? TodayRefresh.Failed)?.let {
            listOfNotNull(today, tomorrow).mapNotNull { it.cachedAt }.minOrNull()?.let { at -> staleLabel(at.toLocalDateTime(zone), now) }
        }
        return lessons(now, today?.lessons.orEmpty().sortedBy { it.start }, tomorrow?.lessons.orEmpty().sortedBy { it.start }).copy(
            todos = todos,
            birthdays = birthdays(now.date, friends),
            stale = stale,
            refreshing = refreshing,
        )
    }

    /** [today] and [tomorrow] are sorted by start. */
    private fun lessons(now: LocalDateTime, today: List<DayLesson>, tomorrow: List<DayLesson>): TodayUiState.Content {
        val tomorrowDate = now.date.plus(1, DateTimeUnit.DAY)
        if (today.isEmpty()) {
            val day = tomorrowDay(tomorrowDate, tomorrow, now.date)
            val free = if (day != null) {
                TodayFree(UiText.Res(HomeStrings.today_free_today))
            } else {
                TodayFree(UiText.Res(HomeStrings.today_free_title), UiText.Res(HomeStrings.today_free_text))
            }
            return TodayUiState.Content(free = free, tomorrowDay = day)
        }
        val time = now.time
        val items = LessonTimelines.build(today, DayMoment.Today(time), now.date)
        // The lessons that are over and the windows behind them, up to the first row that is not over.
        val split = items.indexOfFirst { !it.isOver }.let { if (it < 0) items.size else it }
        val pastCount = items.take(split).count { it is TimelineItem.Lesson }
        val pastLessons = items.take(split).filterIsInstance<TimelineItem.Lesson>().mapIndexed { index, item ->
            pastLesson(item, today[index])
        }
        val rest = items.drop(split)
        if (rest.none { it is TimelineItem.Lesson }) {
            val end = rest.lastOrNull() as? TimelineItem.End
            val day = tomorrowDay(tomorrowDate, tomorrow, now.date)
            return TodayUiState.Content(
                past = TodayPast(pastLessons, end?.time, end?.label),
                tomorrowDay = day,
                free = if (day == null) TodayFree(UiText.Res(HomeStrings.today_over_text)) else null,
            )
        }
        val (rows, actions) = rest(rest, today.drop(pastCount), time)
        return TodayUiState.Content(
            past = pastLessons.takeIf { it.isNotEmpty() }?.let { TodayPast(it) },
            day = TodayDay(rows, showNow = true, actions = actions),
            tomorrow = tomorrowLine(tomorrowDate, tomorrow),
        )
    }

    private val TimelineItem.isOver: Boolean
        get() = (this is TimelineItem.Lesson && lesson.state == LessonState.DONE) || (this is TimelineItem.Gap && progress >= 1f)

    private fun pastLesson(item: TimelineItem.Lesson, lesson: DayLesson) = TodayPastLesson(
        start = item.lesson.start,
        subject = item.lesson.subject,
        place = room(lesson),
        typeId = lesson.typeId,
        cancelled = item.lesson.cancelled,
    )

    /**
     * What is left of today ([items], whose lesson rows are [lessons] in order): the next lesson within the hour says
     * `через 15 мин` in place of `далее`, unless a window says how long is left (`Окно, ещё 1 ч 40 мин`); a lesson
     * that matters now gets its button, and its row drops what the button says.
     */
    private fun rest(items: List<TimelineItem>, lessons: List<DayLesson>, time: LocalTime): Pair<List<TimelineItem>, List<TodayLessonAction>> {
        val current = lessons.filter { canLead(it) && it.start <= time && time < it.end }
        val next = lessons.firstOrNull { canLead(it) && it.start > time }
        val untilNext = next?.let { minutesUntil(time, it.start) }
        val inWindow = items.any { it is TimelineItem.Gap && it.progress > 0f && it.progress < 1f }
        val actions = mutableListOf<TodayLessonAction>()
        var lessonIndex = 0
        val rows = items.mapIndexed { index, item ->
            when (item) {
                is TimelineItem.Gap -> {
                    val until = (items.getOrNull(index + 1) as? TimelineItem.Lesson)?.lesson?.start?.let(LocalTime::parse)
                    if (item.progress > 0f && item.progress < 1f && until != null) {
                        item.copy(label = UiText.Res(HomeStrings.today_window_left, listOf(durationText(minutesUntil(time, until)))))
                    } else {
                        item
                    }
                }
                is TimelineItem.End -> item
                is TimelineItem.Lesson -> {
                    val lesson = lessons[lessonIndex++]
                    var ui = item.lesson
                    if (lesson === next && untilNext != null) {
                        val others = ui.pills.filterNot { it.kind == LessonPillKind.NEXT }
                        ui = if (!inWindow && untilNext <= COUNTDOWN_MINUTES) {
                            val kind = if (untilNext <= SOON_MINUTES) LessonPillKind.SOON else LessonPillKind.NEXT
                            ui.copy(pills = listOf(LessonPill(kind, inTime(untilNext))) + others)
                        } else {
                            ui.copy(pills = others)
                        }
                    }
                    val matters = when {
                        lesson in current -> lesson.isOnline || minutesUntil(lesson.start, time) <= LATE_MINUTES
                        lesson === next -> untilNext!! <= SOON_MINUTES
                        else -> false
                    }
                    val action = if (matters) action(index, lesson, now = lesson in current) else null
                    if (action != null) {
                        actions += action
                        ui = when (action) {
                            is TodayLessonAction.Join -> ui.copy(pills = ui.pills.filterNot { it.kind == LessonPillKind.ONLINE })
                            // A moved lesson keeps its place line: the struck old room is worth seeing on the way.
                            is TodayLessonAction.Route -> if (ui.previousPlace == null) ui.copy(place = null) else ui
                        }
                    }
                    item.copy(lesson = ui)
                }
            }
        }
        return rows to actions
    }

    /** `Подключиться` for an online lesson with a link, the place as the way there for one in a room; null without. */
    private fun action(index: Int, lesson: DayLesson, now: Boolean): TodayLessonAction? {
        if (lesson.isOnline) return lesson.videoUrl?.let { TodayLessonAction.Join(index, it, now) }
        val route = route(lesson) ?: return null
        val parts = listOfNotNull(room(lesson), lesson.building?.trim()?.takeIf(String::isNotEmpty)?.let { buildingShortTitle(it) })
        if (parts.isEmpty()) return null
        return TodayLessonAction.Route(index, UiText.Joined(parts, SEPARATOR), route)
    }

    private fun route(lesson: DayLesson): AppRoute? = (lesson.target as? LessonTarget.Lesson)?.args
        ?.takeIf { !lesson.isOnline && !(lesson.room.isNullOrBlank() && lesson.building.isNullOrBlank()) }
        ?.let { AppRoutes.CampusMap(CampusMapArgs(it, route = true)) }

    /** Tomorrow's lessons as their own timeline under `Завтра, вторник` with `2 пары`; null without lessons. */
    private fun tomorrowDay(date: LocalDate, lessons: List<DayLesson>, today: LocalDate): TodayDay? {
        if (lessons.isEmpty()) return null
        val leading = lessons.count(::canLead)
        return TodayDay(
            items = LessonTimelines.build(lessons, DayMoment.Future(), today),
            showNow = false,
            title = UiText.Res(HomeStrings.today_tomorrow_title, listOf(DateTexts.weekday(date.dayOfWeek))),
            count = UiText.Plural(CorePlurals.schedule_lesson_count, leading, listOf(leading)).takeIf { leading > 0 },
        )
    }

    /** `Завтра 2 пары, с 10:00, 1404` (or `онлайн`): the lessons of [date] to go to; null without one. */
    private fun tomorrowLine(date: LocalDate, lessons: List<DayLesson>): TodayTomorrow? {
        val leading = lessons.filter(::canLead)
        val first = leading.firstOrNull() ?: return null
        val count = UiText.Plural(CorePlurals.schedule_lesson_count, leading.size, listOf(leading.size))
        val where = if (first.isOnline) UiText.Res(HomeStrings.today_tomorrow_online) else room(first)
        return TodayTomorrow(
            text = UiText.Joined(
                listOfNotNull(
                    UiText.Res(HomeStrings.today_tomorrow_row, listOf(count)),
                    UiText.Res(HomeStrings.today_tomorrow_since, listOf(first.start.format(DateTexts.TIME))),
                    where,
                ),
                SEPARATOR,
            ),
            target = EntryRoute(AppTab.SCHEDULE, request = TabRequest.ScheduleDay(date.toString())),
        )
    }

    /** The [friends] whose birthday is today or in the next six days: the nearest first, then by name. */
    private fun birthdays(today: LocalDate, friends: List<UserSummary>): List<TodayBirthday> = friends
        .mapNotNull { user -> user.birthday?.daysUntil(today)?.takeIf { it < BIRTHDAY_DAYS }?.let { it to user } }
        .sortedWith(compareBy<Pair<Int, UserSummary>> { it.first }.thenBy { it.second.name })
        .map { (daysLeft, user) ->
            val date = today.plus(daysLeft, DateTimeUnit.DAY)
            val day = date.format(DateTexts.DAY_MONTH)
            TodayBirthday(
                isu = user.isu,
                title = userDisplayName(user.name, user.isu),
                name = user.name,
                initials = user.initials,
                pictureUrl = user.pictureUrl,
                text = when (daysLeft) {
                    0 -> UiText.Dynamic(day)
                    1 -> UiText.Res(HomeStrings.today_birthday_tomorrow, listOf(day))
                    else -> UiText.Res(weekdayKey(date.dayOfWeek), listOf(day))
                },
                today = daysLeft == 0,
                target = AppRoutes.UserProfile(user.isu),
            )
        }

    private fun weekdayKey(day: DayOfWeek) = when (day) {
        DayOfWeek.MONDAY -> HomeStrings.today_birthday_monday
        DayOfWeek.TUESDAY -> HomeStrings.today_birthday_tuesday
        DayOfWeek.WEDNESDAY -> HomeStrings.today_birthday_wednesday
        DayOfWeek.THURSDAY -> HomeStrings.today_birthday_thursday
        DayOfWeek.FRIDAY -> HomeStrings.today_birthday_friday
        DayOfWeek.SATURDAY -> HomeStrings.today_birthday_saturday
        DayOfWeek.SUNDAY -> HomeStrings.today_birthday_sunday
    }

    /** `1506`; null online or without a room. */
    private fun room(lesson: DayLesson): UiText? =
        lesson.room?.trim()?.takeIf { it.isNotEmpty() && !lesson.isOnline }?.let(::roomShortTitle)

    /** A lesson one goes to: not cancelled and not waiting in a sport queue. */
    private fun canLead(lesson: DayLesson) = lesson.change?.cancelled != true && lesson.sport != SportMark.QUEUED

    private fun inTime(minutes: Int) = UiText.Res(HomeStrings.today_in, listOf(durationText(minutes)))

    /** Whole minutes from [from] to [to], rounded up, at least one. */
    private fun minutesUntil(from: LocalTime, to: LocalTime): Int {
        val seconds = to.toSecondOfDay() - from.toSecondOfDay()
        return ((seconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE).coerceAtLeast(1)
    }

    /** `Данные на 11:44` today, `Данные на 7 окт., 11:44` before. */
    private fun staleLabel(at: LocalDateTime, now: LocalDateTime): UiText {
        val text = if (at.date == now.date) at.time.format(DateTexts.TIME) else at.format(DateTexts.DAY_SHORT_MONTH_TIME)
        return UiText.Res(HomeStrings.today_stale, listOf(text))
    }

    private const val SECONDS_PER_MINUTE = 60
    private const val SEPARATOR = ", "

    /** A week: a weekday then names one day. */
    private const val BIRTHDAY_DAYS = 7
}
