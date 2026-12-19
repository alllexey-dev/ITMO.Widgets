package dev.alllexey.itmowidgets.feature.recordbook.data.sheets

import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.feature.recordbook.data.RecordbookStoreJson
import dev.alllexey.itmowidgets.feature.recordbook.data.sheets.SheetSyncIndex.Kind
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.LocalSheets
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.PendingSheetEdit
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RemoteSheet
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RemoteSheets
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetProjection
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetScore
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncAction
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncKey
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncMode
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncPlanner
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncReceipt
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetWorkbook
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** One use only. The repository checks identity, not just the ISU and generation on the reply. */
internal class SheetSyncStep(val owner: Int, val session: Long, val write: SheetSyncAction.Write? = null)

/** The owner is the file's owner. Only scope keys and progress go here, never a second copy of the choices. */
@Serializable
internal data class SheetSyncIndex(val generation: String?, val revision: Long, val marks: List<Mark>) {
    @Serializable
    enum class Kind { CONFIRMED, SAVE, EDIT, IMPORT, REMOVE, LOCAL }

    @Serializable
    data class Mark(
        val subjectId: Long,
        val periodKey: String,
        val kind: Kind,
        val baseRevision: Long? = null,
        val withdrawn: String? = null,
    ) {
        val key get() = SheetSyncKey(subjectId, periodKey)
    }

    fun encode(): JsonElement = RecordbookStoreJson.encodeToJsonElement(this)

