package dev.alllexey.itmowidgets.feature.home.presentation

import dev.alllexey.itmowidgets.core.lesson.LessonDay
import dev.alllexey.itmowidgets.core.lesson.TimelineItem
import dev.alllexey.itmowidgets.core.model.Birthday
import dev.alllexey.itmowidgets.core.model.RelationshipState
import dev.alllexey.itmowidgets.core.model.UserProfile
import dev.alllexey.itmowidgets.core.model.UserSharing
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.LoadState
import dev.alllexey.itmowidgets.core.testing.FakeAppForeground
import dev.alllexey.itmowidgets.core.testing.FakeSocialRepository
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.today.TodayTodo
import dev.alllexey.itmowidgets.core.today.TodayTodoSource
import dev.alllexey.itmowidgets.feature.home.FakeDayLessonsGateway
import dev.alllexey.itmowidgets.feature.home.dayLesson
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

class TodayViewModelTest {

    private val main = TestMainDispatcher()
    private val monday = LocalDate(2026, 9, 7)
    private val time = FixedAcademicTime(LocalDateTime(monday, LocalTime(12, 22)))

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun theFirstShowRefreshesTodayAndTomorrowOnce() = runTest(main.dispatcher) {
        val gateway = FakeDayLessonsGateway(LessonDay(monday, listOf(dayLesson("11:40", "13:10")), null))
        val vm = TodayViewModel(gateway, emptyList(), FakeSocialRepository(), time, FakeAppForeground())

        vm.ensureDataLoaded()
        vm.ensureDataLoaded()
        val state = vm.uiState.first { it is TodayUiState.Content && it.day != null } as TodayUiState.Content

        assertEquals(listOf(monday to LocalDate(2026, 9, 8)), gateway.refreshes)
        assertEquals("Физика", state.firstLesson().subject)
    }

    @Test
    fun aFailedFirstRefreshWithoutCacheShowsTheErrorAndARetryLoads() = runTest(main.dispatcher) {
        val gateway = FakeDayLessonsGateway()
        gateway.result = AppResult.Failure(AppError.Network)
        val vm = TodayViewModel(gateway, emptyList(), FakeSocialRepository(), time, FakeAppForeground())

        vm.ensureDataLoaded()
        assertIs<TodayUiState.Failed>(vm.uiState.first { it is TodayUiState.Failed })

        gateway.result = AppResult.Success(Unit)
        gateway.days.value = listOf(LessonDay(monday, listOf(dayLesson("15:20", "16:50")), null))
        vm.refresh(RefreshMode.Force)

        val content = vm.uiState.first { it is TodayUiState.Content } as TodayUiState.Content
        assertEquals(2, gateway.refreshes.size)
        assertEquals("15:20", content.firstLesson().start)
    }

    @Test
    fun everyTodoSourceAddsItsThingsToDo() = runTest(main.dispatcher) {
        val todo = TodayTodo("bars", AppIcon.LOGIN, UiText.Dynamic("t"), UiText.Dynamic("r"), UiText.Dynamic("a"), EntryRoute(AppTab.HOME))
        val gateway = FakeDayLessonsGateway(LessonDay(monday, emptyList(), null))
        val vm = TodayViewModel(gateway, listOf(TodayTodoSource { flowOf(listOf(todo)) }), FakeSocialRepository(), time, FakeAppForeground())

        vm.ensureDataLoaded()
        val state = vm.uiState.first { it is TodayUiState.Content && it.todos.isNotEmpty() } as TodayUiState.Content

        assertEquals(listOf(todo), state.todos)
    }

    @Test
    fun theFriendsTheAppHasGiveTheBirthdays() = runTest(main.dispatcher) {
        val gateway = FakeDayLessonsGateway(LessonDay(monday, emptyList(), null))
        val social = FakeSocialRepository()
        val vm = TodayViewModel(gateway, emptyList(), social, time, FakeAppForeground())
        vm.ensureDataLoaded()
        assertEquals(emptyList(), (vm.uiState.first { it is TodayUiState.Content } as TodayUiState.Content).birthdays)

        val user = UserSummary(7, "Каримов Тимур", null, emptyList(), UserSharing(sport = false, schedule = false), birthday = Birthday(9, 7))
        social.friends.value = LoadState.Content(listOf(UserProfile(user, RelationshipState.FRIENDS)))
        val state = vm.uiState.first { it is TodayUiState.Content && it.birthdays.isNotEmpty() } as TodayUiState.Content

        assertEquals(listOf(7), state.birthdays.map { it.isu })
        assertEquals(0, social.refreshes)
    }

    @Test
    fun onlyAReturnToTheForegroundRefreshesAndOnlyDataOlderThanFiveMinutes() = runTest(main.dispatcher) {
        val gateway = FakeDayLessonsGateway(LessonDay(monday, emptyList(), null))
        val clock = FixedAcademicTime(LocalDateTime(monday, LocalTime(12, 22)))
        val foreground = FakeAppForeground()
        val vm = TodayViewModel(gateway, emptyList(), FakeSocialRepository(), clock, foreground)
        vm.ensureDataLoaded()
        advanceUntilIdle()

        clock.at = LocalDateTime(monday, LocalTime(12, 26))
        foreground.comeBack()
        advanceUntilIdle()
        assertEquals(1, gateway.refreshes.size)

        clock.at = LocalDateTime(monday, LocalTime(12, 27))
        foreground.comeBack()
        advanceUntilIdle()
        assertEquals(2, gateway.refreshes.size)
    }

    private fun TodayUiState.Content.firstLesson() = day!!.items.filterIsInstance<TimelineItem.Lesson>().first().lesson
}
