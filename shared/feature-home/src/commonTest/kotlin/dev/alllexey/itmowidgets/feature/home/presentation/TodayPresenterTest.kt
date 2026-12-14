package dev.alllexey.itmowidgets.feature.home.presentation

import dev.alllexey.itmowidgets.core.lesson.LessonChange
import dev.alllexey.itmowidgets.core.lesson.LessonDay
import dev.alllexey.itmowidgets.core.lesson.LessonPillKind
import dev.alllexey.itmowidgets.core.lesson.LessonState
import dev.alllexey.itmowidgets.core.lesson.SportMark
import dev.alllexey.itmowidgets.core.lesson.TimelineItem
import dev.alllexey.itmowidgets.core.model.Birthday
import dev.alllexey.itmowidgets.core.model.UserSharing
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.CampusMapArgs
import dev.alllexey.itmowidgets.core.navigation.LessonDetailsArgs
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.navigation.TabRequest
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.AppLanguage
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.buildingShortTitle
import dev.alllexey.itmowidgets.core.text.roomShortTitle
import dev.alllexey.itmowidgets.feature.home.dayLesson
import dev.alllexey.itmowidgets.shared.core.CorePlurals
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.home.HomeStrings
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

class TodayPresenterTest {

    private val monday = LocalDate(2026, 9, 7)
    private val tuesday = LocalDate(2026, 9, 8)
    private val zone = TimeZone.of("Europe/Moscow")

    private val today = listOf(
        dayLesson("08:20", "09:50", "Физика"),
        dayLesson("10:00", "11:30", "Базы данных"),
        dayLesson("11:40", "13:10", "Матанализ"),
        dayLesson("15:20", "16:50", "Английский", room = null, online = true),
    )
    private val tomorrow = listOf(dayLesson("10:00", "11:30", "Алгоритмы"), dayLesson("11:40", "13:10", "История"))
    private val days = listOf(LessonDay(monday, today, null), LessonDay(tuesday, tomorrow, null))
    private val language = AppLanguage.current

    @AfterTest
    fun restoreLanguage() = AppLanguage.select(language.tag)

    @Test
    fun theLessonsThatAreOverFoldIntoOneLineEachAndTheRestStaysOnTheTimeline() {
        val state = content("12:22")

        assertEquals(listOf("08:20", "10:00"), state.past!!.lessons.map { it.start })
        assertEquals(listOf("Физика", "Базы данных"), state.past!!.lessons.map { it.subject })
        assertEquals(roomShortTitle("1506"), state.past!!.lessons.first().place)
        assertNull(state.past!!.end)
        val day = state.day!!
        assertTrue(day.showNow)
        // The lesson that runs, the window after it, the last lesson, the end of the day.
        assertEquals(listOf("Матанализ", "Английский"), subjects(day))
        assertEquals(LessonState.NOW, lesson(day, "Матанализ").state)
        assertIs<TimelineItem.Gap>(day.items[1])
        assertIs<TimelineItem.End>(day.items.last())
        assertNull(state.free)
        assertNull(state.tomorrowDay)
    }

    @Test
    fun aLessonInARoomHasNoButtonAfterItsFirstQuarterOfAnHour() {
        assertTrue(content("12:22").day!!.actions.isEmpty())
        assertTrue(content("11:56").day!!.actions.isEmpty())
    }

    @Test
    fun aLateStudentStillGetsTheWayToTheRoomAndTheRowDropsItsPlaceLine() {
        val day = content("11:48").day!!

        assertEquals(listOf(TodayLessonAction.Route(0, place, AppRoutes.CampusMap(campus("Матанализ", "11:40", "13:10")))), day.actions)
        assertNull(lesson(day, "Матанализ").place)
    }

