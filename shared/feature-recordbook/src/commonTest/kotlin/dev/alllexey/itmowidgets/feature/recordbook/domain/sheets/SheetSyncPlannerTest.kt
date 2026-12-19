package dev.alllexey.itmowidgets.feature.recordbook.domain.sheets

import dev.alllexey.itmowidgets.core.resources.GoogleSheetUrl
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class SheetSyncPlannerTest {
    private val generation = Uuid.parse("00000000-0000-4000-8000-000000000007")
    private val next = Uuid.parse("00000000-0000-4000-8000-000000000008")
    private val consent = SheetSyncConsent(123456, generation, enabled = true, session = 1)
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
    private val proof = assertNotNull(SheetProjection.Verified.from(consent, score, book))
    private val projection = assertNotNull(SheetProjection.project(score, consent.ownerIsu))
    private val other = projection.copy(choice = TotalChoice.MANUAL)
    private val saved: PendingSheetEdit = assertNotNull(PendingSheetEdit.saved(consent, score))
    private val deleted: PendingSheetEdit = assertNotNull(PendingSheetEdit.removed(consent, score, at, receipt))
    private val local = LocalSheets(consent, listOf(score), verified = mapOf(key to proof), receipts = setOf(receipt))
    private val edited = local.copy(pending = listOf(saved))
    private val absent = LocalSheets(consent, emptyList())
    private val removed: LocalSheets = absent.copy(pending = listOf(deleted))

    private fun server(entry: RemoteSheet? = null) =
        RemoteSheets(consent, if (entry == null) emptyMap() else mapOf(key to entry))

    private fun plan(
        source: LocalSheets,
        remote: RemoteSheet? = null,
        mode: SheetSyncMode = SheetSyncMode.REGULAR,
    ) = SheetSyncPlanner.plan(consent, source, server(remote), mode).actionsFor(consent)[key]

    @Test
    fun onlyExplicitOptInAndCurrentPendingSavesUploadAnExistingChoice() {
        assertNull(plan(local))
        assertEquals(SheetSyncAction.Upload(proof), plan(local, mode = SheetSyncMode.INITIAL_OPT_IN))
        assertEquals(SheetSyncAction.Upload(proof), plan(edited))
        assertNull(plan(edited.copy(scores = listOf(score.copy(choice = TotalChoice.AI)))))
        assertNull(plan(absent))
        assertNull(plan(absent.copy(pending = listOf(saved))))
    }

    @Test
    fun uploadsRequireAUniqueOwnerInAFreshWorkbookEvenAtFirstOptIn() {
        val own = listOf("123456", "71")
        for (invalid in listOf(
            null, book.copy(tabs = emptyList()), book.copy(url = GoogleSheetUrl("another_sheet_id_12345", 42)),
            book.copy(tabs = listOf(tab(42, listOf("654321", "70")))),
            book.copy(tabs = listOf(tab(42, own, own))),
            book.copy(tabs = listOf(tab(42, listOf("123456", "654321")))),
            book.copy(tabs = listOf(tab(42), tab(42))),
        )) assertNull(SheetProjection.Verified.from(consent, score, invalid))
        val legacy = LocalSheets(consent, listOf(score))
        assertNull(plan(legacy, mode = SheetSyncMode.INITIAL_OPT_IN))
        assertNull(plan(legacy, RemoteSheet.Deleted(after)))
        assertNull(plan(legacy, RemoteSheet.Live(other)))
        assertNull(plan(edited.copy(verified = emptyMap())))
        assertNull(plan(local.copy(verified = emptyMap()), mode = SheetSyncMode.INITIAL_OPT_IN))
        assertEquals(SheetSyncAction.Upload(proof), plan(legacy.copy(verified = mapOf(key to proof)), mode = SheetSyncMode.INITIAL_OPT_IN))
    }

    @Test
    fun aProofCoversEveryReferencedTabAndOnlyTheExactChoiceAndSession() {
        val cell = (score.formula as SheetFormula.Direct).cell
        val multi = score.copy(
            formula = SheetFormula.sum(listOf(cell, cell.copy(gid = 43))),
            official = SheetFormula.Direct(cell.copy(gid = 44)),
        )
        assertNull(SheetProjection.Verified.from(consent, multi, book))
        val all = book.copy(tabs = listOf(tab(), tab(43), tab(44)))
        assertNotNull(SheetProjection.Verified.from(consent, multi, all))
        for (gid in listOf(42L, 43L, 44L)) {
            val duplicate = tab(gid, listOf("123456", "71"), listOf("123456", "82"))
            val partial = all.copy(tabs = all.tabs.filterNot { it.tab.gid == gid })
            assertNull(SheetProjection.Verified.from(consent, multi, partial))
            assertNull(SheetProjection.Verified.from(consent, multi, partial.copy(tabs = partial.tabs + duplicate)))
        }
        for (otherConsent in listOf(consent.copy(generation = next), consent.copy(session = 2))) {
            val old = assertNotNull(SheetProjection.Verified.from(otherConsent, score, book))
            assertNull(plan(edited.copy(verified = mapOf(key to old))))
        }
        assertNull(SheetProjection.Verified.from(consent.copy(enabled = false), score, book))
        assertNull(SheetProjection.Verified.from(consent.copy(ownerIsu = 654321), score, book))
        assertNull(plan(local.copy(scores = listOf(multi)), mode = SheetSyncMode.INITIAL_OPT_IN))
    }

    @Test
    fun offlineDisconnectNeedsASyncedScopeButNoWorkbook() {
        assertEquals(SheetSyncAction.DeleteRemote(at), plan(removed))
        assertEquals(SheetSyncAction.DeleteLocal, plan(local.copy(verified = emptyMap()), RemoteSheet.Deleted(at)))
        assertNull(plan(edited.copy(receipts = emptySet()), RemoteSheet.Deleted(at)))
        for (wrong in listOf(
            null, receipt.copy(ownerIsu = 654321), receipt.copy(generation = next),
            receipt.copy(key = key.copy(subjectId = 8)),
        )) assertNull(PendingSheetEdit.removed(consent, score, at, wrong))
    }

    @Test
    fun restoreOnlyFillsMissingScopesAndNeverUploadsOrReplacesALocalChoice() {
        val remote = RemoteSheet.Live(other.copy(editedAt = after))
        assertEquals(SheetSyncAction.Restore(remote.choice), plan(absent, remote, SheetSyncMode.RESTORE))
        assertNull(plan(local, remote, SheetSyncMode.RESTORE))
        assertNull(plan(edited, mode = SheetSyncMode.RESTORE))
        assertNull(plan(local, RemoteSheet.Deleted(after), SheetSyncMode.RESTORE))
        assertNull(plan(removed, remote, SheetSyncMode.RESTORE))
        assertNull(plan(absent, RemoteSheet.Deleted(after)))
    }

    @Test
    fun onlyTheEditClockDecidesAndRemoteWinsLiveTiesWithoutResettingEquivalentBaselines() {
        assertEquals(SheetSyncAction.Upload(proof), plan(edited, RemoteSheet.Live(other.copy(editedAt = before))))
        assertEquals(SheetSyncAction.Restore(other), plan(edited, RemoteSheet.Live(other)))
        val newer = other.copy(editedAt = after)
        assertEquals(SheetSyncAction.Restore(newer), plan(edited, RemoteSheet.Live(newer)))
        assertNull(plan(edited, RemoteSheet.Live(projection.copy(editedAt = after))))
        val submillis = score.copy(editedAt = at + 1.nanoseconds)
        assertEquals(SheetSyncAction.Restore(other), plan(local.copy(scores = listOf(submillis)), RemoteSheet.Live(other)))
        assertNull(plan(local, RemoteSheet.Live(other.copy(editedAt = before))))
    }

    @Test
    fun onlyConfirmedDeletesPropagateAndDeletionWinsTiesOnEitherSide() {
        assertEquals(SheetSyncAction.DeleteRemote(at), plan(removed))
        assertEquals(SheetSyncAction.DeleteRemote(at), plan(removed, RemoteSheet.Live(other)))
        val newer = other.copy(editedAt = after)
        assertEquals(SheetSyncAction.Restore(newer), plan(removed, RemoteSheet.Live(newer)))
        assertNull(plan(removed, RemoteSheet.Deleted(at)))
        assertEquals(SheetSyncAction.DeleteLocal, plan(edited, RemoteSheet.Deleted(at)))
        assertEquals(SheetSyncAction.DeleteLocal, plan(local, RemoteSheet.Deleted(after)))
        assertEquals(SheetSyncAction.Upload(proof), plan(edited, RemoteSheet.Deleted(before)))
        assertNull(plan(local, RemoteSheet.Deleted(before)))
        assertNull(PendingSheetEdit.removed(consent, score, before, receipt))
    }

    @Test
    fun aPrivateReplacementProtectsBothTheDeviceAndThePreviousServerChoice() {
        for (privateRow in listOf(
            score.copy(rowKey = "Synthetic Student", keyKind = KeyKind.NAME),
            score.copy(rowKey = "654321"), score.copy(rowOccurrence = 1),
        )) {
            assertNull(PendingSheetEdit.saved(consent, privateRow))
            assertNull(PendingSheetEdit.removed(consent, privateRow, after, receipt))
            for (pending in listOf(emptyList(), listOf(saved), listOf(deleted))) {
                val manual = LocalSheets(consent, listOf(privateRow), pending)
                for (mode in SheetSyncMode.entries) {
                    assertNull(plan(manual, RemoteSheet.Live(other.copy(editedAt = after)), mode))
                    assertNull(plan(manual, RemoteSheet.Deleted(after), mode))
                    assertNull(plan(manual, mode = mode))
                }
            }
        }
    }

    @Test
    fun anUnknownVersionOrAmbiguousScopeBlocksOnlyThatScope() {
        for (remote in listOf(
            RemoteSheet.Unsupported, RemoteSheet.Live(other.copy(format = 3)),
            RemoteSheet.Live(other.copy(subjectId = 8)), RemoteSheet.Live(other.copy(periodKey = "2026-2")),
        )) for (source in listOf(edited, removed, absent)) assertNull(plan(source, remote))
        assertNull(plan(absent.copy(protectedKeys = setOf(key)), RemoteSheet.Live(other)))
        assertNull(plan(local.copy(scores = listOf(score, score)), RemoteSheet.Deleted(after)))
        val second = key.copy(periodKey = "2026-2")
        val fresh = other.copy(periodKey = second.periodKey)
        val remote = RemoteSheets(consent, mapOf(key to RemoteSheet.Unsupported, second to RemoteSheet.Live(fresh)))
        val actions = SheetSyncPlanner.plan(consent, edited, remote).actionsFor(consent)
        assertEquals(mapOf<SheetSyncKey, SheetSyncAction>(second to SheetSyncAction.Restore(fresh)), actions)
    }

    @Test
    fun staleOwnerConsentAndOfflineResultsCannotPublishAnythingEvenAfterReenable() {
        val server = server(RemoteSheet.Live(other))
        assertTrue(SheetSyncPlanner.plan(consent, edited, null).actionsFor(consent).isEmpty())
        val ready = SheetSyncPlanner.plan(consent, edited, server)
        assertEquals(1, ready.actionsFor(consent).size)
        for (stale in listOf(
            consent.copy(enabled = false), consent.copy(generation = next), consent.copy(session = 2), consent.copy(ownerIsu = null),
            consent.copy(ownerIsu = 654321), consent.copy(ownerIsu = 999),
            consent.copy(generation = null), consent.copy(generation = Uuid.NIL),
        )) {
            assertTrue(ready.actionsFor(stale).isEmpty())
            assertTrue(SheetSyncPlanner.plan(stale, edited, server).actionsFor(stale).isEmpty())
            assertTrue(SheetSyncPlanner.plan(consent, edited.copy(consent = stale), server).actionsFor(consent).isEmpty())
            assertTrue(SheetSyncPlanner.plan(consent, edited, server.copy(consent = stale)).actionsFor(consent).isEmpty())
        }
        val again = consent.copy(generation = next)
        for (snapshot in listOf(edited, removed)) {
            val result = SheetSyncPlanner.plan(again, snapshot.copy(consent = again), server.copy(consent = again))
            assertTrue(result.actionsFor(again).isEmpty())
        }
    }
}
