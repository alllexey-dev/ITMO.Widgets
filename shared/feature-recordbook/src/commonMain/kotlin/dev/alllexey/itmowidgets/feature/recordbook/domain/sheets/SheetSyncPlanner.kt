package dev.alllexey.itmowidgets.feature.recordbook.domain.sheets

import kotlin.uuid.Uuid

/** Local only. Pairing the first official agent starts a generation even while offline. */
internal data class SheetSyncContext(val ownerIsu: Int?, val generation: Uuid?, val session: Long) {
    val active: Boolean get() = ownerIsu != null && ownerIsu in 1000..99_999_999 &&
        generation != null && generation != Uuid.NIL && session >= 0
    override fun toString(): String = "SheetSyncContext(active=$active)"
}

internal data class SheetSyncKey(val subjectId: Long, val periodKey: String)
private val SheetProjection.key get() = SheetSyncKey(subjectId, periodKey)

/** Record only a confirmed sync. Drop the receipt when a private choice replaces that connection. */
internal data class SheetSyncReceipt(val ownerIsu: Int, val generation: Uuid, val key: SheetSyncKey) {
    fun matches(context: SheetSyncContext, scope: SheetSyncKey): Boolean =
        ownerIsu == context.ownerIsu && generation == context.generation && key == scope

    override fun toString(): String = "SheetSyncReceipt"
}

/** One outstanding, explicit user action per scope. Removing a local-only choice is never a remote delete. */
internal class PendingSheetEdit private constructor(
    val context: SheetSyncContext,
    val key: SheetSyncKey,
    private val choice: SheetProjection?,
    /** Null until the first send. Never move a possibly delivered edit to a different revision. */
    val baseRevision: Long? = null,
) {
    val isRemoval: Boolean get() = choice == null

    fun matches(candidate: SheetProjection?): Boolean = choice == candidate

    fun attempted(revision: Long): PendingSheetEdit {
        require(revision >= 0 && (baseRevision == null || revision == baseRevision))
        return if (baseRevision == null) PendingSheetEdit(context, key, choice, revision) else this
    }

    companion object {
        fun saved(context: SheetSyncContext, score: SheetScore): PendingSheetEdit? {
            if (!context.active) return null
            val choice = SheetProjection.project(score, context.ownerIsu) ?: return null
            return PendingSheetEdit(context, choice.key, choice)
        }

        /** Explicit disconnect of a synced choice. No download: the sheet may no longer be accessible. */
        fun removed(context: SheetSyncContext, score: SheetScore, receipt: SheetSyncReceipt?): PendingSheetEdit? {
            val previous = saved(context, score) ?: return null
            if (receipt == null || !receipt.matches(context, previous.key)) return null
            return recordedRemoval(context, receipt)
        }

        /** Rehydrate only a removal explicitly recorded before the local row was dropped. */
        fun recordedRemoval(context: SheetSyncContext, receipt: SheetSyncReceipt): PendingSheetEdit? {
            if (!context.active || !receipt.matches(context, receipt.key)) return null
            return PendingSheetEdit(context, receipt.key, null)
        }
    }
}

internal data class LocalSheets(
    val context: SheetSyncContext,
    val scores: List<SheetScore>,
    val pending: List<PendingSheetEdit> = emptyList(),
    val verified: Map<SheetSyncKey, SheetProjection.Verified> = emptyMap(),
    val receipts: Set<SheetSyncReceipt> = emptySet(),
    /** Local scopes that could not be decoded or must remain local, even when absent from [scores]. */
    val protectedKeys: Set<SheetSyncKey> = emptySet(),
    /** Highest complete snapshot seen in this generation, not a local clock. */
    val revision: Long = 0,
)

/** Only a complete, understood snapshot can prove absence. Keep unrecognised keys as Unsupported. */
internal data class RemoteSheets(
    val context: SheetSyncContext,
    val revision: Long,
    val entries: Map<SheetSyncKey, RemoteSheet>,
    val complete: Boolean,
) {
    fun usable(): Boolean = complete && revision >= 0 && (revision != 0L || entries.isEmpty()) && entries.all { (key, entry) ->
        entry is RemoteSheet.Live && entry.choice.key == key && entry.choice.hasKnownMetadata()
    }
}

internal sealed interface RemoteSheet {
    data class Live(val choice: SheetProjection) : RemoteSheet
    data object Unsupported : RemoteSheet
}

internal enum class SheetSyncMode { REGULAR, FIRST_AGENT, RESTORE }