    @Test
    fun theNextLessonWithinHalfAnHourSaysWhenAndGetsTheWayThere() {
        val day = content("08:05").day!!

        assertNull(content("08:05").past)
        val first = lesson(day, "Физика")
        assertEquals(LessonPillKind.SOON, first.pills.first().kind)
        assertEquals(UiText.Res(HomeStrings.today_in, listOf(minutes(15))), first.pills.first().text)
        assertTrue(LessonPillKind.NEXT !in first.pills.map { it.kind })
        assertEquals(listOf(0), day.actions.map { it.index })
        assertIs<TodayLessonAction.Route>(day.actions.single())
    }

    @Test
    fun withinTheHourTheCountdownIsQuietAndFurtherAwayThereIsNone() {
        val quiet = content("07:40").day!!
        val first = lesson(quiet, "Физика").pills.first()
        assertEquals(LessonPillKind.NEXT, first.kind)
        assertEquals(UiText.Res(HomeStrings.today_in, listOf(minutes(40))), first.text)
        assertTrue(quiet.actions.isEmpty())

        val early = content("07:00").day!!
        assertTrue(pills(early, "Физика").none { it == LessonPillKind.NEXT || it == LessonPillKind.SOON })
    }

    @Test
    fun aWindowThatRunsSaysHowLongIsLeftAndTheNextLessonHasNoCountdown() {
        val day = content("13:40").day!!

        assertEquals(
            UiText.Res(HomeStrings.today_window_left, listOf(UiText.Res(CoreStrings.duration_hours_minutes, listOf(1, 40)))),
            (day.items.first() as TimelineItem.Gap).label,
        )
        assertTrue(pills(day, "Английский").none { it == LessonPillKind.NEXT || it == LessonPillKind.SOON })
        assertTrue(day.actions.isEmpty())
    }

    @Test
    fun anOnlineLessonGetsATonalJoinWithinHalfAnHourAndAFilledOneWhileItRuns() {
        val soon = content("15:00").day!!
        assertEquals(listOf(TodayLessonAction.Join(1, "https://example.org/meet", now = false)), soon.actions)
        // The button says it is online.
        assertTrue(LessonPillKind.ONLINE !in pills(soon, "Английский"))

        val running = content("15:30").day!!
        assertEquals(listOf(TodayLessonAction.Join(0, "https://example.org/meet", now = true)), running.actions)
        assertEquals(listOf("Физика", "Базы данных", "Матанализ"), content("15:30").past!!.lessons.map { it.subject })
    }

    @Test
    fun overlappingLessonsThatRunGetTheirButtonsBoth() {
        val lessons = listOf(
            dayLesson("17:10", "18:40", "Лекция", room = null, online = true),
            dayLesson("18:30", "20:00", "Велоспорт"),
        )
        val day = state(at("18:38"), listOf(LessonDay(monday, lessons, null))).day!!

        assertEquals(listOf("Лекция", "Велоспорт"), subjects(day))
        assertEquals(listOf(TodayLessonAction.Join::class, TodayLessonAction.Route::class), day.actions.map { it::class })
    }

    @Test
    fun whileTodayRunsTomorrowIsTheRailsLastLineThatOpensTheScheduleOnTomorrow() {
        val line = content("12:22").tomorrow!!

        assertEquals(
            UiText.Joined(
                listOf(
                    UiText.Res(HomeStrings.today_tomorrow_row, listOf(UiText.Plural(CorePlurals.schedule_lesson_count, 2, listOf(2)))),
                    UiText.Res(HomeStrings.today_tomorrow_since, listOf("10:00")),
                    roomShortTitle("1506"),
                ),
                ", ",
            ),
            line.text,
        )
        assertEquals(EntryRoute(AppTab.SCHEDULE, request = TabRequest.ScheduleDay("2026-09-08")), line.target)
        assertNull(state(at("12:22"), listOf(LessonDay(monday, today, null))).tomorrow)
    }

