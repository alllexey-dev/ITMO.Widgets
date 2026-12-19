package dev.alllexey.itmowidgets.feature.recordbook.data.marks

import dev.alllexey.itmowidgets.core.recordbook.BarsLoginPrompt
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.core.storage.MarkSourcePreferences
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.core.work.CheckOutcome
import dev.alllexey.itmowidgets.core.work.outcomeOf
import dev.alllexey.itmowidgets.feature.recordbook.domain.BarsPreferenceRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.BarsCheck
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkDigest
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkDigestDecision
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkDigests
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkSource
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkSubjectTarget
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkTrackingRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarksNotifier
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One background run: check the switched-on sources, then deliver what waits, even when a check failed. */
class MarksCheck(
    private val sessionTokens: SessionTokenStore,
    private val markSources: MarkSourcePreferences,
    private val repository: MarkTrackingRepository,
    private val notifier: MarksNotifier,
    private val barsPreference: BarsPreferenceRepository,
    private val timeProvider: AcademicTimeProvider
) {
    private val runs = Mutex()

    suspend fun run(): CheckOutcome = run(MarkSource.entries.toSet())

    /** Limit reads to requested sources still switched on. Delivery always covers the shared pending digest. */
    suspend fun run(sources: Set<MarkSource>): CheckOutcome = runAndSchedule(sources) {}

    // One lock from the session check through markNotified, including iOS scheduling in quiet hours.
    internal suspend fun runAndSchedule(sources: Set<MarkSource>, scheduleMorning: suspend () -> Unit): CheckOutcome =
        runs.withLock {
            val outcome = check(sources)
            if (outcome != CheckOutcome.SKIPPED) scheduleMorning()
            outcome
        }

    private suspend fun check(sources: Set<MarkSource>): CheckOutcome {
        if (sources.isEmpty() || !sessionTokens.hasRefreshToken()) return CheckOutcome.SKIPPED
        val errors = mutableListOf<AppError>()
        val myItmo = MarkSource.MY_ITMO in sources && markSources.getMyItmoMarksEnabled()
        if (myItmo) (repository.checkMyItmo() as? AppResult.Failure)?.let { errors += it.error }
        val bars = MarkSource.BARS in sources && markSources.getBarsMarksEnabled() == true
        if (bars) {
            when (val result = repository.checkBars()) {
                // A network failure is retried and never prompts: only ITMO.ID's answer or missing cookies end a session.
                is BarsCheck.Failed -> errors += result.error
                BarsCheck.SessionEnded -> markSources.advanceBarsLoginPrompt(BarsLoginPrompt.NONE, BarsLoginPrompt.PENDING)
                is BarsCheck.Done, BarsCheck.NoSession -> Unit
            }
        }
        val sheets = MarkSource.SHEETS in sources && markSources.getSheetMarksEnabled()
        if (sheets) errors += repository.checkSheets().errors
        if (!myItmo && !bars && !sheets) return CheckOutcome.SKIPPED
        // Marks found in the quiet hours wait here for the first run after them, whatever the network does then.
        deliver()
        return outcomeOf(errors)
    }

    private suspend fun deliver() {
        val decision = MarkDigests.decide(
            repository.observeNews().first(),
            markSources.getBarsLoginPrompt(),
            timeProvider.localNow()
        )
        decision.deliver(repository, markSources, barsPreference, notifier::showDigest, notifier::showBarsPrompt)
    }
}

/** Day and iOS morning delivery share the same cancellation boundary. Only finish the local write for a
 * notification already handed off, not the next prompt or the work needed to build it. */
internal suspend fun MarkDigestDecision.deliver(
    repository: MarkTrackingRepository,
    markSources: MarkSourcePreferences,
    barsPreference: BarsPreferenceRepository,
    sendDigest: suspend (MarkDigest, MarkSubjectTarget?) -> Unit,
    sendPrompt: suspend () -> Unit,
) {
    digest?.let { digest ->
        val target = digest.single?.let { repository.target(it, barsPreference.isEnabled()) }
        currentCoroutineContext().ensureActive()
        sendDigest(digest, target)
        // Even without permission the attempt counts; the bell and the subject dots remain.
        withContext(NonCancellable) { repository.markNotified(handled) }
        currentCoroutineContext().ensureActive()
    }
    if (showPrompt && markSources.getBarsLoginPrompt() == BarsLoginPrompt.PENDING) {
        currentCoroutineContext().ensureActive()
        sendPrompt()
        withContext(NonCancellable) {
            markSources.advanceBarsLoginPrompt(BarsLoginPrompt.PENDING, BarsLoginPrompt.SHOWN)
        }
        currentCoroutineContext().ensureActive()
    }
}
