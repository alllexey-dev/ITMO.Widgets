package dev.alllexey.itmowidgets.feature.schedule.data.changes

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.storage.ScheduleCheckPreferences
import dev.alllexey.itmowidgets.core.testing.FakeSessionTokenStore
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.feature.schedule.data.MutableAcademicTime
import dev.alllexey.itmowidgets.core.testing.scheduleChange
import dev.alllexey.itmowidgets.core.work.CheckOutcome
import dev.alllexey.itmowidgets.feature.schedule.FakeScheduleChangesRepository
import dev.alllexey.itmowidgets.feature.schedule.RecordingScheduleChangeNotifier
import dev.alllexey.itmowidgets.feature.schedule.domain.changes.ScheduleChangesRepository
import dev.alllexey.itmowidgets.feature.schedule.domain.changes.ScheduleCheckResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleChangesCheckTest {

    private val tokens = FakeSessionTokenStore()
    private val settings = ScheduleCheckPreferences(InMemoryPreferencesDataStore())
    private val repository = FakeScheduleChangesRepository()
    private val notifier = RecordingScheduleChangeNotifier()
    private val time = MutableAcademicTime(LocalDateTime(2026, 9, 7, 12, 0))
    private val check = ScheduleChangesCheck(tokens, settings, repository, notifier, time)

    private fun slowDelivery(resume: CompletableDeferred<Unit>): ScheduleChangesCheck {
        val slow = object : ScheduleChangesRepository by repository {
            override suspend fun markNotified(ids: Set<String>) {
                resume.await()
                repository.markNotified(ids)
            }
        }
        return ScheduleChangesCheck(tokens, settings, slow, notifier, time)
    }

    @Test
    fun `cancelling the active check during acknowledgement does not repeat the digest`() = runTest {
        repository.changes.value = listOf(scheduleChange(id = "changed"))
        val resume = CompletableDeferred<Unit>()
        val shared = slowDelivery(resume)
        val first = async(start = CoroutineStart.UNDISPATCHED) { shared.run() }
        val periodic = async(start = CoroutineStart.UNDISPATCHED) { shared.run() }
        first.cancel()
        resume.complete(Unit)
        first.join()
        assertEquals(CheckOutcome.DONE, periodic.await())
        assertEquals(listOf("changed"), notifier.shown.map { it.first.id })
    }

    @Test
    fun `a second trigger waits until the first digest is acknowledged`() = runTest {
        repository.changes.value = listOf(scheduleChange(id = "changed"))
        val resume = CompletableDeferred<Unit>()
        val shared = slowDelivery(resume)
        val first = async(start = CoroutineStart.UNDISPATCHED) { shared.run() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { shared.run() }
        resume.complete(Unit)
        assertEquals(CheckOutcome.DONE, first.await())
        assertEquals(CheckOutcome.DONE, second.await())
        assertEquals(listOf("changed"), notifier.shown.map { it.first.id })
        assertEquals(2, repository.checks)
    }

    @Test
    fun `a waiting trigger rechecks the session and cancelling another waiter leaves the run intact`() = runTest {
        repository.changes.value = listOf(scheduleChange(id = "one"))
        val resume = CompletableDeferred<Unit>()
        val shared = slowDelivery(resume)
        val first = async(start = CoroutineStart.UNDISPATCHED) { shared.run() }
        val cancelled = async(start = CoroutineStart.UNDISPATCHED) { shared.run() }
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { shared.run() }
        cancelled.cancelAndJoin()
        tokens.signedIn = false
        resume.complete(Unit)
        assertEquals(CheckOutcome.DONE, first.await())
        assertEquals(CheckOutcome.SKIPPED, waiting.await())
        assertEquals(setOf("one"), repository.notified)
        assertEquals(1, notifier.shown.size)
        assertEquals(1, repository.checks)
    }

    @Test
    fun `no session or a switched off check asks nothing and shows nothing`() = runTest {
        repository.changes.value = listOf(scheduleChange(id = "1"))
        tokens.signedIn = false
        assertEquals(CheckOutcome.SKIPPED, check.run())

        tokens.signedIn = true
        settings.setScheduleChangesEnabled(false)
        assertEquals(CheckOutcome.SKIPPED, check.run())

        assertEquals(0, repository.checks)
        assertTrue(notifier.shown.isEmpty())
        assertTrue(repository.notified.isEmpty())
    }

    @Test
    fun `a successful check at noon shows one digest and marks both changes delivered`() = runTest {
        repository.checkResult = AppResult.Success(ScheduleCheckResult.Compared(2))
        repository.changes.value = listOf(scheduleChange(id = "1"), scheduleChange(id = "2", subject = "Физика"))

        assertEquals(CheckOutcome.DONE, check.run())

        assertEquals(1, repository.checks)
        assertEquals(2, notifier.shown.single().unread)
        assertEquals(setOf("1", "2"), repository.notified)
    }

    @Test
    fun `changes found in the quiet hours wait for the first run after six`() = runTest {
        time.current = LocalDateTime(2026, 9, 7, 3, 0)
        repository.changes.value = listOf(scheduleChange(id = "night"))

        assertEquals(CheckOutcome.DONE, check.run())
        assertTrue(notifier.shown.isEmpty())
        assertTrue(repository.notified.isEmpty())

        time.current = LocalDateTime(2026, 9, 7, 6, 5)
        assertEquals(CheckOutcome.DONE, check.run())
        assertEquals("night", notifier.shown.single().first.id)
        assertEquals(setOf("night"), repository.notified)
    }

    @Test
    fun `a network failure still delivers what waits and asks for a retry`() = runTest {
        time.current = LocalDateTime(2026, 9, 7, 6, 5)
        repository.changes.value = listOf(scheduleChange(id = "night"))
        repository.checkResult = AppResult.Failure(AppError.Network)

        assertEquals(CheckOutcome.RETRY, check.run())

        assertEquals("night", notifier.shown.single().first.id)
        assertEquals(setOf("night"), repository.notified)
    }

    @Test
    fun `an unauthorized answer is final and nothing to deliver shows nothing`() = runTest {
        repository.checkResult = AppResult.Failure(AppError.Unauthorized)
        repository.changes.value = listOf(scheduleChange(id = "read", read = true), scheduleChange(id = "sent", notified = true))

        assertEquals(CheckOutcome.DONE, check.run())

        assertEquals(1, repository.checks)
        assertTrue(notifier.shown.isEmpty())
        assertTrue(repository.notified.isEmpty())
    }
}
