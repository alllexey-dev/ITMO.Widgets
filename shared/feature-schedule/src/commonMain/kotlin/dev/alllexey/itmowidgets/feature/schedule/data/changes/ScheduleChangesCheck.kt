package dev.alllexey.itmowidgets.feature.schedule.data.changes

import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.core.storage.ScheduleCheckPreferences
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.core.work.CheckOutcome
import dev.alllexey.itmowidgets.core.work.outcomeOf
import dev.alllexey.itmowidgets.feature.schedule.domain.changes.DigestDecision
import dev.alllexey.itmowidgets.feature.schedule.domain.changes.ScheduleChangeDigest
import dev.alllexey.itmowidgets.feature.schedule.domain.changes.ScheduleChangeDigests
import dev.alllexey.itmowidgets.feature.schedule.domain.changes.ScheduleChangeNotifier
import dev.alllexey.itmowidgets.feature.schedule.domain.changes.ScheduleChangesRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One background run: check the own schedule, then deliver what waits, even when the check failed. */
class ScheduleChangesCheck(
    private val sessionTokens: SessionTokenStore,
    private val scheduleChecks: ScheduleCheckPreferences,
    private val repository: ScheduleChangesRepository,
    private val notifier: ScheduleChangeNotifier,
    private val timeProvider: AcademicTimeProvider
) {
    private val runs = Mutex()

    suspend fun run(): CheckOutcome = runAndSchedule {}

    // The repository serializes comparisons only. Keep the pending digest,
    // acknowledgement and iOS morning schedule in the same run as the check.
    internal suspend fun runAndSchedule(scheduleMorning: suspend () -> Unit): CheckOutcome = runs.withLock {
        if (!sessionTokens.hasRefreshToken() || !scheduleChecks.getScheduleChangesEnabled()) return@withLock CheckOutcome.SKIPPED
        val result = repository.check()
        // Changes found in the quiet hours wait here for the first run after them, whatever the network does then.
        deliver()
        scheduleMorning()
        outcomeOf(listOfNotNull((result as? AppResult.Failure)?.error))
    }

    private suspend fun deliver() {
        val decision = ScheduleChangeDigests.decide(repository.observeChanges().first(), timeProvider.localNow())
        decision.deliver(repository, notifier::show)
    }
}

/** A cancelled check can stop until the handoff. Once shown, acknowledge before another run sees the digest. */
internal suspend fun DigestDecision.deliver(repository: ScheduleChangesRepository, send: suspend (ScheduleChangeDigest) -> Unit) {
    val notification = digest
    if (notification == null) {
        // Changes to lessons already over are handled without attempting a notification.
        if (handled.isNotEmpty()) repository.markNotified(handled)
        return
    }
    currentCoroutineContext().ensureActive()
    send(notification)
    withContext(NonCancellable) { repository.markNotified(handled) }
    currentCoroutineContext().ensureActive()
}