    companion object {
        /** Unreadable optional metadata cannot turn a valid local grades file into a corrupt one. */
        fun decode(value: JsonElement?): SheetSyncIndex? = try {
            value?.let { RecordbookStoreJson.decodeFromJsonElement<SheetSyncIndex>(it) }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * Only changing the total of the already verified row preserves its receipt for an offline disconnect.
     * A new connection, including a replacement on the same subject, must earn its own receipt.
     */
    fun edited(scope: ResourceScope, owner: Int?, score: SheetScore?, previous: SheetScore? = null): SheetSyncIndex {
        val key = SheetSyncKey(scope.subjectId, scope.periodKey)
        val old = marks.singleOrNull { it.key == key }
        val confirmed = old?.kind == Kind.CONFIRMED || old?.kind == Kind.EDIT
        val kind = when {
            score == null -> if (confirmed) Kind.REMOVE else Kind.LOCAL
            SheetProjection.project(score, owner) == null -> Kind.LOCAL
            confirmed && previous != null && previous.url == score.url && previous.tabGid == score.tabGid &&
                previous.keyColumn == score.keyColumn && previous.rowKey == score.rowKey && previous.keyKind == score.keyKind &&
                score.tabs.all { it in previous.tabs } -> Kind.EDIT
            else -> Kind.SAVE
        }
        val withdrawn = if (score == null && previous != null && old?.baseRevision != null &&
            (old.kind == Kind.IMPORT || old.kind == Kind.SAVE)
        ) SheetProjection.project(previous, owner)?.uploadFingerprint() else null
        val next = Mark(key.subjectId, key.periodKey, kind, if (withdrawn != null) old?.baseRevision else null, withdrawn)
        return copy(marks = marks.filterNot { it.key == key } + next)
    }
}

internal class SheetSyncUpdate(
    val scores: List<SheetScore>,
    val index: SheetSyncIndex?,
    val write: SheetSyncAction.Write? = null,
)

/** Ask for a workbook only when this pass needs to verify a pending choice or restore a subject. */
internal suspend fun reconcileSheets(
    scores: List<SheetScore>,
    previous: SheetSyncIndex?,
    remote: RemoteSheets,
    mode: SheetSyncMode,
    scope: suspend (SheetSyncKey) -> ResourceScope?,
    workbook: suspend (SheetProjection) -> SheetWorkbook?,
    now: Instant,
    retry: SheetSyncKey?,
): SheetSyncUpdate? {
    val context = remote.context
    if (!remote.usable()) return null
    if (context.generation == null) {
        if (remote.revision != 0L || remote.entries.isNotEmpty()) return null
        return SheetSyncUpdate(scores, null)
    }
    if (!context.active) return null
    val owner = checkNotNull(context.ownerIsu)
    val generation = checkNotNull(context.generation)
    val old = previous?.takeIf { it.generation == generation.toString() }
    if (old != null && remote.revision < old.revision) return null
    // An explicit choice can race the first GET. A generation-less file can
    // carry only new local saves, never receipts, deletes or attempted writes.
    val queued = previous?.takeIf { it.generation == null && it.revision == 0L }?.marks.orEmpty()
    if (queued.any { it.baseRevision != null || it.kind != Kind.SAVE && it.kind != Kind.LOCAL }) return null
    val indexed = old?.marks ?: queued
    val marks = indexed.associateByTo(linkedMapOf()) { it.key }
    val local = scores.associateByTo(linkedMapOf()) { SheetSyncKey(it.scope.subjectId, it.scope.periodKey) }
    if (local.size != scores.size || marks.size != indexed.size) return null
    // Only the rejected edit from this exact revision can be retried. Never
    // restart an initial import after another phone has touched the account.
    if (retry != null && old != null) {
        val edit = marks[retry]
        if (edit?.baseRevision == old.revision && edit.kind != Kind.IMPORT) {
            marks[retry] = edit.copy(baseRevision = null)
        }
    }
    // A restore-only pass can be the first sight of this generation. Remember
    // import candidates now, but let only a later writable pass upload them.
    val initial = remote.revision == 0L && (old == null || mode == SheetSyncMode.FIRST_AGENT)
    val proofs = mutableMapOf<SheetSyncKey, SheetProjection.Verified>()
    val pending = mutableListOf<PendingSheetEdit>()
    val receipts = mutableSetOf<SheetSyncReceipt>()
    val protected = mutableSetOf<SheetSyncKey>()

    fun mark(key: SheetSyncKey, kind: Kind, base: Long? = null) {
        marks[key] = SheetSyncIndex.Mark(key.subjectId, key.periodKey, kind, base)
    }
    fun result(write: SheetSyncAction.Write? = null) = SheetSyncUpdate(
        local.values.toList(), SheetSyncIndex(generation.toString(), remote.revision, marks.values.toList()), write,
    )

    // Disconnect can beat the first PUT response. Only the exact submitted choice at the very
    // next revision confirms it. Never remove an unrelated replacement or act on a missing reply.
    for (marker in indexed) {
        val withdrawn = marker.withdrawn ?: continue
        val base = marker.baseRevision ?: continue
        if (marker.kind != Kind.LOCAL || marker.key in local || remote.revision <= base ||
            mode == SheetSyncMode.RESTORE
        ) continue
        val winner = (remote.entries[marker.key] as? RemoteSheet.Live)?.choice
        val confirmed = remote.revision - base == 1L && winner?.uploadFingerprint() == withdrawn
        mark(marker.key, if (confirmed) Kind.REMOVE else Kind.LOCAL)
    }

    // Continue a batch across our own successful writes only. A different phone may have
    // removed a remaining key even if its latest snapshot is entirely empty.
    val completed = if (old != null && remote.revision - old.revision == 1L) {
        old.marks.singleOrNull { marker ->
            // The one change may also be our explicit save or disconnect while
            // another initial workbook was unavailable.
            if (marker.baseRevision != old.revision) return@singleOrNull false
            val winner = (remote.entries[marker.key] as? RemoteSheet.Live)?.choice
            when (marker.kind) {
                Kind.REMOVE -> winner == null
                Kind.IMPORT, Kind.SAVE, Kind.EDIT -> winner != null &&
                    local[marker.key]?.let { SheetProjection.project(it, owner) } == winner
                else -> false
            }
        }
    } else null
    // At most one key could have changed. If another pending key was attempted
    // with the same If-Match, it cannot have been applied and can no longer
    // arrive late. It is safe to retry it once its own workbook is available.
    if (completed != null) {
        for ((key, marker) in marks) {
            if (key != completed.key && marker.baseRevision == completed.baseRevision) {
                marks[key] = marker.copy(baseRevision = null)
            }
        }
    }
    val continuing = old == null || remote.revision == old.revision || completed != null
    var readyToWrite = false
    for ((key, score) in local) {
        val existing = marks[key]
        if (existing?.kind == Kind.IMPORT && existing.baseRevision == null && !continuing) {
            mark(key, Kind.LOCAL)
            continue
        }
        // A missing workbook is not a negative answer. Remember every eligible key at revision zero,
        // but only give the planner a proof after all of that key's tabs have been verified.
        if (initial && existing == null && SheetProjection.project(score, owner) != null) mark(key, Kind.IMPORT)
        // A write changes the condition for the remaining keys. Verify those
        // workbooks against the next snapshot, not against every earlier one.
        if (mode == SheetSyncMode.RESTORE || readyToWrite) continue
        when (marks[key]?.kind) {
            Kind.IMPORT, Kind.SAVE, Kind.EDIT -> Unit
            else -> continue
        }
        // A successful write or a stale precondition needs reconciliation,
        // not another public download to prove the same upload again.
        if (existing?.baseRevision != null && existing.baseRevision < remote.revision) continue
        val choice = SheetProjection.project(score, owner) ?: continue
        val book = workbook(choice) ?: continue
        val proof = SheetProjection.Verified.from(context, score, book)
        if (proof != null) {
            proofs[key] = proof
            readyToWrite = (remote.entries[key] as? RemoteSheet.Live)?.choice != choice
        } else if (existing?.kind == Kind.EDIT && score.tabs.all { gid -> book.tabs.any { it.tab.gid == gid } }) {
            // A complete but ambiguous workbook no longer confirms that this is the same row.
            mark(key, Kind.SAVE, existing.baseRevision)
        }
    }
    for ((key, marker) in marks) {
        val receipt = SheetSyncReceipt(owner, generation, key)
        val edit = when (marker.kind) {
            Kind.CONFIRMED -> {
                receipts += receipt
                continue
            }
            Kind.LOCAL -> {
                protected += key
                continue
            }
            Kind.IMPORT, Kind.SAVE, Kind.EDIT -> local[key]?.let { PendingSheetEdit.saved(context, it) }
            Kind.REMOVE -> PendingSheetEdit.recordedRemoval(context, receipt)
        }
        val base = marker.baseRevision
        if (edit == null || base != null && base !in 0..remote.revision) return null
        pending += if (base == null) edit else edit.attempted(base)
    }

    suspend fun restore(key: SheetSyncKey, winner: SheetProjection) {
        val subject = scope(key) ?: return
        val book = workbook(winner) ?: return
        val restored = winner.restore(owner, subject, book, now) ?: return
        val current = local[key]?.let { SheetProjection.project(it, owner) }
        if (current != SheetProjection.project(restored, owner)) local[key] = restored
        mark(key, Kind.CONFIRMED)
    }

    // Each Complete settles one pending key. Block it for this pass even when restoration needs a later workbook.
    repeat(pending.size + 1) {
        val input = LocalSheets(context, local.values.toList(), pending, proofs, receipts, protected, old?.revision ?: 0)
        val pass = if (mode == SheetSyncMode.RESTORE) mode else SheetSyncMode.REGULAR
        val actions = SheetSyncPlanner.plan(context, input, remote, pass).actionsFor(context)
        for ((key, action) in actions) when (action) {
            is SheetSyncAction.Write -> {
                mark(key, marks.getValue(key).kind, action.edit.baseRevision)
                return result(action)
            }
            is SheetSyncAction.Complete -> {
                protected += key
                when {
                    action.winner == null && action.edit.isRemoval -> marks.remove(key)
                    action.winner == null -> mark(key, Kind.LOCAL)
                    action.edit.matches(action.winner) -> mark(key, Kind.CONFIRMED)
                    else -> restore(key, action.winner)
                }
            }
            is SheetSyncAction.Restore -> restore(key, action.choice)
            SheetSyncAction.DeleteLocal -> {
                local.remove(key)
                marks.remove(key)
            }
        }
        if (actions.values.singleOrNull() !is SheetSyncAction.Complete) return result()
    }
    return result()
}
