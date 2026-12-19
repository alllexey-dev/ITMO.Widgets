package dev.alllexey.itmowidgets.feature.schedule.presentation.feed

import dev.alllexey.itmowidgets.core.lesson.LessonChange
import dev.alllexey.itmowidgets.core.lesson.LessonDay
import dev.alllexey.itmowidgets.core.lesson.LessonState
import dev.alllexey.itmowidgets.core.lesson.SportMark
import dev.alllexey.itmowidgets.core.lesson.TimelineItem
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.schedule.feedLesson
import dev.alllexey.itmowidgets.shared.feature.schedule.ScheduleStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

class ScheduleFeedPresenterTest {

    private val monday = LocalDate(2026, 9, 7)
    private val window = LocalDate(2026, 8, 31)..LocalDate(2026, 9, 27)
    private val now = LocalDateTime(monday, LocalTime(12, 22))
    private fun day(offset: Int) = monday.plus(offset, DateTimeUnit.DAY)

    private fun input(
        days: List<LessonDay>,
        known: Set<LocalDate> = (0..6).map(::day).toSet(),
        visible: LocalDate = monday,
        owner: FeedOwner = FeedOwner.Own,
        loading: Boolean = false,
        error: AppError? = null,
        denied: AppError? = null,
    ) = FeedInput(now, owner, window, days, known, visible, loading, error, denied, refreshing = false, jump = null)

    private fun rows(state: ScheduleFeedUiState) = (state.body as ScheduleFeedBody.Days).rows

    @Test
    fun aDayWithLessonsIsAStickyHeaderOverTheSharedTimeline() {
        val today = LessonDay(monday, listOf(feedLesson("11:40", "13:10"), feedLesson("15:20", "16:50")), null, week = 2)

        val rows = rows(ScheduleFeedPresenter.state(input(listOf(today))))

        val label = rows.first() as FeedRow.WeekLabel
        assertEquals(UiText.Res(ScheduleStrings.schedule_week, listOf(2)), label.text)
        val header = rows[1] as FeedRow.DayHeader
        assertEquals("Понедельник, 7 сентября", header.title)
        assertTrue(header.today)
        val lessons = rows[2] as FeedRow.Lessons
        assertTrue(lessons.showNow)
        val states = lessons.items.filterIsInstance<TimelineItem.Lesson>().map { it.lesson.state }
        assertEquals(listOf(LessonState.NOW, LessonState.NEXT), states)
    }

    @Test
    fun onlyDayHeadersBeforeTheAcademicTodayArePastEvenWhenOneIsSelected() {
        val days = (1..3).map { LessonDay(day(it), listOf(feedLesson("10:00", "11:30")), null) }

        val state = ScheduleFeedPresenter.state(input(days, visible = day(1)).copy(now = LocalDateTime(day(2), LocalTime(12, 22))))

        val headers = rows(state).filterIsInstance<FeedRow.DayHeader>()
        assertEquals(listOf(true, false, false), headers.map { it.past })
        assertEquals(listOf(false, true, false), headers.map { it.today })
    }

    @Test
    fun aDayHeaderBecomesPastAtAcademicMidnightNotAfterItsLastLesson() {
        val days = listOf(LessonDay(monday, listOf(feedLesson("10:00", "11:30")), null))

        val before = ScheduleFeedPresenter.state(input(days).copy(now = LocalDateTime(monday, LocalTime(23, 59))))
        val after = ScheduleFeedPresenter.state(input(days).copy(now = LocalDateTime(day(1), LocalTime(0, 0))))

        assertFalse(rows(before).filterIsInstance<FeedRow.DayHeader>().single().past)
        assertTrue(rows(after).filterIsInstance<FeedRow.DayHeader>().single().past)
    }

    @Test
    fun aFreeWeekdayIsOneShortRowAndAFreeWeekendOneRow() {
        val rows = rows(ScheduleFeedPresenter.state(input(listOf(LessonDay(monday, listOf(feedLesson("10:00", "11:30")), null)))))

        val free = rows.filterIsInstance<FeedRow.NoLessons>()
        assertEquals((1..4).map(::day), free.map { it.date })
        assertEquals(UiText.Res(ScheduleStrings.schedule_day_free, listOf("Вт, 8 сентября")), free.first().text)
        val weekend = rows.filterIsInstance<FeedRow.Weekend>().single()
        assertEquals(day(5), weekend.date)
        assertEquals(UiText.Res(ScheduleStrings.schedule_weekend, listOf("12–13 сентября")), weekend.text)
    }

