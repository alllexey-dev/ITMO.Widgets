package dev.alllexey.itmowidgets.feature.recordbook.data.sheets

import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RemoteSheets
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetProjection
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncAction
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncKey
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetWorkbook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.merge

/** A missing answer leaves the local file alone. A conflict calls for a new read, not a second PUT. */
internal sealed interface SheetSyncReply {
    class Snapshot(val sheets: RemoteSheets) : SheetSyncReply
    data object Conflict : SheetSyncReply
}

internal fun interface SheetSyncExchange {
    suspend fun exchange(step: SheetSyncStep): SheetSyncReply?
}

internal interface SheetSyncInputs {
    suspend fun scope(key: SheetSyncKey): ResourceScope?
    suspend fun workbook(choice: SheetProjection): SheetWorkbook?
}

/**
 * One collector for the signed-in session. [SheetSyncStep] is local bookkeeping, never a request body.
 * The adapter sends only a verified projection or a confirmed key and its condition.
 */
internal class SheetConnectionSync(
    private val scores: SheetScoresRepositoryImpl,
    private val backend: BackendGate,
    private val demo: DemoMode,
    private val sessions: StateFlow<SessionState>,
    private val tokens: SessionTokenStore,
    private val exchange: SheetSyncExchange,
    private val inputs: (suspend () -> Boolean) -> SheetSyncInputs,
) {
    /** [refresh] is for reconnect, foreground and changes to the paired devices. Never start a timer. */
    suspend fun run(refresh: Flow<Unit>) {
        sessions.collectLatest { session ->
            if (session !is SessionState.SignedIn || session.demo) return@collectLatest
            val owner = session.user?.isu ?: return@collectLatest
            combine(demo.observeActive(), backend.observeConnected()) { simulated, connected -> !simulated && connected }
                .distinctUntilChanged().collectLatest { enabled ->
                    if (enabled) merge(scores.syncRequests, refresh).conflate().collect {
                        // Never cancel an in-flight write on another wake. A session or opt-out does cancel it.
                        attempt { synchronize(owner) }
                    }
                }
        }
    }

    private suspend fun synchronize(owner: Int) {
        val session = sessions.value as? SessionState.SignedIn ?: return
        if (session.demo || session.user?.isu != owner) return
        suspend fun active(): Boolean {
            currentCoroutineContext().ensureActive()
            return !demo.isActive() && backend.mayCallBackend() && tokens.hasRefreshToken() && sessions.value === session
        }
        if (!active()) return
        var step = scores.beginSync(owner) ?: return
        suspend fun allowed() = step.owner == owner && active() && scores.accepts(step) && sessions.value === session
        val reads = inputs { allowed() }
        var basedOn: RemoteSheets? = null
        var rejected: SheetSyncAction.Write? = null
        val unavailable = mutableSetOf<SheetProjection>()
        // A non-progressing reply must not loop. A full account holds at most 128 choices.
        repeat(2 * MAX_CHOICES + 1) {
            if (!allowed()) return
            val reply = exchange.exchange(step) ?: return
            if (!allowed()) return
            when (reply) {
                SheetSyncReply.Conflict -> {
                    if (step.write == null || rejected != null) return
                    rejected = step.write
                    step = scores.beginSync(owner) ?: return
                }
                is SheetSyncReply.Snapshot -> {
                    val remote = reply.sheets
                    if (!remote.usable() || remote.entries.size > MAX_CHOICES ||
                        remote.context.ownerIsu != step.owner || remote.context.session != step.session
                    ) return
                    val base = step.write?.edit?.baseRevision
                    if (base != null && remote.revision <= base) return
                    // A limit or format conflict can leave the revision unchanged.
                    // In that case do not release the same conditional write again.
                    if (step.write == null && rejected?.edit?.context == remote.context &&
                        rejected.edit.baseRevision == remote.revision
                    ) return
                    val retry = if (step.write == null) rejected?.edit?.key?.takeIf { key ->
                        // A single, demonstrable change to a different subject did not
                        // supersede this explicit edit. A lost response is not a rejection.
                        val before = basedOn ?: return@takeIf false
                        before.context == remote.context && remote.revision - before.revision == 1L &&
                            before.entries[key] == remote.entries[key] && before.entries != remote.entries
                    } else null
                    step = scores.applySync(
                        step, remote,
                        retry = retry,
                        scope = { key ->
                            if (allowed()) attempt { reads.scope(key) } else null
                        },
                        workbook = { choice ->
                            if (choice in unavailable || !allowed()) return@applySync null
                            val book = attempt { reads.workbook(choice) }
                            if (book == null) unavailable += choice
                            book?.takeIf { allowed() }
                        },
                    ) ?: return
                    basedOn = remote
                }
            }
        }
    }

    private suspend fun <T> attempt(operation: suspend () -> T): T? = try {
        operation()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // Neither the local edit nor another subject depends on a successful remote read.
        null
    }

    private companion object {
        const val MAX_CHOICES = 128
    }
}