    @Test
    fun afterTheLastLessonTodayEndsAndTomorrowsLessonsFollowWithoutCountdownsOrButtons() {
        val state = content("19:40")

        assertEquals(4, state.past!!.lessons.size)
        assertEquals("16:50", state.past!!.end)
        assertNull(state.day)
        assertNull(state.tomorrow)
        assertNull(state.free)
        val tomorrow = state.tomorrowDay!!
        assertEquals(listOf("Алгоритмы", "История"), subjects(tomorrow))
        assertEquals(false, tomorrow.showNow)
        assertTrue(tomorrow.actions.isEmpty())
        assertEquals(UiText.Plural(CorePlurals.schedule_lesson_count, 2, listOf(2)), tomorrow.count)
    }

    @Test
    fun afterTheLastLessonWithAFreeTomorrowTheDaySaysThatLessonsAreOver() {
        val state = state(at("19:40"), listOf(LessonDay(monday, today, null)))

        assertEquals(4, state.past!!.lessons.size)
        assertNull(state.tomorrowDay)
        assertEquals(TodayFree(UiText.Res(HomeStrings.today_over_text)), state.free)
    }

    @Test
    fun aFreeDaySaysSoAndShowsTomorrowsLessons() {
        val state = state(at("09:00"), listOf(LessonDay(monday, emptyList(), null), LessonDay(tuesday, tomorrow, null)))

        assertEquals(TodayFree(UiText.Res(HomeStrings.today_free_today)), state.free)
        assertEquals(listOf("Алгоритмы", "История"), subjects(state.tomorrowDay!!))
        assertNull(state.past)
        assertNull(state.day)
    }

    @Test
    fun aSportQueueLeftTodayStaysOnTheTimelineWithoutAButton() {
        val lessons = listOf(dayLesson("10:00", "11:30"), dayLesson("15:20", "16:50", "Плавание", sport = SportMark.QUEUED))
        val state = state(at("15:00"), listOf(LessonDay(monday, lessons, null)))

        assertNull(state.free)
        assertEquals(listOf("Плавание"), subjects(state.day!!))
        assertTrue(state.day!!.actions.isEmpty())
        assertTrue(LessonPillKind.SOON !in pills(state.day!!, "Плавание"))
    }

    @Test
    fun cancelledLessonsAndSportQueuesNeverGetACountdownOrAButton() {
        val lessons = listOf(
            dayLesson("10:00", "11:30", "Отменённая", change = LessonChange(LocalDateTime(2026, 9, 6, 20, 0), cancelled = true)),
            dayLesson("10:00", "11:30", "Очередь", sport = SportMark.QUEUED),
            dayLesson("10:15", "11:45", "Настоящая"),
        )
        val day = state(at("09:50"), listOf(LessonDay(monday, lessons, null))).day!!

        assertEquals(LessonPillKind.SOON, pills(day, "Настоящая").first())
        assertTrue(pills(day, "Отменённая").none { it == LessonPillKind.SOON || it == LessonPillKind.NEXT })
        assertTrue(pills(day, "Очередь").none { it == LessonPillKind.SOON || it == LessonPillKind.NEXT })
        assertEquals(listOf(2), day.actions.map { it.index })
    }

    @Test
    fun friendsWithABirthdayWithinAWeekAreListedNearestFirst() {
        val friends = listOf(
            friend(4, "Орлов Дмитрий", Birthday(9, 11)),
            friend(2, "Соколова Вера", Birthday(9, 8)),
            friend(5, "Белова Анна", Birthday(9, 14)),
            friend(1, "Каримов Тимур", Birthday(9, 7)),
            friend(3, "Андреев Пётр", Birthday(9, 7)),
            friend(6, "Без даты", null),
        )
        val birthdays = state(at("12:22"), days, friends).birthdays

        assertEquals(listOf(3, 1, 2, 4), birthdays.map { it.isu })
        assertEquals(
            listOf(
                UiText.Dynamic("7 сентября"),
                UiText.Dynamic("7 сентября"),
                UiText.Res(HomeStrings.today_birthday_tomorrow, listOf("8 сентября")),
                UiText.Res(HomeStrings.today_birthday_friday, listOf("11 сентября")),
            ),
            birthdays.map { it.text },
        )
        assertEquals(listOf(true, true, false, false), birthdays.map { it.today })
        assertEquals(AppRoutes.UserProfile(3), birthdays.first().target)
        assertEquals(UiText.Dynamic("Андреев Пётр"), birthdays.first().title)
    }

