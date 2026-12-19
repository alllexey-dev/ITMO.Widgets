package dev.alllexey.itmowidgets.feature.recordbook.domain.sheets

import kotlin.time.Instant
import kotlin.uuid.Uuid

/** Local only. The server generation changes on re-enable, the session even on a same-user sign-in. */
internal data class SheetSyncConsent(val ownerIsu: Int?, val generation: Uuid?, val enabled: Boolean, val session: Long) {
    val active: Boolean get() = enabled && ownerIsu != null && ownerIsu in 1000..99_999_999 &&
        generation != null && generation != Uuid.NIL && session >= 0
    override fun toString(): String = "SheetSyncConsent(active=$active)"
}

internal data class SheetSyncKey(val subjectId: Long, val periodKey: String)
private val SheetProjection.key get() = SheetSyncKey(subjectId, periodKey)
private fun SheetProjection.sameChoice(other: SheetProjection): Boolean = copy(editedAt = other.editedAt) == other

/** Record only a confirmed sync. Drop the receipt when a private choice replaces that connection. */
internal data class SheetSyncReceipt(val ownerIsu: Int, val generation: Uuid, val key: SheetSyncKey) {
    fun matches(consent: SheetSyncConsent, scope: SheetSyncKey): Boolean =
        ownerIsu == consent.ownerIsu && generation == consent.generation && key == scope

    override fun toString(): String = "SheetSyncReceipt"
}

/** One outstanding, explicit user action per scope. Removing a local-only choice is never a remote delete. */
internal class PendingSheetEdit private constructor(
    val consent: SheetSyncConsent,
    val key: SheetSyncKey,
    val editedAt: Instant,
    private val choice: SheetProjection?,
) {
    val isRemoval: Boolean get() = choice == null

    /** Reading times and grades are absent from both sides. The file stores millisecond precision. */
    fun matches(candidate: SheetProjection): Boolean =
        choice != null && candidate.editedAt.toEpochMilliseconds() == editedAt.toEpochMilliseconds() && candidate.sameChoice(choice)

    companion object {
        fun saved(consent: SheetSyncConsent, score: SheetScore): PendingSheetEdit? {
            if (!consent.active) return null
            val choice = SheetProjection.project(score, consent.ownerIsu) ?: return null
            return PendingSheetEdit(consent, choice.key, choice.editedAt, choice)
        }

        /** Explicit disconnect of a synced choice. No download: the sheet may no longer be accessible. */
        fun removed(consent: SheetSyncConsent, score: SheetScore, at: Instant, receipt: SheetSyncReceipt?): PendingSheetEdit? {
            val previous = saved(consent, score) ?: return null
            if (receipt == null || !receipt.matches(consent, previous.key)) return null
            if (at.toEpochMilliseconds() < previous.editedAt.toEpochMilliseconds()) return null
            return PendingSheetEdit(consent, previous.key, at, null)
        }
    }
}

internal data class LocalSheets(
    val consent: SheetSyncConsent,
    val scores: List<SheetScore>,
    val pending: List<PendingSheetEdit> = emptyList(),
    val verified: Map<SheetSyncKey, SheetProjection.Verified> = emptyMap(),
    val receipts: Set<SheetSyncReceipt> = emptySet(),
    /** Local scopes that could not be decoded or must remain local, even when absent from [scores]. */
    val protectedKeys: Set<SheetSyncKey> = emptySet(),
)

/** A complete, authorised snapshot. Preserve unknown or malformed entries as Unsupported, never as absence. */
internal data class RemoteSheets(val consent: SheetSyncConsent, val entries: Map<SheetSyncKey, RemoteSheet>)

internal sealed interface RemoteSheet {
    data class Live(val choice: SheetProjection) : RemoteSheet
    data class Deleted(val editedAt: Instant) : RemoteSheet
    data object Unsupported : RemoteSheet
}

internal enum class SheetSyncMode { REGULAR, INITIAL_OPT_IN, RESTORE }

