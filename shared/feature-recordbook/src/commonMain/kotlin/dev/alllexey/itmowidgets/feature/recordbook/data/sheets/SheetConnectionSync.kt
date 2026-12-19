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
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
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
    private enum class Wake { LOCAL, AGENTS, REFRESH }

    suspend fun run(agentChanges: Flow<Unit>, refresh: Flow<Unit> = emptyFlow()) {
        val wakes = merge(
            scores.syncRequests.map { Wake.LOCAL },
            agentChanges.map { Wake.AGENTS },
            refresh.map { Wake.REFRESH },
        )
        sessions.collectLatest { session ->
            if (session !is SessionState.SignedIn || session.demo) return@collectLatest
            val owner = session.user?.isu ?: return@collectLatest
            combine(demo.observeActive(), backend.observeConnected()) { simulated, connected -> !simulated && connected }
                .distinctUntilChanged().collectLatest { enabled ->
                    // This cache lives only for the current signed-in, opted-in session. An ordinary edit can
                    // use the last response directly: If-Match still protects against a stale write.
                    var last: RemoteSheets? = null
                    if (enabled) wakes.buffer(0).collect { wake ->
                        if (wake != Wake.AGENTS && last?.context?.active == false) return@collect
                        val known = last.takeIf { wake == Wake.LOCAL }
                        last = attempt { synchronize(owner, known) }
                    }
                }
        }
    }

    private suspend fun synchronize(owner: Int, known: RemoteSheets?): RemoteSheets? {
        val session = sessions.value as? SessionState.SignedIn ?: return null
        if (session.demo || session.user?.isu != owner) return null
        suspend fun active(): Boolean {
            currentCoroutineContext().ensureActive()
            return !demo.isActive() && backend.mayCallBackend() && tokens.hasRefreshToken() && sessions.value === session
        }
        if (!active()) return null
        var step = scores.beginSync(owner) ?: return null
        suspend fun allowed() = step.owner == owner && active() && scores.accepts(step) && sessions.value === session
        val reads = inputs { allowed() }
        var basedOn: RemoteSheets? = null
        var rejected: SheetSyncAction.Write? = null
        val unavailable = mutableSetOf<SheetProjection>()
        // A non-progressing reply must not loop. A full account holds at most 128 choices.
        repeat(2 * MAX_CHOICES + 1) {
            if (!allowed()) return null
            val reply = if (it == 0 && known != null && known.context.session == step.session) {
                SheetSyncReply.Snapshot(known)
            } else exchange.exchange(step) ?: return null
            if (!allowed()) return null
            when (reply) {
                SheetSyncReply.Conflict -> {
                    if (step.write == null || rejected != null) return null
                    rejected = step.write
                    step = scores.beginSync(owner) ?: return null
                }
                is SheetSyncReply.Snapshot -> {
                    val remote = reply.sheets
                    if (!remote.usable() || remote.entries.size > MAX_CHOICES ||
                        remote.context.ownerIsu != step.owner || remote.context.session != step.session
                    ) return null
                    val base = step.write?.edit?.baseRevision
                    if (base != null && remote.revision <= base) return null
                    // A limit or format conflict can leave the revision unchanged.
                    // In that case do not release the same conditional write again.
                    if (step.write == null && rejected?.edit?.context == remote.context &&
                        rejected.edit.baseRevision == remote.revision
                    ) return null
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
                    ) ?: return remote
                    basedOn = remote
                }
            }
        }
        return null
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