    @Test
    fun birthdayDatesAreInTheAppLanguage() {
        val friends = listOf(friend(1, "Каримов Тимур", Birthday(9, 7)), friend(2, "Соколова Вера", Birthday(4, 13)))
        val birthdays = { state(LocalDateTime(LocalDate(2026, 4, 12), LocalTime(12, 22)), emptyList(), friends).birthdays.map { it.text } }

        AppLanguage.select("en")
        assertEquals(listOf(UiText.Res(HomeStrings.today_birthday_tomorrow, listOf("13 April"))), birthdays())
        AppLanguage.select("ru-Cyrs")
        assertEquals(listOf(UiText.Res(HomeStrings.today_birthday_tomorrow, listOf("13 апрѣля"))), birthdays())
    }

    @Test
    fun withoutCacheTheFirstRefreshDecidesBetweenLoadingErrorAndNoLessons() {
        val pending = TodayPresenter.state(at("09:00"), emptyList(), emptyList(), emptyList(), TodayRefresh.Pending, false, zone)
        val failed = TodayPresenter.state(at("09:00"), emptyList(), emptyList(), emptyList(), TodayRefresh.Failed(AppError.Network), true, zone)
        val done = TodayPresenter.state(at("09:00"), emptyList(), emptyList(), emptyList(), TodayRefresh.Done, false, zone)

        assertIs<TodayUiState.Loading>(pending)
        assertEquals(TodayUiState.Failed(AppError.Network, retrying = true), failed)
        assertEquals(
            TodayUiState.Content(free = TodayFree(UiText.Res(HomeStrings.today_free_title), UiText.Res(HomeStrings.today_free_text))),
            done,
        )
    }

    @Test
    fun aFailedRefreshOverTheCacheSaysWhenTheDataIsFrom() {
        val cached = listOf(LessonDay(monday, today, Instant.parse("2026-09-07T08:44:00Z")))
        val state = TodayPresenter.state(at("12:22"), cached, emptyList(), emptyList(), TodayRefresh.Failed(AppError.Network), false, zone)

        assertEquals(UiText.Res(HomeStrings.today_stale, listOf("11:44")), (state as TodayUiState.Content).stale)
    }

    private fun at(time: String) = LocalDateTime(monday, LocalTime.parse(time))

    private fun content(time: String) = state(at(time), days)

    private fun state(now: LocalDateTime, days: List<LessonDay>, friends: List<UserSummary> = emptyList()) =
        TodayPresenter.state(now, days, emptyList(), friends, TodayRefresh.Done, false, zone) as TodayUiState.Content

    private fun subjects(day: TodayDay) = lessons(day).map { it.subject }

    private fun lessons(day: TodayDay) = day.items.filterIsInstance<TimelineItem.Lesson>().map { it.lesson }

    private fun lesson(day: TodayDay, subject: String) = lessons(day).first { it.subject == subject }

    private fun pills(day: TodayDay, subject: String) = lesson(day, subject).pills.map { it.kind }

    private val place = UiText.Joined(listOf(roomShortTitle("1506"), buildingShortTitle("Кронверкский пр., 49")), ", ")

    private fun friend(isu: Int, name: String, birthday: Birthday?) =
        UserSummary(isu, name, pictureUrl = null, groups = emptyList(), sharing = UserSharing(sport = false, schedule = false), birthday = birthday)

    private fun campus(subject: String, start: String, end: String) = CampusMapArgs(
        LessonDetailsArgs(1, "2026-09-07", subject, 1, "", start, end, null, null, "1506", null, null, null, null, null, null, null),
        route = true,
    )

    private fun minutes(count: Int) = UiText.Res(CoreStrings.duration_minutes, listOf(count))
}