internal sealed interface SheetSyncAction {
    /** Atomically save [edit] in place of its unsent version before issuing this one conditional write. */
    sealed interface Write : SheetSyncAction {
        val edit: PendingSheetEdit
        val ifMatch: String get() = "\"${edit.context.generation}:${checkNotNull(edit.baseRevision)}\""
    }

    data class Upload(override val edit: PendingSheetEdit, private val verified: SheetProjection.Verified) : Write {
        val choice: SheetProjection get() = verified.choice
    }
    data class DeleteRemote(override val edit: PendingSheetEdit) : Write

    /** Drop only this pending edit and adopt the winner. Null is absence, not permission to delete locally. */
    data class Complete(val edit: PendingSheetEdit, val winner: SheetProjection?) : SheetSyncAction

    /** A candidate only: replace nothing unless SheetProjection.restore confirms the fresh workbook. */
    data class Restore(val choice: SheetProjection) : SheetSyncAction
    data object DeleteLocal : SheetSyncAction
}

internal class SheetSyncPlan(
    private val context: SheetSyncContext,
    private val actions: Map<SheetSyncKey, SheetSyncAction>,
) {
    /** Check again before each effect. A change of local choices also requires a fresh plan. */
    fun actionsFor(current: SheetSyncContext): Map<SheetSyncKey, SheetSyncAction> =
        if (current.active && current == context) actions else emptyMap()
}

/** Replan against the entire successful response or, on a conflict, a fresh GET. Never patch a stale list. */
internal object SheetSyncPlanner {
    fun plan(
        current: SheetSyncContext,
        local: LocalSheets,
        remote: RemoteSheets?,
        mode: SheetSyncMode = SheetSyncMode.REGULAR,
    ): SheetSyncPlan {
        val none = SheetSyncPlan(current, emptyMap())
        if (!current.active || local.context != current || remote == null || remote.context != current ||
            !remote.usable() || local.revision < 0 || remote.revision < local.revision
        ) return none
        val scores = local.scores.groupBy { SheetSyncKey(it.scope.subjectId, it.scope.periodKey) }
        val edits = local.pending.groupBy { it.key }
        val reads = mutableMapOf<SheetSyncKey, SheetSyncAction>()
        // Prefer retries. A missing workbook must not block an unrelated, verified choice.
        val attempted = local.pending.filter { it.baseRevision != null }.mapTo(linkedSetOf()) { it.key }
        for (key in attempted + edits.keys + scores.keys + remote.entries.keys) {
            if (key in local.protectedKeys || scores[key].orEmpty().size > 1 || edits[key].orEmpty().size > 1) continue
            val edit = edits[key]?.single()
            val score = scores[key]?.single()
            if (mode == SheetSyncMode.RESTORE && (score != null || edit != null)) continue
            // A private choice protects this scope even if an old write is in flight.
            val choice = if (score == null) null else SheetProjection.project(score, current.ownerIsu) ?: continue
            val live = (remote.entries[key] as? RemoteSheet.Live)?.choice
            val synced = local.receipts.any { it.matches(current, key) }
            val proof = local.verified[key]?.takeIf { choice != null && it.matches(current, choice) }

            if (edit != null) {
                if (edit.context != current || !edit.matches(choice)) continue
                val base = edit.baseRevision
                if (base != null && base > remote.revision) return none
                if (base == null && !edit.isRemoval && proof == null) continue
                if (edit.matches(live) || base != null && base < remote.revision) {
                    // A replay on a newer snapshot could undo a later sync. Settle this key only.
                    return SheetSyncPlan(current, mapOf(key to SheetSyncAction.Complete(edit, live)))
                }
                // Every mutation changes the precondition for all keys. Never batch writes or stale reads.
                val sent = edit.attempted(remote.revision)
                val action = if (sent.isRemoval) SheetSyncAction.DeleteRemote(sent)
                else SheetSyncAction.Upload(sent, proof ?: continue)
                return SheetSyncPlan(current, mapOf(key to action))
            } else if (choice == null) {
                if (live != null) reads[key] = SheetSyncAction.Restore(live)
            } else if (synced) {
                if (live == null) reads[key] = SheetSyncAction.DeleteLocal
                else if (live != choice) reads[key] = SheetSyncAction.Restore(live)
            } else if (mode == SheetSyncMode.FIRST_AGENT && remote.revision == 0L && live == null && proof != null) {
                val save = PendingSheetEdit.saved(current, score ?: continue) ?: continue
                val action = SheetSyncAction.Upload(save.attempted(remote.revision), proof)
                return SheetSyncPlan(current, mapOf(key to action))
            }
        }
        return SheetSyncPlan(current, reads)
    }
}
