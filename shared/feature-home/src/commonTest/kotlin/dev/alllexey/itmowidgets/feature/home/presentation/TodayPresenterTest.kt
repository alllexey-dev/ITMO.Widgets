package dev.alllexey.itmowidgets.feature.home.presentation

import dev.alllexey.itmowidgets.core.lesson.LessonChange
import dev.alllexey.itmowidgets.core.lesson.LessonDay
import dev.alllexey.itmowidgets.core.lesson.LessonState
import dev.alllexey.itmowidgets.core.lesson.SportMark
import dev.alllexey.itmowidgets.core.lesson.TimelineItem
import dev.alllexey.itmowidgets.core.model.Birthday
import dev.alllexey.itmowidgets.core.model.UserSharing
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.navigation.TabRequest
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.roomShortTitle
import dev.alllexey.itmowidgets.feature.home.dayLesson
import dev.alllexey.itmowidgets.shared.core.CorePlurals
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.home.HomeStrings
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

    @Test
    fun duringALessonTheHeroIsThatLessonWithTheTimeLeft() {
        val state = content("12:22")
        val hero = state.hero!!

        assertEquals(UiText.Res(HomeStrings.today_hero_now), hero.label)
        assertEquals(UiText.Res(HomeStrings.today_left, listOf(minutes(48))), hero.countdown)
        assertEquals("Матанализ", hero.subject)
        assertEquals("11:40–13:10", hero.time)
        assertEquals(42f / 90f, hero.progress!!, 0.001f)
    }

    @Test
    fun theGroupedDayIncludesBothCurrentLessonsUntilTheFirstEnds() {
        val lessons = listOf(dayLesson("17:10", "18:40", "Лекция"), dayLesson("18:30", "20:00", "Велоспорт"))
        val days = listOf(LessonDay(monday, lessons, null))

        val overlapping = state(at("18:38"), days)
        assertEquals("Лекция", overlapping.hero?.subject)
        assertEquals(listOf("Велоспорт"), subjects(overlapping.day!!))
        val group = overlapping.dayWithConcurrentLessons!!
        assertEquals(listOf("Лекция", "Велоспорт"), subjects(group))
        assertTrue(group.items.filterIsInstance<TimelineItem.Lesson>().all { it.lesson.state == LessonState.NOW })

        val later = state(at("18:40"), days)
        assertEquals("Велоспорт", later.hero?.subject)
        assertNull(later.dayWithConcurrentLessons)
    }

    @Test
    fun underTheHeroIsWhatIsLeftOfTheDayWithoutTheHerosLesson() {
        val day = content("12:22").day!!

        assertEquals(UiText.Res(HomeStrings.today_rest_title), day.title)
        assertEquals(UiText.Res(HomeStrings.today_rest_count, listOf(1, 4)), day.count)
        assertTrue(day.showNow)
        // The window after the lesson that runs, the lesson after it, the end of the day.
        assertIs<TimelineItem.Gap>(day.items[0])
        assertEquals(listOf("Английский"), subjects(day))
        assertIs<TimelineItem.End>(day.items.last())
        assertEquals(3, day.items.size)
    }

    @Test
    fun beforeTheFirstLessonTheRestIsEveryLessonButTheFirst() {
        val day = content("08:05").day!!

        assertEquals(listOf("Базы данных", "Матанализ", "Английский"), subjects(day))
        assertEquals(UiText.Res(HomeStrings.today_rest_count, listOf(3, 4)), day.count)
        // `далее` was the hero's: nothing under it repeats it.
        assertTrue(day.items.filterIsInstance<TimelineItem.Lesson>().none { it.lesson.state == LessonState.NEXT })
    }

    @Test
    fun theLastLessonOfTheDayLeavesNoRestAndTheWindowBeforeItIsNotShown() {
        val state = content("13:40")

        assertEquals("Английский", state.hero!!.subject)
        assertNull(state.day)
        assertNull(state.free)
    }

    @Test
    fun whileTheHeroIsTodaysTomorrowIsARowThatOpensTheScheduleOnTomorrow() {
        val row = content("12:22").tomorrow!!

        assertEquals(
            UiText.Res(HomeStrings.today_tomorrow_row, listOf(UiText.Plural(CorePlurals.schedule_lesson_count, 2, listOf(2)))),
            row.title,
        )
        assertEquals(
            UiText.Joined(
                listOf(UiText.Res(HomeStrings.today_tomorrow_from, listOf("10:00")), UiText.Dynamic("Алгоритмы"), roomShortTitle("1506")),
                ", ",
            ),
            row.text,
        )
        assertEquals(EntryRoute(AppTab.SCHEDULE, request = TabRequest.ScheduleDay("2026-09-08")), row.target)
        assertNull(state(at("12:22"), listOf(LessonDay(monday, today, null))).tomorrow)
    }

    @Test
    fun beforeTheFirstLessonTheHeroIsTheFirstLessonAndAfterOneTheNextOne() {
        val morning = content("08:05").hero!!
        assertEquals(UiText.Res(HomeStrings.today_hero_first), morning.label)
        assertEquals(UiText.Res(HomeStrings.today_in, listOf(minutes(15))), morning.countdown)

        val gap = content("13:40").hero!!
        assertEquals(UiText.Res(HomeStrings.today_hero_next), gap.label)
        assertEquals(UiText.Res(HomeStrings.today_in, listOf(UiText.Res(CoreStrings.duration_hours_minutes, listOf(1, 40)))), gap.countdown)
        assertTrue(gap.online)
        assertEquals("https://example.org/meet", gap.videoUrl)
        assertNull(gap.room)
    }

    @Test
    fun aPlaceholderRoomMakesTheHeroOnlineWithoutARoomOrAnAddress() {
        val remote = dayLesson("10:00", "11:30", room = "дистант").copy(note = "Дистант")
        val hero = TodayPresenter.state(
            LocalDateTime(monday, LocalTime(9, 30)), listOf(LessonDay(monday, listOf(remote), null)), emptyList(), emptyList(),
            TodayRefresh.Done, refreshing = false, zone,
        ).let { (it as TodayUiState.Content).hero!! }

        assertTrue(hero.online)
        assertNull(hero.room)
        assertNull(hero.address)
        assertNull(hero.note)
    }

    @Test
    fun inTheEveningTomorrowLeadsWithItsFirstLessonAsNext() {
        val state = content("19:40")

        assertEquals(UiText.Res(HomeStrings.today_hero_tomorrow), state.hero!!.label)
        assertEquals(UiText.Res(HomeStrings.today_at, listOf("10:00")), state.hero!!.countdown)
        assertEquals(UiText.Res(HomeStrings.today_rest_tomorrow_title), state.day!!.title)
        assertEquals(UiText.Res(HomeStrings.today_rest_count, listOf(1, 2)), state.day!!.count)
        assertEquals(false, state.day!!.showNow)
        assertEquals(listOf("История"), subjects(state.day!!))
        assertNull(state.tomorrow)
    }

    @Test
    fun afterTheLastLessonWithAFreeTomorrowTheCardSaysThatLessonsAreOver() {
        val state = state(at("19:40"), listOf(LessonDay(monday, today, null)))

        assertNull(state.hero)
        assertNull(state.day)
        assertEquals(TodayFree(UiText.Res(HomeStrings.today_over_title), UiText.Res(HomeStrings.today_over_text)), state.free)
    }

    @Test
    fun aSportQueueLeftTodayStaysWithoutAHeroAndWithoutTheCard() {
        val lessons = listOf(dayLesson("10:00", "11:30"), dayLesson("18:00", "19:30", "Плавание", sport = SportMark.QUEUED))
        val state = state(at("15:00"), listOf(LessonDay(monday, lessons, null)))

        assertNull(state.hero)
        assertNull(state.free)
        assertEquals(listOf("Плавание"), subjects(state.day!!))
        assertNull(state.day!!.count)
    }

    @Test
    fun cancelledLessonsAndSportQueuesNeverLead() {
        val lessons = listOf(
            dayLesson("10:00", "11:30", "Отменённая", change = LessonChange(LocalDateTime(2026, 9, 6, 20, 0), cancelled = true)),
            dayLesson("11:40", "13:10", "Очередь", sport = SportMark.QUEUED),
            dayLesson("13:30", "15:00", "Настоящая"),
        )
        val state = state(at("09:00"), listOf(LessonDay(monday, lessons, null)))

        assertEquals("Настоящая", state.hero!!.subject)
        // Both are still shown, but none of them is a lesson to go to.
        assertEquals(listOf("Отменённая", "Очередь"), subjects(state.day!!))
        assertNull(state.day!!.count)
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
    fun withoutCacheTheFirstRefreshDecidesBetweenLoadingErrorAndNoLessons() {
        val pending = TodayPresenter.state(at("09:00"), emptyList(), emptyList(), emptyList(), TodayRefresh.Pending, false, zone)
        val failed = TodayPresenter.state(at("09:00"), emptyList(), emptyList(), emptyList(), TodayRefresh.Failed(AppError.Network), true, zone)
        val done = TodayPresenter.state(at("09:00"), emptyList(), emptyList(), emptyList(), TodayRefresh.Done, false, zone)

        assertIs<TodayUiState.Loading>(pending)
        assertEquals(TodayUiState.Failed(AppError.Network, retrying = true), failed)
        assertEquals(
            TodayUiState.Content(
                hero = null,
                day = null,
                todos = emptyList(),
                free = TodayFree(UiText.Res(HomeStrings.today_free_title), UiText.Res(HomeStrings.today_free_text)),
            ),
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

    private fun subjects(day: TodayDay) = day.items.filterIsInstance<TimelineItem.Lesson>().map { it.lesson.subject }

    private fun friend(isu: Int, name: String, birthday: Birthday?) =
        UserSummary(isu, name, pictureUrl = null, groups = emptyList(), sharing = UserSharing(sport = false, schedule = false), birthday = birthday)

    private fun minutes(count: Int) = UiText.Res(CoreStrings.duration_minutes, listOf(count))
}