internal sealed interface SheetSyncAction {
    data class Upload(private val verified: SheetProjection.Verified) : SheetSyncAction {
        val choice: SheetProjection get() = verified.choice
    }
    data class DeleteRemote(val editedAt: Instant) : SheetSyncAction
    /** A candidate only: replace nothing unless SheetProjection.restore confirms the fresh workbook. */
    data class Restore(val choice: SheetProjection) : SheetSyncAction
    data object DeleteLocal : SheetSyncAction
}

internal class SheetSyncPlan(
    private val consent: SheetSyncConsent,
    private val actions: Map<SheetSyncKey, SheetSyncAction>,
) {
    /** Check again before each effect. A change of local choices also requires a fresh plan. */
    fun actionsFor(current: SheetSyncConsent): Map<SheetSyncKey, SheetSyncAction> =
        if (current.active && current == consent) actions else emptyMap()
}

/** Pure reconciliation. No snapshot (including offline) is different from a confirmed empty snapshot. */
internal object SheetSyncPlanner {
    fun plan(
        current: SheetSyncConsent,
        local: LocalSheets,
        remote: RemoteSheets?,
        mode: SheetSyncMode = SheetSyncMode.REGULAR,
    ): SheetSyncPlan {
        if (!current.active || local.consent != current || remote == null || remote.consent != current) {
            return SheetSyncPlan(current, emptyMap())
        }
        val scores = local.scores.groupBy { SheetSyncKey(it.scope.subjectId, it.scope.periodKey) }
        val edits = local.pending.groupBy { it.key }
        val actions = mutableMapOf<SheetSyncKey, SheetSyncAction>()
        for (key in scores.keys + edits.keys + remote.entries.keys) {
            if (key in local.protectedKeys) continue
            val entry = remote.entries[key]
            if (entry == RemoteSheet.Unsupported) continue
            val live = (entry as? RemoteSheet.Live)?.choice
            if (live != null && (live.key != key || !live.hasKnownMetadata())) continue
            val deleted = (entry as? RemoteSheet.Deleted)?.editedAt?.toEpochMilliseconds()
            if (deleted != null && deleted <= 0) continue
            if (scores[key].orEmpty().size > 1 || edits[key].orEmpty().size > 1) continue
            val edit = edits[key]?.single()
            if (edit != null && edit.consent != current) continue
            val score = scores[key]?.single()
            if (mode == SheetSyncMode.RESTORE && (score != null || edit != null)) continue

            val action = if (score == null) {
                missing(edit, live, deleted)
            } else {
                // A manual, unconfirmed replacement protects BOTH choices, even with an older queued edit.
                val choice = SheetProjection.project(score, current.ownerIsu) ?: continue
                if (edit != null && !edit.matches(choice)) continue
                val proof = local.verified[key]?.takeIf { it.matches(current, choice) }
                val synced = local.receipts.any { it.matches(current, key) }
                if (proof == null && (edit != null || !synced)) continue
                val upload = proof?.takeIf { edit != null || mode == SheetSyncMode.INITIAL_OPT_IN }
                present(choice, live, deleted, upload, synced)
            }
            if (action != null) actions[key] = action
        }
        return SheetSyncPlan(current, actions)
    }

    private fun missing(edit: PendingSheetEdit?, live: SheetProjection?, deleted: Long?): SheetSyncAction? {
        if (edit == null) return live?.let(SheetSyncAction::Restore)
        if (!edit.isRemoval || deleted != null) return null
        return if (live != null && live.editedAt.toEpochMilliseconds() > edit.editedAt.toEpochMilliseconds()) {
            SheetSyncAction.Restore(live)
        } else {
            SheetSyncAction.DeleteRemote(edit.editedAt)
        }
    }

    private fun present(
        choice: SheetProjection,
        live: SheetProjection?,
        deleted: Long?,
        upload: SheetProjection.Verified?,
        synced: Boolean,
    ): SheetSyncAction? {
        val edited = choice.editedAt.toEpochMilliseconds()
        if (deleted != null && deleted >= edited) return SheetSyncAction.DeleteLocal.takeIf { synced }
        if (live != null) {
            if (choice.sameChoice(live)) return null
            if (live.editedAt.toEpochMilliseconds() >= edited) return SheetSyncAction.Restore(live)
        }
        return upload?.let(SheetSyncAction::Upload)
    }
}
