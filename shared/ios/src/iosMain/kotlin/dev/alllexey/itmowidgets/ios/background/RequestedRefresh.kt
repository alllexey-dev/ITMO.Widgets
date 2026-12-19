package dev.alllexey.itmowidgets.ios.background

import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.notification.FcmDeliveryGuard
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.core.work.CheckOutcome
import dev.alllexey.itmowidgets.core.work.RefreshStep
import dev.alllexey.itmowidgets.core.work.RefreshStepKeys
import dev.alllexey.itmowidgets.core.work.outcomeOf
import dev.alllexey.itmowidgets.feature.qr.domain.QrCodeRepository
import dev.alllexey.itmowidgets.feature.qr.widget.QrPassSnapshotWriter
import dev.alllexey.itmowidgets.feature.recordbook.data.marks.MarksRefresh
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkSource
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.Koin

/** Resolved only for an explicit request. No second scheduler, queues or long-lived observers. */
internal class RequestedRefresh(
    val session: StateFlow<SessionState>,
    val allowed: suspend () -> Boolean,
    val marks: suspend (Set<MarkSource>) -> CheckOutcome,
    val pass: suspend () -> CheckOutcome,
) {
    /** Use the bound order and existing switches, never the ordinary all-sources or hourly pass action. */
    fun select(
        steps: List<RefreshStep>,
        schedule: Boolean,
        markSources: Set<MarkSource>,
        qr: Boolean,
    ): List<RefreshStep> = steps.mapNotNull { step ->
        when (step.key) {
            RefreshStepKeys.WIDGET_SNAPSHOTS,
            RefreshStepKeys.SCHEDULE_CHANGES,
            RefreshStepKeys.CALENDAR_SYNC -> step.takeIf { schedule }
            RefreshStepKeys.MARKS -> if (markSources.isEmpty()) null else {
                RefreshStep(step.key, step.period) { marks(markSources) }
            }
            RefreshStepKeys.QR_PASS -> if (qr) RefreshStep(step.key, step.period, pass) else null
            else -> null
        }
    }
}

internal fun Koin.requestedRefresh(recipientIsu: Int): RequestedRefresh {
    val session = get<SessionRepository>().state
    val demo = get<DemoMode>()
    val tokens = get<SessionTokenStore>()
    val owner = get<CurrentUserProvider>()
    val gate = get<BackendGate>()
    suspend fun allowed(): Boolean {
        if (demo.isActive() || !tokens.hasRefreshToken()) return false
        val current = owner.getCurrentUser()?.isu
        val state = session.value as? SessionState.SignedIn ?: return false
        return FcmDeliveryGuard.canDeliver(
            recipientIsu, current,
            signedIn = !state.demo && state.user?.isu == current,
            enabled = gate.mayCallBackend(),
        )
    }
    return RequestedRefresh(
        session = session,
        allowed = ::allowed,
        marks = { sources -> get<MarksRefresh>().run(sources) },
        pass = {
            // A changed pass may still be fresh locally. Update the cache even without a widget.
            when (val result = get<QrCodeRepository>().refreshQrHex(force = true)) {
                is AppResult.Failure -> outcomeOf(listOf(result.error))
                is AppResult.Success -> {
                    currentCoroutineContext().ensureActive()
                    if (allowed()) get<QrPassSnapshotWriter>().publish()
                    CheckOutcome.DONE
                }
            }
        },
    )
}
