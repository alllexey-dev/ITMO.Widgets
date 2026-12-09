package dev.alllexey.itmowidgets.feature.home.presentation

import dev.alllexey.itmowidgets.core.lesson.LessonTarget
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
 * What Сегодня shows at [now] (docs/features/home.md): while today has a lesson that is not over, the hero is the
 * current one or the next one, and under it is what is left of today; once today is over, tomorrow's first lesson and
 * the rest of tomorrow. The hero's lesson is never repeated under it. Cancelled lessons and sport queues are never the
 * hero. Friends whose birthday is within a week come from [friends]. Pure: the caller supplies the moment.
 */
object TodayPresenter {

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
        val lessons = lessons(now, today?.lessons.orEmpty().sortedBy { it.start }, tomorrow?.lessons.orEmpty().sortedBy { it.start })
        val stale = (refresh as? TodayRefresh.Failed)?.let {
            listOfNotNull(today, tomorrow).mapNotNull { it.cachedAt }.minOrNull()?.let { at -> staleLabel(at.toLocalDateTime(zone), now) }
        }
        return TodayUiState.Content(
            hero = lessons.hero,
            day = lessons.day,
            todos = todos,
            birthdays = birthdays(now.date, friends),
            tomorrow = lessons.tomorrow,
            free = lessons.free,
            stale = stale,
            refreshing = refreshing,
            dayWithConcurrentLessons = lessons.dayWithConcurrentLessons,
        )
    }

    private class Lessons(
        val hero: TodayHero?,
        val day: TodayDay?,
        val tomorrow: TodayTomorrow? = null,
        val free: TodayFree? = null,
        val dayWithConcurrentLessons: TodayDay? = null,
    )

    /** [today] and [tomorrow] are sorted by start. */
    private fun lessons(now: LocalDateTime, today: List<DayLesson>, tomorrow: List<DayLesson>): Lessons {
        val time = now.time
        val ahead = today.filter { canLead(it) && it.end > time }
        if (ahead.isNotEmpty()) {
            val current = ahead.firstOrNull { it.start <= time }
            val lesson = current ?: ahead.first()
            val (label, countdown) = when {
                current != null -> HomeStrings.today_hero_now to left(time, lesson.end)
                today.none { canLead(it) && it.end <= time } -> HomeStrings.today_hero_first to inTime(time, lesson.start)
                else -> HomeStrings.today_hero_next to inTime(time, lesson.start)
            }
            val progress = current?.let { share(time, it.start, it.end) }
            val moment = DayMoment.Today(time)
            val dayWithConcurrentLessons = if (ahead.count { it.start <= time } > 1) {
                rest(HomeStrings.today_rest_title, today, lesson, moment, now, includeHero = true)?.takeIf { day ->
                    val firstCurrent = day.items.indexOfFirst { it.isCurrentLesson }
                    day.items.getOrNull(firstCurrent + 1).isCurrentLesson
                }
            } else {
                null
            }
            return Lessons(
                hero = hero(lesson, UiText.Res(label), countdown, progress),
                day = rest(HomeStrings.today_rest_title, today, lesson, moment, now),
                tomorrow = tomorrowRow(now.date.plus(1, DateTimeUnit.DAY), tomorrow),
                dayWithConcurrentLessons = dayWithConcurrentLessons,
            )
        }
        val first = tomorrow.firstOrNull(::canLead)
        if (first != null) {
            val countdown = UiText.Res(HomeStrings.today_at, listOf(first.start.format(DateTexts.TIME)))
            return Lessons(
                hero = hero(first, UiText.Res(HomeStrings.today_hero_tomorrow), countdown, progress = null),
                day = rest(HomeStrings.today_rest_tomorrow_title, tomorrow, first, DayMoment.Future(), now),
            )
        }
        // Nothing to go to today any more and tomorrow: what is left of today (a sport queue), else the quiet card.
        val day = rest(HomeStrings.today_rest_title, today, hero = null, DayMoment.Today(time), now)
        val free = when {
            day != null -> null
            today.any(::canLead) -> TodayFree(UiText.Res(HomeStrings.today_over_title), UiText.Res(HomeStrings.today_over_text))
            else -> TodayFree(UiText.Res(HomeStrings.today_free_title), UiText.Res(HomeStrings.today_free_text))
        }
        return Lessons(hero = null, day = day, free = free)
    }

    /**
     * What is left of [lessons] (sorted by start): skips finished lessons and windows, and includes the [hero]
     * only with [includeHero]. A window before the hero is skipped too.
     */
    private fun rest(
        title: String,
        lessons: List<DayLesson>,
        hero: DayLesson?,
        moment: DayMoment,
        now: LocalDateTime,
        includeHero: Boolean = false,
    ): TodayDay? {
        val heroAt = lessons.indexOfFirst { it === hero }
        val kept = mutableListOf<Int>()
        // The timeline keeps the order of the lessons: the n-th lesson row is the n-th lesson.
        var index = -1
        val items = LessonTimelines.build(lessons, moment, now.date).filter { item ->
            when (item) {
                is TimelineItem.Lesson -> {
                    index++
                    ((includeHero || index != heroAt) && item.lesson.state != LessonState.DONE).also { if (it) kept += index }
                }
                // A window sits between the lesson before it and the next one.
                is TimelineItem.Gap -> index >= heroAt && item.progress < 1f
                is TimelineItem.End -> true
            }
        }
        if (kept.isEmpty()) return null
        val left = kept.count { canLead(lessons[it]) }
        return TodayDay(
            title = UiText.Res(title),
            count = UiText.Res(HomeStrings.today_rest_count, listOf(left, lessons.count(::canLead))).takeIf { left > 0 },
            items = items,
            showNow = moment is DayMoment.Today,
        )
    }

    private val TimelineItem?.isCurrentLesson: Boolean
        get() = this is TimelineItem.Lesson && lesson.state == LessonState.NOW

    /** `Завтра 2 пары` over `С 10:00, Алгоритмы, 1404`: the lessons of [date] to go to; null without one. */
    private fun tomorrowRow(date: LocalDate, lessons: List<DayLesson>): TodayTomorrow? {
        val leading = lessons.filter(::canLead)
        val first = leading.firstOrNull() ?: return null
        val count = UiText.Plural(CorePlurals.schedule_lesson_count, leading.size, listOf(leading.size))
        return TodayTomorrow(
            title = UiText.Res(HomeStrings.today_tomorrow_row, listOf(count)),
            text = UiText.Joined(
                listOfNotNull(
                    UiText.Res(HomeStrings.today_tomorrow_from, listOf(first.start.format(DateTexts.TIME))),
                    UiText.Dynamic(first.subject.trim()),
                    room(first),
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

    private fun hero(lesson: DayLesson, label: UiText, countdown: UiText, progress: Float?) = TodayHero(
        label = label,
        countdown = countdown,
        subject = lesson.subject.trim(),
        byline = LessonTimelines.byline(lesson),
        room = room(lesson),
        address = lesson.building?.trim()?.takeIf { it.isNotEmpty() && !lesson.isOnline },
        online = lesson.isOnline,
        videoUrl = lesson.videoUrl,
        start = lesson.start.format(DateTexts.TIME),
        end = lesson.end.format(DateTexts.TIME),
        progress = progress,
        note = lesson.noteText,
        target = lesson.target,
        route = (lesson.target as? LessonTarget.Lesson)?.args
            ?.takeIf { !lesson.isOnline && !(lesson.room.isNullOrBlank() && lesson.building.isNullOrBlank()) }
            ?.let { AppRoutes.CampusMap(CampusMapArgs(it, route = true)) },
    )

    /** `1506`; null online or without a room. */
    private fun room(lesson: DayLesson): UiText? =
        lesson.room?.trim()?.takeIf { it.isNotEmpty() && !lesson.isOnline }?.let(::roomShortTitle)

    /** A lesson one goes to: not cancelled and not waiting in a sport queue. */
    private fun canLead(lesson: DayLesson) = lesson.change?.cancelled != true && lesson.sport != SportMark.QUEUED

    private fun left(now: LocalTime, end: LocalTime) = UiText.Res(HomeStrings.today_left, listOf(durationText(minutesUntil(now, end))))

    private fun inTime(now: LocalTime, start: LocalTime) =
        UiText.Res(HomeStrings.today_in, listOf(durationText(minutesUntil(now, start))))

    /** Whole minutes from [from] to [to], rounded up, at least one. */
    private fun minutesUntil(from: LocalTime, to: LocalTime): Int {
        val seconds = to.toSecondOfDay() - from.toSecondOfDay()
        return ((seconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE).coerceAtLeast(1)
    }

    private fun share(now: LocalTime, start: LocalTime, end: LocalTime): Float {
        val total = end.toSecondOfDay() - start.toSecondOfDay()
        if (total <= 0) return 1f
        return ((now.toSecondOfDay() - start.toSecondOfDay()).toFloat() / total).coerceIn(0f, 1f)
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
