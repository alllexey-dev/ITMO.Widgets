package dev.alllexey.itmowidgets.feature.recordbook.domain.sheets

import dev.alllexey.itmowidgets.core.resources.GoogleSheetUrl
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class SheetSyncPlannerTest {
    private val generation = Uuid.parse("00000000-0000-4000-8000-000000000007")
    private val next = Uuid.parse("00000000-0000-4000-8000-000000000008")
    private val context = SheetSyncContext(123456, generation, session = 1)
    private val at = Instant.fromEpochMilliseconds(1_800_000_000_000)
    private val before = at - 1.milliseconds
    private val after = at + 1.milliseconds
    private val score = SheetScore(
        scope = ResourceScope(7, "Local subject", "2026-1"),
        url = GoogleSheetUrl("test_sheet-ID_1234567890", 42).tabUrl(42),
        tabGid = 42, tabName = "Local tab", rowKey = "123456", keyColumn = 0, keyKind = KeyKind.ISU,
        formula = SheetFormula.Direct(SheetCellRef(42, SheetColumnRef("Local header", 1))),
        value = "70", baseline = "70", tracked = true, status = SheetStatus.OK, updatedAt = after,
        connectedAt = before, editedAt = at,
    )
    private val key = SheetSyncKey(7, "2026-1")
    private val receipt = SheetSyncReceipt(123456, generation, key)
    private fun tab(gid: Long = 42, vararg rows: List<String>) = SheetTabGrid(
        SheetTab(gid, "Current tab"),
        SheetGrid(listOf(listOf("ИСУ", "Local header")) + rows.toList().ifEmpty { listOf(listOf("123456", "82")) }),
    )

    private val book = SheetWorkbook(assertNotNull(GoogleSheetUrl.parse(score.url)), listOf(tab()))
    private val proof = assertNotNull(SheetProjection.Verified.from(context, score, book))
    private val projection = assertNotNull(SheetProjection.project(score, context.ownerIsu))
    private val other = projection.copy(choice = TotalChoice.MANUAL)
    private val saved: PendingSheetEdit = assertNotNull(PendingSheetEdit.saved(context, score))
    private val deleted: PendingSheetEdit = assertNotNull(PendingSheetEdit.removed(context, score, receipt))
    private val local = LocalSheets(context, listOf(score), verified = mapOf(key to proof), receipts = setOf(receipt))
    private val edited = local.copy(pending = listOf(saved))
    private val absent = LocalSheets(context, emptyList())
    private val removed: LocalSheets = absent.copy(pending = listOf(deleted))

    private fun server(entry: RemoteSheet? = null, revision: Long = 7) =
        RemoteSheets(context, revision, if (entry == null) emptyMap() else mapOf(key to entry), complete = true)

    private fun plan(
        source: LocalSheets,
        remote: RemoteSheet? = null,
        mode: SheetSyncMode = SheetSyncMode.REGULAR,
        revision: Long = 7,
    ) = SheetSyncPlanner.plan(context, source, server(remote, revision), mode).actionsFor(context)[key]

    @Test
    fun onlyFirstAgentAndCurrentPendingSavesUploadAnExistingChoice() {
        val unsynced = local.copy(receipts = emptySet())
        assertNull(plan(unsynced))
        val initial = assertIs<SheetSyncAction.Upload>(plan(unsynced, mode = SheetSyncMode.FIRST_AGENT, revision = 0))
        assertEquals(projection, initial.choice)
        assertEquals("\"$generation:0\"", initial.ifMatch)
        assertEquals(projection, assertIs<SheetSyncAction.Upload>(plan(edited)).choice)
        assertNull(plan(edited.copy(scores = listOf(score.copy(choice = TotalChoice.AI)))))
        assertNull(plan(absent))
        assertNull(plan(absent.copy(pending = listOf(saved))))
    }

    @Test
    fun uploadsRequireAUniqueOwnerInAFreshWorkbookEvenAtFirstAgent() {
        val own = listOf("123456", "71")
        for (invalid in listOf(
            null, book.copy(tabs = emptyList()), book.copy(url = GoogleSheetUrl("another_sheet_id_12345", 42)),
            book.copy(tabs = listOf(tab(42, listOf("654321", "70")))),
            book.copy(tabs = listOf(tab(42, own, own))),
            book.copy(tabs = listOf(tab(42, listOf("123456", "654321")))),
            book.copy(tabs = listOf(tab(42), tab(42))),
        )) assertNull(SheetProjection.Verified.from(context, score, invalid))
        val legacy = LocalSheets(context, listOf(score))
        assertNull(plan(legacy, mode = SheetSyncMode.FIRST_AGENT, revision = 0))
        assertNull(plan(legacy, RemoteSheet.Live(other)))
        assertNull(plan(edited.copy(verified = emptyMap())))
        assertNull(plan(legacy.copy(verified = emptyMap()), mode = SheetSyncMode.FIRST_AGENT, revision = 0))
        val checked = legacy.copy(verified = mapOf(key to proof))
        assertNull(plan(checked, mode = SheetSyncMode.FIRST_AGENT, revision = 2))
        assertIs<SheetSyncAction.Upload>(plan(checked, mode = SheetSyncMode.FIRST_AGENT, revision = 0))
    }

    @Test
    fun aProofCoversEveryReferencedTabAndOnlyTheExactChoiceAndSession() {
        val cell = (score.formula as SheetFormula.Direct).cell
        val multi = score.copy(
            formula = SheetFormula.sum(listOf(cell, cell.copy(gid = 43))),
            official = SheetFormula.Direct(cell.copy(gid = 44)),
        )
        assertNull(SheetProjection.Verified.from(context, multi, book))
        val all = book.copy(tabs = listOf(tab(), tab(43), tab(44)))
        assertNotNull(SheetProjection.Verified.from(context, multi, all))
        for (gid in listOf(42L, 43L, 44L)) {
            val duplicate = tab(gid, listOf("123456", "71"), listOf("123456", "82"))
            val partial = all.copy(tabs = all.tabs.filterNot { it.tab.gid == gid })
            assertNull(SheetProjection.Verified.from(context, multi, partial))
            assertNull(SheetProjection.Verified.from(context, multi, partial.copy(tabs = partial.tabs + duplicate)))
        }
        for (otherContext in listOf(context.copy(generation = next), context.copy(session = 2))) {
            val old = assertNotNull(SheetProjection.Verified.from(otherContext, score, book))
            assertNull(plan(edited.copy(verified = mapOf(key to old))))
        }
        assertNull(SheetProjection.Verified.from(context.copy(generation = null), score, book))
        assertNull(SheetProjection.Verified.from(context.copy(ownerIsu = 654321), score, book))
        assertNull(plan(local.copy(scores = listOf(multi), receipts = emptySet()), mode = SheetSyncMode.FIRST_AGENT))
    }

    @Test
    fun offlineDisconnectNeedsASyncedScopeButNoWorkbook() {
        val delete = assertIs<SheetSyncAction.DeleteRemote>(plan(removed, RemoteSheet.Live(other)))
        assertEquals("\"$generation:7\"", delete.ifMatch)
        assertEquals(SheetSyncAction.Complete(deleted, null), plan(removed))
        for (wrong in listOf(
            null, receipt.copy(ownerIsu = 654321), receipt.copy(generation = next),
            receipt.copy(key = key.copy(subjectId = 8)),
        )) assertNull(PendingSheetEdit.removed(context, score, wrong))
    }

    @Test
    fun restoreOnlyFillsMissingScopesAndNeverUploadsOrReplacesALocalChoice() {
        val remote = RemoteSheet.Live(other)
        assertEquals(SheetSyncAction.Restore(other), plan(absent, remote, SheetSyncMode.RESTORE))
        assertNull(plan(local, remote, SheetSyncMode.RESTORE))
        assertNull(plan(local, mode = SheetSyncMode.RESTORE))
        assertNull(plan(edited, mode = SheetSyncMode.RESTORE))
        assertNull(plan(removed, remote, SheetSyncMode.RESTORE))
    }

    @Test
    fun onlyACompleteCurrentSnapshotAndReceiptCanDeleteAnUneditedLocalChoice() {
        assertEquals(SheetSyncAction.DeleteLocal, plan(local.copy(verified = emptyMap())))
        assertNull(plan(local.copy(receipts = emptySet())))
        assertNull(plan(local.copy(receipts = setOf(receipt.copy(generation = next)))))
        assertNull(plan(local.copy(revision = 8)))
        assertNull(plan(edited.copy(verified = emptyMap())))
        for (snapshot in listOf(null, server().copy(complete = false), server(revision = -1))) {
            for (source in listOf(local, edited, removed)) {
                assertTrue(SheetSyncPlanner.plan(context, source, snapshot).actionsFor(context).isEmpty())
            }
        }
        assertNull(plan(local, RemoteSheet.Live(projection)))
        assertEquals(SheetSyncAction.Restore(other), plan(local, RemoteSheet.Live(other)))
    }

    @Test
    fun aLostPutMayRetryOnlyAtItsOriginalRevisionEvenWhenOnlyANeighbourChanged() {
        val send = assertIs<SheetSyncAction.Upload>(plan(edited, RemoteSheet.Live(other)))
        val sent = edited.copy(pending = listOf(send.edit))
        assertEquals(send, plan(sent, RemoteSheet.Live(other)))
        assertEquals("\"$generation:7\"", send.ifMatch)
        assertNull(plan(sent, revision = 6))
        assertEquals(SheetSyncAction.Complete(send.edit, other), plan(sent, RemoteSheet.Live(other), revision = 8))
        assertEquals(SheetSyncAction.Complete(send.edit, projection), plan(sent, RemoteSheet.Live(projection), revision = 8))
        assertEquals(SheetSyncAction.Complete(send.edit, null), plan(sent, revision = 8))
        assertEquals(SheetSyncAction.DeleteLocal, plan(local, revision = 8))
        assertNull(plan(local.copy(receipts = emptySet()), revision = 8))
    }

    @Test
    fun aLostDeleteCannotRemoveASubsequentSave() {
        val send = assertIs<SheetSyncAction.DeleteRemote>(plan(removed, RemoteSheet.Live(projection)))
        val sent = removed.copy(pending = listOf(send.edit))
        assertEquals(send, plan(sent, RemoteSheet.Live(projection)))
        assertEquals(SheetSyncAction.Complete(send.edit, null), plan(sent, revision = 8))
        assertEquals(SheetSyncAction.Complete(send.edit, other), plan(sent, RemoteSheet.Live(other), revision = 9))
        assertEquals(SheetSyncAction.Restore(other), plan(absent, RemoteSheet.Live(other), revision = 9))
    }

    @Test
    fun onlyOneKeyIsSentAndTheNextUnsentEditUsesTheFullResponseRevision() {
        val secondScore = score.copy(scope = score.scope.copy(subjectId = 8))
        val second = key.copy(subjectId = 8)
        val secondProof = assertNotNull(SheetProjection.Verified.from(context, secondScore, book))
        val secondEdit = assertNotNull(PendingSheetEdit.saved(context, secondScore))
        val both = edited.copy(
            scores = listOf(score, secondScore), pending = listOf(saved, secondEdit),
            verified = mapOf(key to proof, second to secondProof),
        )
        val first = SheetSyncPlanner.plan(context, both, server()).actionsFor(context)
        assertEquals(setOf(key), first.keys)
        val send = assertIs<SheetSyncAction.Upload>(first[key])
        val sent = both.copy(pending = listOf(secondEdit, send.edit))
        val response = server(RemoteSheet.Live(projection), revision = 8)
        val complete = SheetSyncPlanner.plan(context, sent, response).actionsFor(context)
        assertEquals(setOf(key), complete.keys)
        assertEquals(SheetSyncAction.Complete(send.edit, projection), complete[key])
        val next = SheetSyncPlanner.plan(context, both.copy(pending = listOf(secondEdit)), response).actionsFor(context)
        assertEquals(setOf(second), next.keys)
        assertEquals("\"$generation:8\"", assertIs<SheetSyncAction.Upload>(next[second]).ifMatch)
    }

    @Test
    fun aPrivateReplacementProtectsBothTheDeviceAndThePreviousServerChoice() {
        for (privateRow in listOf(
            score.copy(rowKey = "Synthetic Student", keyKind = KeyKind.NAME),
            score.copy(rowKey = "654321"), score.copy(rowOccurrence = 1),
        )) {
            assertNull(PendingSheetEdit.saved(context, privateRow))
            assertNull(PendingSheetEdit.removed(context, privateRow, receipt))
            for (pending in listOf(emptyList(), listOf(saved), listOf(deleted))) {
                val manual = LocalSheets(context, listOf(privateRow), pending)
                for (mode in SheetSyncMode.entries) {
                    assertNull(plan(manual, RemoteSheet.Live(other), mode))
                    assertNull(plan(manual, mode = mode))
                }
            }
        }
    }

    @Test
    fun anUnknownVersionBlocksTheSnapshotAndAnAmbiguousLocalScopeStaysLocal() {
        for (remote in listOf(
            RemoteSheet.Unsupported, RemoteSheet.Live(other.copy(format = 3)),
            RemoteSheet.Live(other.copy(subjectId = 8)), RemoteSheet.Live(other.copy(periodKey = "2026-2")),
        )) for (source in listOf(edited, removed, absent)) assertNull(plan(source, remote))
        assertNull(plan(absent.copy(protectedKeys = setOf(key)), RemoteSheet.Live(other)))
        assertNull(plan(local.copy(scores = listOf(score, score))))
        val second = key.copy(periodKey = "2026-2")
        val fresh = other.copy(periodKey = second.periodKey)
        val remote = server().copy(entries = mapOf(key to RemoteSheet.Unsupported, second to RemoteSheet.Live(fresh)))
        val actions = SheetSyncPlanner.plan(context, edited, remote).actionsFor(context)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun staleOwnerAndOfflineResultsCannotPublishAnythingAfterReconnection() {
        val server = server(RemoteSheet.Live(other))
        assertTrue(SheetSyncPlanner.plan(context, edited, null).actionsFor(context).isEmpty())
        val ready = SheetSyncPlanner.plan(context, edited, server)
        assertEquals(1, ready.actionsFor(context).size)
        for (stale in listOf(
            context.copy(generation = next), context.copy(session = 2), context.copy(ownerIsu = null),
            context.copy(ownerIsu = 654321), context.copy(ownerIsu = 999),
            context.copy(generation = null), context.copy(generation = Uuid.NIL),
        )) {
            assertTrue(ready.actionsFor(stale).isEmpty())
            assertTrue(SheetSyncPlanner.plan(stale, edited, server).actionsFor(stale).isEmpty())
            assertTrue(SheetSyncPlanner.plan(context, edited.copy(context = stale), server).actionsFor(context).isEmpty())
            assertTrue(SheetSyncPlanner.plan(context, edited, server.copy(context = stale)).actionsFor(context).isEmpty())
        }
        val again = context.copy(generation = next)
        for (snapshot in listOf(edited, removed)) {
            val result = SheetSyncPlanner.plan(again, snapshot.copy(context = again), server.copy(context = again))
            assertTrue(result.actionsFor(again).isEmpty())
        }
    }
}