    @Test
    fun aDayNoRefreshAnsweredForIsLeftOutUntilItIsKnown() {
        val rows = rows(ScheduleFeedPresenter.state(input(emptyList(), known = setOf(monday))))

        assertEquals(listOf(monday), rows.map { it.date })
    }

    @Test
    fun termWeeksCorrectOnlyTheKnownShiftInBothHeadings() {
        fun check(date: String, reported: Int, expected: Int) {
            val visible = LocalDate.parse(date)
            val days = listOf(LessonDay(visible, emptyList(), null, week = reported))
            val state = ScheduleFeedPresenter.state(input(days, emptySet(), visible).copy(window = visible..visible))
            val week = UiText.Res(ScheduleStrings.schedule_week, listOf(expected))
            assertEquals(week, state.subtitle, date)
            assertEquals(week, rows(state).filterIsInstance<FeedRow.WeekLabel>().single().text, date)
        }
        check("2025-09-01", 2, 1)
        check("2026-02-05", 2, 1)
        check("2026-09-02", 2, 1)
        check("2026-11-03", 11, 10)
        check("2026-12-17", 17, 16)
        check("2026-12-17", 16, 16)
        check("2026-12-17", 7, 7)
        check("2027-09-01", 2, 2)
    }

    @Test
    fun aHolidayAcrossNewYearIsOneRangeAndItsSportBookingRemainsReachable() {
        val start = LocalDate(2026, 12, 31)
        val sport = LocalDate(2027, 1, 2)
        val end = LocalDate(2027, 1, 8)
        val known = (0..8).map { start.plus(it, DateTimeUnit.DAY) }.toSet()
        val days = listOf(LessonDay(sport, listOf(feedLesson("17:00", "18:30").copy(typeId = 11, sport = SportMark.BOOKED)), null))
        val state = ScheduleFeedPresenter.state(input(days, known, sport).copy(window = start..end))
        val body = assertIs<ScheduleFeedBody.Days>(state.body)
        val holiday = body.rows.filterIsInstance<FeedRow.TimeOff>().single()

        assertEquals(start..end, holiday.dates)
        assertEquals(UiText.Res(ScheduleStrings.schedule_holiday_new_year), holiday.title)
        assertFalse(holiday.vacation)
        assertEquals(holiday, body.rows[body.indexOf(end)])
        assertEquals(sport, assertIs<FeedRow.DayHeader>(body.rows[body.indexOf(sport)]).date)
        assertEquals(sport, body.rows.filterIsInstance<FeedRow.Lessons>().single().date)
        assertTrue(body.rows.none { it is FeedRow.NoLessons || it is FeedRow.Weekend })
    }

    @Test
    fun vacationsCoverOnlyKnownDatesAndNeverAssumeAnotherPersonsStudyCalendar() {
        val start = LocalDate(2027, 1, 29)
        val end = LocalDate(2027, 2, 3)
        val dates = (0..5).map { start.plus(it, DateTimeUnit.DAY) }.toSet()
        val data = input(emptyList(), dates, start).copy(window = start..end)
        val vacation = assertIs<FeedRow.TimeOff>(rows(ScheduleFeedPresenter.state(data)).single())

        assertTrue(vacation.vacation)
        assertEquals(start..end, vacation.dates)
        assertEquals(UiText.Res(ScheduleStrings.schedule_break_winter), vacation.title)
        val hole = start.plus(2, DateTimeUnit.DAY)
        val partial = rows(ScheduleFeedPresenter.state(data.copy(known = dates - hole)))
        assertTrue(partial.none { hole in it.dates })
        assertTrue(partial.any { end in it.dates })
        val teacher = FeedOwner.Other(SelectedUser(300002, "Иванов", null))
        assertTrue(rows(ScheduleFeedPresenter.state(data.copy(owner = teacher))).none { it is FeedRow.TimeOff })
    }

    @Test
    fun aHolidayOnSundayIsNotSwallowedByTheWeekend() {
        val sat = LocalDate(2027, 5, 8)
        val sun = LocalDate(2027, 5, 9)
        val mon = LocalDate(2027, 5, 10)
        val state = ScheduleFeedPresenter.state(input(emptyList(), setOf(sat, sun, mon), sat).copy(window = sat..mon))
        val rows = rows(state)

        assertEquals(sat, assertIs<FeedRow.NoLessons>(rows.first()).date)
        val holiday = assertIs<FeedRow.TimeOff>(rows.last())
        assertEquals(sun..mon, holiday.dates)
        assertEquals(UiText.Res(ScheduleStrings.schedule_holiday_victory), holiday.title)
    }

