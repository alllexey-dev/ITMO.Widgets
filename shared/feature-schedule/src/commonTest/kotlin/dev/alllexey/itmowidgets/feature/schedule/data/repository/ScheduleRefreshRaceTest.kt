package dev.alllexey.itmowidgets.feature.schedule.data.repository

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.testing.FakeCustomServicesRepository
import dev.alllexey.itmowidgets.feature.schedule.data.local.ScheduleLocalDataSource
import dev.alllexey.itmowidgets.feature.schedule.data.local.ScheduleLocalDataSourceImpl
import dev.alllexey.itmowidgets.feature.schedule.data.remote.ScheduleRemoteDataSource
import dev.alllexey.itmowidgets.feature.schedule.domain.ScheduleRepository
import dev.alllexey.itmowidgets.feature.schedule.domain.model.DaySchedule
import dev.alllexey.itmowidgets.feature.schedule.domain.model.Lesson
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetTimelineSamples.day
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetTimelineSamples.lesson
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.fakeFileSystemOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import okio.IOException
import okio.Path.Companion.toPath

/** Complete overlapping network requests in a chosen order, with the real in-memory and gzip caches. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleRefreshRaceTest {
    private val clock = FakeClock(Instant.parse("2026-09-07T08:00:00Z"))
    private val files = fakeFileSystemOf(clock = clock)
    private val dispatcher = StandardTestDispatcher()
    private fun cache() = ScheduleLocalDataSourceImpl(
        clock, "/cache/schedule_cache".toPath(), AppDispatchers(dispatcher, dispatcher, dispatcher), files,
    )

    private val local = cache()
    private val replies = Channel<CompletableDeferred<List<DaySchedule>>>(Channel.UNLIMITED)
    private val remote = object : ScheduleRemoteDataSource {
        override suspend fun getSchedule(userIsu: Int?, start: LocalDate, end: LocalDate): List<DaySchedule> {
            val reply = CompletableDeferred<List<DaySchedule>>()
            replies.send(reply)
            return reply.await()
        }
    }
    private val implementation = ScheduleRepositoryImpl(local, remote, FakeCustomServicesRepository(enabled = true))
    private val repository: ScheduleRepository = implementation
    private val dates = (7..14).map { LocalDate(2026, 9, it) }
    private val lecture = lesson(1, "15:30", "17:00", "Физика", "Первый преподаватель").copy(teacherIsu = 300001)
    private val practice = lesson(2, "17:10", "18:40", "Физика", "Второй преподаватель").copy(
        subjectId = lecture.subjectId, typeId = Lesson.TypeId(3), type = "Практика", teacherIsu = 300002,
    )
    private val corrected = day(dates[3], lecture, practice)
    private val week = dates.map { day(it, practice) }.toMutableList().apply {
        this[3] = day(dates[3], lecture.copy(typeId = practice.typeId, type = practice.type), practice)
    }

    @AfterTest fun close() = files.checkNoOpenFiles()

    private class Request(val task: Deferred<AppResult<Unit>>, val reply: CompletableDeferred<List<DaySchedule>>) {
        suspend fun success(days: List<DaySchedule>) {
            reply.complete(days)
            assertEquals(AppResult.Success(Unit), task.await())
        }
    }

    private fun TestScope.start(first: Int, last: Int = first, user: Int? = null, repo: ScheduleRepository = repository): Request {
        val task = async { repo.refreshSchedule(user, dates[first], dates[last]) }
        runCurrent()
        return Request(task, checkNotNull(replies.tryReceive().getOrNull()) { "Another refresh blocked the request" })
    }

    private suspend fun assertWeek(expected: List<DaySchedule>, user: Int? = null) {
        assertEquals(expected, repository.peekScheduleForRange(user, dates.first(), dates.last()))
        assertEquals(expected, repository.observeScheduleForRange(user, dates.first(), dates.last()).first())
        assertEquals(expected, cache().observeRange(user, dates.first(), dates.last()).first())
    }

    @Test fun delayedWidgetWeekKeepsTheNewPhysicsLectureAndPublishesBothSidesTogether() = runTest(dispatcher) {
        val old = start(0, 7)
        start(3).success(listOf(corrected))
        val savedAt = local.peekTimestamp(null, dates[3])
        clock.advanceBy(1.hours)
        val snapshots = Channel<List<DaySchedule>>(Channel.UNLIMITED)
        val collector = launch {
            repository.observeScheduleForRange(null, dates.first(), dates.last()).collect { snapshots.send(it) }
        }
        try {
            assertEquals(listOf(corrected), snapshots.receive())
            old.success(week)
            val actual = snapshots.receive()
            assertEquals(listOf(1, 3), actual.single { it.date == dates[3] }.lessons.map { it.typeId.raw })
            val expected = week.map { if (it.date == dates[3]) corrected else it }
            assertEquals(expected, actual)
            runCurrent()
            assertTrue(snapshots.tryReceive().isFailure)
            assertWeek(expected)
            assertEquals(savedAt, local.peekTimestamp(null, dates[3]))
        } finally {
            collector.cancelAndJoin()
        }
    }

    @Test fun aNewerOmissionAndAnExplicitEmptyDayBothSupersedeTheOldAnswer() = runTest(dispatcher) {
        start(0, 7).success(week)
        val old = start(0, 7)
        val middle = start(2, 5)
        val empty = day(dates[4])
        start(4, 6).success(listOf(empty, week[6]))
        middle.success(listOf(week[2], week[4], week[5]))
        old.success(week)
        assertWeek(listOf(week[0], week[1], week[2], empty, week[6], week[7]))
        assertNull(local.get(null, dates[3]))
        assertNull(local.get(null, dates[5]))
    }

    @Test fun anOlderDayCannotRefillANewerEmptyRange() = runTest(dispatcher) {
        val old = start(3)
        start(0, 7).success(emptyList())
        old.success(listOf(corrected))
        assertWeek(emptyList())
    }

    @Test fun otherUsersAndDisjointDatesProceedIndependently() = runTest(dispatcher) {
        val first = start(0, 3)
        val friend = start(0, 7, user = 300003)
        start(4, 7).success(week.drop(4))
        friend.success(week)
        first.success(week.take(3) + corrected)
        assertWeek(week.take(3) + corrected + week.drop(4))
        assertWeek(week, user = 300003)
    }

    @Test fun failedAndCancelledRefreshesNeverReserveDatesOrAffectSubsequentLoads() = runTest(dispatcher) {
        val first = start(0, 7)
        repeat(40) {
            val failed = start(3)
            failed.reply.completeExceptionally(IOException("offline"))
            assertEquals(AppResult.Failure(AppError.Network), failed.task.await())
            start(3).task.cancelAndJoin()
        }
        first.success(week)
        assertWeek(week)
        repeat(40) { index ->
            val latest = corrected.copy(note = index.toString())
            start(3).success(listOf(latest))
            assertEquals(listOf(latest), repository.peekScheduleForRange(null, dates[3], dates[3]))
        }
        assertWeek(week.take(3) + corrected.copy(note = "39") + week.drop(4))
    }

    @Test fun rotationAndExplicitClearInvalidateOldRangesButNotTheNextAccount() = runTest(dispatcher) {
        for (clear in listOf<suspend () -> Unit>(repository::clearCaches, implementation::clearSessionData)) {
            val old = start(0, 7)
            val oldFriend = start(0, 7, user = 300003)
            clear()
            start(0, 7).success(listOf(corrected))
            start(0, 7, user = 300003).success(emptyList())
            for (request in listOf(old, oldFriend)) {
                request.reply.complete(week)
                assertIs<AppResult.Failure>(request.task.await())
            }
            assertWeek(listOf(corrected))
            assertWeek(emptyList(), user = 300003)
        }
    }

    @Test fun cancellationOnReturnFromDiskCannotLetAnOlderWeekUndoThePublishedDay() = runTest(dispatcher) {
        val resume = CompletableDeferred<Unit>()
        val holdReturn = object : ScheduleLocalDataSource by local {
            override suspend fun replaceRange(
                userIsu: Int?, start: LocalDate, end: LocalDate, schedules: List<DaySchedule>, excludedDates: Set<LocalDate>,
            ) {
                local.replaceRange(userIsu, start, end, schedules, excludedDates)
                // Cancellation arrives on the way back from the IO dispatcher, after the memory and disk updates.
                if (start == end) resume.await()
            }
        }
        val repo = ScheduleRepositoryImpl(holdReturn, remote, FakeCustomServicesRepository(enabled = true))
        val old = start(0, 7, repo = repo)
        val latest = start(3, repo = repo)
        latest.reply.complete(listOf(corrected))
        runCurrent()
        assertEquals(listOf(corrected), repo.peekScheduleForRange(null, dates[3], dates[3]))
        latest.task.cancel()
        resume.complete(Unit)
        latest.task.join()
        old.success(week)
        assertWeek(week.take(3) + corrected + week.drop(4))
    }

    @Test fun aPreviousAccountsLateDenialCannotEraseTheNewAccountsCacheForTheSameFriend() = runTest(dispatcher) {
        val friend = 300003
        val denial = start(3, user = friend)
        implementation.clearSessionData()
        start(0, 7, user = friend).success(week)
        denial.reply.completeExceptionally(BackendException.Forbidden(null))
        assertEquals(AppResult.Failure(AppError.Forbidden), denial.task.await())
        assertWeek(week, friend)
    }

    @Test fun aSecondInvalidatedDenialDoesNotClearTheReauthorisedFriendsDays() = runTest(dispatcher) {
        val friend = 300003
        val late = start(3, user = friend)
        val denial = start(2, user = friend)
        denial.reply.completeExceptionally(BackendException.Unauthorized())
        assertEquals(AppResult.Failure(AppError.Unauthorized), denial.task.await())
        start(0, 7, user = friend).success(week)
        late.reply.completeExceptionally(BackendException.NotFound(null))
        assertEquals(AppResult.Failure(AppError.NotFound), late.task.await())
        assertWeek(week, friend)
    }

    @Test fun evenALateDenialErasesTheFriendsDaysAndRejectsOtherOutstandingReads() = runTest(dispatcher) {
        val friend = 300003
        val denial = start(3, user = friend)
        val old = start(0, 7, user = friend)
        start(0, 7, user = friend).success(week)
        start(0, 7).success(week)
        denial.reply.completeExceptionally(BackendException.Forbidden(null))
        assertEquals(AppResult.Failure(AppError.Forbidden), denial.task.await())
        old.reply.complete(week)
        assertEquals(AppResult.Failure(AppError.Forbidden), old.task.await())
        assertEquals(emptyList(), repository.observeScheduleForRange(friend, dates.first(), dates.last()).first())
        assertWeek(emptyList(), friend)
        assertWeek(week)
        start(0, 7, user = friend).success(listOf(corrected))
        assertWeek(listOf(corrected), friend)
    }
}
