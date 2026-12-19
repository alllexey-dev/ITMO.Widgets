package dev.alllexey.itmowidgets.feature.recordbook.data.sheets

import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RemoteSheets
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetProjection
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncAction
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncKey
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetWorkbook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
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

/**
 * One collector for the signed-in session. The transport is not installed until Core mirrors the
 * contract. [SheetSyncStep] is local bookkeeping, never a request body. Only a verified projection
 * or a previously confirmed key and its condition can be sent by the adapter.
 */
internal class SheetConnectionSync(
    private val scores: SheetScoresRepositoryImpl,
    private val backend: BackendGate,
    private val demo: DemoMode,
    private val exchange: suspend (SheetSyncStep) -> SheetSyncReply?,
    private val subjects: suspend () -> Map<SheetSyncKey, ResourceScope>,
    private val workbook: suspend (SheetProjection) -> SheetWorkbook?,
) {
    /** [refresh] is for reconnect, foreground and changes to the paired devices. Never start a timer. */
    suspend fun run(refresh: Flow<Unit>) {
        combine(demo.observeActive(), backend.observeConnected()) { simulated, connected -> !simulated && connected }
            .distinctUntilChanged().collectLatest { enabled ->
                if (!enabled) return@collectLatest
                merge(scores.syncRequests, refresh).conflate().collect {
                    // Finish the in-flight write before the next GET. On a network failure
                    // the next wake-up reads the persisted condition, even after a restart.
                    attempt { synchronize() }
                }
            }
    }

    private suspend fun allowed(step: SheetSyncStep): Boolean {
        currentCoroutineContext().ensureActive()
        return !demo.isActive() && backend.mayCallBackend() && scores.accepts(step)
    }

    private suspend fun synchronize() {
        if (demo.isActive() || !backend.mayCallBackend()) return
        var step = scores.beginSync() ?: return
        var basedOn: RemoteSheets? = null
        var rejected: SheetSyncAction.Write? = null
        var scopes: Map<SheetSyncKey, ResourceScope>? = null
        val unavailable = mutableSetOf<SheetProjection>()
        // A non-progressing reply must not loop. A full account holds at most 128 choices.
        repeat(2 * MAX_CHOICES + 1) {
            if (!allowed(step)) return
            val reply = exchange(step) ?: return
            if (!allowed(step)) return
            when (reply) {
                SheetSyncReply.Conflict -> {
                    if (step.write == null || rejected != null) return
                    rejected = step.write
                    step = scores.beginSync() ?: return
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
                            if (scopes == null && allowed(step)) scopes = attempt { subjects() }.orEmpty()
                            scopes?.get(key)
                        },
                        workbook = { choice ->
                            if (choice in unavailable || !allowed(step)) return@applySync null
                            val book = attempt { workbook(choice) }
                            if (book == null) unavailable += choice
                            book?.takeIf { allowed(step) }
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