    @Test
    fun theStripListsTypesInStartOrderForLessonsThatTakePlaceAndMarksAChange() {
        val lecture = feedLesson("08:20", "09:50").copy(typeId = 1)
        val practice = feedLesson("10:00", "11:30").copy(typeId = 3, change = LessonChange(now, previousRoom = "1506"))
        val cancelled = feedLesson("11:40", "13:10").copy(typeId = 1, change = LessonChange(now, cancelled = true))
        val lab = feedLesson("15:20", "16:50").copy(typeId = 2)
        val queued = feedLesson("15:20", "16:50").copy(typeId = 11, sport = SportMark.QUEUED)
        val booked = feedLesson("17:00", "18:30").copy(typeId = 11, sport = SportMark.BOOKED)
        val lessons = listOf(booked, cancelled, practice, lab, queued, lecture)
        val state = ScheduleFeedPresenter.state(input(listOf(LessonDay(day(2), lessons, null))))

        val wednesday = state.weeks[state.selectedWeek].days[2]
        assertEquals(listOf(StripDot(1, false), StripDot(3, true), StripDot(2, false), StripDot(11, false)), wednesday.dots)
        assertEquals("ср", wednesday.weekday)
    }

    @Test
    fun changesWithoutAVisibleLessonKeepTheDayWarning() {
        val regular = feedLesson("08:20", "09:50").copy(typeId = 1)
        val changed = feedLesson("10:00", "11:30").copy(change = LessonChange(now, previousRoom = "1506"))
        val cancelled = changed.copy(change = LessonChange(now, cancelled = true))
        val days = listOf(
            LessonDay(day(0), listOf(cancelled), null),
            LessonDay(day(1), List(5) { regular } + changed, null),
            LessonDay(day(2), listOf(regular, regular, cancelled), null),
        )
        val state = ScheduleFeedPresenter.state(input(days))
        val strip = state.weeks[state.selectedWeek].days
        val warning = StripDot(null, true)
        assertEquals(listOf(warning), strip[0].dots)
        assertEquals(List(4) { StripDot(1, false) } + warning, strip[1].dots)
        assertEquals(listOf(StripDot(1, false), warning), strip[2].dots)
        assertTrue(strip[3].dots.isEmpty())
    }

    @Test
    fun theHeaderNamesTheVisibleMonthAndTodayShowsOffTheCurrentWeek() {
        val onWeek = ScheduleFeedPresenter.state(input(emptyList()))
        assertEquals(UiText.Dynamic("Сентябрь"), onWeek.title)
        assertFalse(onWeek.offWeek)
        assertTrue(onWeek.monthMenu)

        val nextWeek = ScheduleFeedPresenter.state(input(emptyList(), visible = day(7)))
        assertTrue(nextWeek.offWeek)
        assertEquals(2, nextWeek.selectedWeek)
    }

    @Test
    fun aFriendsFeedNamesThemAndOffersNoMonthMenu() {
        val friend = SelectedUser(300002, "Егорова Полина", null, "M3204")

        val state = ScheduleFeedPresenter.state(input(emptyList(), owner = FeedOwner.Friend(friend)))

        assertEquals(UiText.Dynamic("Егорова Полина, M3204"), state.subtitle)
        assertFalse(state.monthMenu)
        assertEquals(friend, state.friend)
        assertTrue(state.canPickFriend)
    }

    @Test
    fun withoutContentTheFeedLoadsFailsOrIsDenied() {
        assertIs<ScheduleFeedBody.Loading>(ScheduleFeedPresenter.state(input(emptyList(), known = emptySet(), loading = true)).body)
        assertEquals(
            ScheduleFeedBody.Failed(AppError.Network),
            ScheduleFeedPresenter.state(input(emptyList(), known = emptySet(), error = AppError.Network)).body,
        )
        val denied = input(listOf(LessonDay(monday, listOf(feedLesson("10:00", "11:30")), null)), denied = AppError.Forbidden)
        assertEquals(ScheduleFeedBody.Failed(AppError.Forbidden), ScheduleFeedPresenter.state(denied).body)
    }

    @Test
    fun aJumpFindsTheRowOfItsDayOrTheNextOne() {
        val rows = ScheduleFeedPresenter.state(input(listOf(LessonDay(day(2), listOf(feedLesson("10:00", "11:30")), null)))).body
            as ScheduleFeedBody.Days

        assertEquals(rows.rows.indexOfFirst { it is FeedRow.DayHeader }, rows.indexOf(day(2)))
        assertEquals(rows.rows.indexOfFirst { it is FeedRow.Weekend }, rows.indexOf(day(6)))
        assertNull(rows.rows.firstOrNull { it.date == day(30) })
    }
}
