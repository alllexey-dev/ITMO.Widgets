package dev.alllexey.itmowidgets.feature.recordbook.data.sheets

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.resources.GoogleSheetUrl
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.StudyHalf
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.KeyKind
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RemoteSheet
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RemoteSheets
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetCellRef
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetCheck
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetColumnRef
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetFormula
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetGrid
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetReading
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetRowMatch
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetStatus
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncAction
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncContext
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncKey
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncMode
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTab
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTabGrid
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTotalPick
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetWorkbook
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.TotalChoice
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.fakeFileSystemOf
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath

/** Two independent local files, a synthetic workbook and one in-memory authoritative snapshot. */
class SheetSyncLocalTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FakeClock(Instant.parse("2026-09-11T09:00:00Z"))
    private val fs = fakeFileSystemOf(clock = clock)
    private var failCommit = false
    private val files = object : ForwardingFileSystem(fs) {
        override fun atomicMove(source: Path, target: Path) {
            if (failCommit) throw IOException("synthetic write failure")
            super.atomicMove(source, target)
        }
    }
    private var owner = 123456
    private val demo = FakeDemoMode()
    private val identity = object : CurrentUserProvider {
        override suspend fun getCurrentUser() = CurrentUser(owner, "Synthetic", null)
    }
    private val engine = MockEngine {
        respond("ИСУ,Total,Other\n123456,72,81\n", headers = headersOf(HttpHeaders.ContentType, "text/csv"))
    }
    private val http = publicSheetHttpClient(engine)
    private val tab = SheetTab(42, "Local tab")
    private val row = SheetRowMatch(tab, 1, 0, "123456", KeyKind.ISU, "Synthetic")
    private val url = GoogleSheetUrl("test_sheet-ID_1234567890", 42)
    private val grid = SheetGrid(listOf(listOf("ИСУ", "Total", "Other"), listOf("123456", "72", "81")))
    private val books = mapOf(url.spreadsheetId to SheetWorkbook(url, listOf(SheetTabGrid(tab, grid))))
    private val scope = ResourceScope(71, "Local subject", "2026-1")
    private val second = scope.copy(subjectId = 72)
    private val scopes = listOf(scope, second).associateBy { SheetSyncKey(it.subjectId, it.periodKey) }
    private val key = scopes.keys.first()
    private val total = pick("Total", 1, "66")
    private val other = pick("Other", 2, "81")
    private var generation: Uuid? = Uuid.parse("00000000-0000-4000-8000-000000000001")
    private var revision = 0L
    private val entries = mutableMapOf<SheetSyncKey, RemoteSheet>()

    @AfterTest fun close() {
        http.close()
        engine.close()
        fs.checkNoOpenFiles()
    }

    private fun pick(header: String, column: Int, value: String) = SheetTotalPick(
        SheetFormula.Direct(SheetCellRef(42, SheetColumnRef(header, column))), TotalChoice.MANUAL, SheetReading(value, SheetStatus.OK),
    )

    private fun store(name: String) = SheetScoresFileStore("/$name".toPath(), files)

    private fun phone(name: String = "a"): SheetScoresRepositoryImpl {
        val dispatchers = AppDispatchers(dispatcher, dispatcher, dispatcher)
        val client = PublicSheetClient(http, Url("https://sheet.invalid/"), demo, dispatchers)
        return SheetScoresRepositoryImpl(client, store(name), identity, clock, FixedAcademicTime(), demo, dispatchers)
    }

    private fun snapshot(step: SheetSyncStep) = RemoteSheets(
        SheetSyncContext(step.owner, generation, step.session), revision, entries.toMap(), complete = true,
    )

    private suspend fun SheetScoresRepositoryImpl.applySync(
        step: SheetSyncStep,
        snapshot: RemoteSheets?,
        scopes: Map<SheetSyncKey, ResourceScope>,
        books: Map<String, SheetWorkbook>,
        mode: SheetSyncMode = SheetSyncMode.REGULAR,
    ) = applySync(step, snapshot, { scopes[it] }, { books[it.sheetId] }, mode)

    private fun send(step: SheetSyncStep) {
        val write = assertNotNull(step.write)
        assertEquals("\"$generation:$revision\"", write.ifMatch)
        when (write) {
            is SheetSyncAction.Upload -> entries[write.edit.key] = RemoteSheet.Live(write.choice)
            is SheetSyncAction.DeleteRemote -> entries.remove(write.edit.key)
        }
        revision++
    }

    private suspend fun SheetScoresRepositoryImpl.sync(
        mode: SheetSyncMode = SheetSyncMode.REGULAR,
        workbooks: Map<String, SheetWorkbook> = books,
    ) {
        var step = assertNotNull(beginSync())
        repeat(5) {
            step = applySync(step, snapshot(step), scopes, workbooks, mode) ?: return
            send(step)
        }
        error("sync did not converge")
    }

    private suspend fun SheetScoresRepositoryImpl.save(target: ResourceScope = scope, match: SheetRowMatch = row) {
        assertEquals(AppResult.Success(Unit), connect(target, url.tabUrl(42), match, total, null))
    }

    private val gate = FakeBackendGate(true, demo)
    private val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val calls = mutableListOf<String>()
    private val downloads = mutableListOf<String>()

    private fun answer(step: SheetSyncStep): SheetSyncReply {
        calls += when (step.write) {
            null -> "read"
            is SheetSyncAction.Upload -> "save"
            is SheetSyncAction.DeleteRemote -> "delete"
        }
        if (step.write != null) send(step)
        return SheetSyncReply.Snapshot(snapshot(step))
    }

    private fun automatic(
        phone: SheetScoresRepositoryImpl,
        exchange: suspend (SheetSyncStep) -> SheetSyncReply? = { answer(it) },
    ) = SheetConnectionSync(phone, gate, demo, exchange, { scopes }) {
        downloads += it.sheetId
        books[it.sheetId]
    }

    @Test fun aPairedAgentNeedsNoSeparateActionToSyncConnectEditOrRemove() = runTest(dispatcher) {
        val a = phone()
        generation = null
        backgroundScope.launch { automatic(a).run(refresh) }
        testScheduler.runCurrent()
        a.save()
        testScheduler.runCurrent()
        assertTrue(entries.isEmpty())
        assertTrue(downloads.isEmpty())
        assertNull(store("a").read()?.sync)
        generation = Uuid.random()
        refresh.emit(Unit)
        testScheduler.runCurrent()
        assertEquals(1L, revision)
        assertEquals(listOf(url.spreadsheetId), downloads)
        a.refresh(scope)
        testScheduler.runCurrent()
        assertEquals(listOf("read", "read", "read", "save"), calls)
        a.changeTotal(scope, row, other, null)
        testScheduler.runCurrent()
        assertEquals(2L, revision)
        assertEquals(other.formula, phone("b").let { it.sync(); it.observe().first().single().formula })
        a.disconnect(scope)
        testScheduler.runCurrent()
        assertTrue(entries.isEmpty())
        assertEquals(listOf("read", "save", "read", "delete"), calls.takeLast(4))
        assertEquals(2, downloads.size)
    }

    @Test fun aSaveDuringTheFirstReadStillPublishesInAUsedGenerationAfterRestart() = runTest(dispatcher) {
        val a = phone()
        revision = 4
        val delayed = CompletableDeferred<Unit>()
        val run = backgroundScope.launch { automatic(a) { delayed.await(); answer(it) }.run(refresh) }
        testScheduler.runCurrent()
        a.save()
        run.cancel()
        testScheduler.runCurrent()
        assertTrue(calls.isEmpty())
        backgroundScope.launch { automatic(phone()).run(refresh) }
        testScheduler.runCurrent()
        assertEquals(listOf("read", "save"), calls)
        assertEquals(setOf(key), entries.keys)
        assertEquals(5L, revision)
    }

    @Test fun automaticallyRecoverFromOfflineSaveAndUnknownWriteOutcomeWithoutRepeatingIt() = runTest(dispatcher) {
        var offline = false
        val a = phone()
        backgroundScope.launch {
            automatic(a) {
                if (offline) throw IOException("offline")
                val response = answer(it)
                if (it.write != null) throw IOException("lost reply")
                response
            }.run(refresh)
        }
        testScheduler.runCurrent()
        offline = true
        a.save()
        testScheduler.runCurrent()
        assertEquals("66", a.observe().first().single().value)
        assertTrue(entries.isEmpty())
        offline = false
        refresh.emit(Unit)
        testScheduler.runCurrent()
        refresh.emit(Unit)
        testScheduler.runCurrent()
        assertEquals(listOf("read", "read", "save", "read"), calls)
        assertEquals(1L, revision)
        assertEquals(1, downloads.size)
    }

    @Test fun automaticSyncHonoursServicesDemoAndAccountChangesBetweenResponses() = runTest(dispatcher) {
        val a = phone()
        gate.optedIn.value = false
        backgroundScope.launch { automatic(a).run(refresh) }
        testScheduler.runCurrent()
        a.save()
        testScheduler.runCurrent()
        demo.active.value = true
        gate.optedIn.value = true
        testScheduler.runCurrent()
        assertTrue(calls.isEmpty())
        demo.active.value = false
        testScheduler.runCurrent()
        assertEquals(listOf("read", "save"), calls)
        val waiting = CompletableDeferred<Unit>()
        val b = phone("b")
        backgroundScope.launch { automatic(b) { waiting.await(); answer(it) }.run(refresh) }
        testScheduler.runCurrent()
        owner = 654321
        waiting.complete(Unit)
        testScheduler.runCurrent()
        assertNull(store("b").read())
        assertEquals(1, downloads.size)
    }

    @Test fun aBatchShouldNotDownloadEveryPendingWorkbookAfterEveryWrite() = runTest(dispatcher) {
        val a = phone()
        val another = GoogleSheetUrl(url.spreadsheetId + "-other", 42)
        val more = books + (another.spreadsheetId to SheetWorkbook(another, listOf(SheetTabGrid(tab, grid))))
        a.save()
        a.connect(second, another.tabUrl(42), row, total, null)
        backgroundScope.launch {
            SheetConnectionSync(a, gate, demo, { answer(it) }, { error("no restoration needed") }) {
                downloads += it.sheetId
                more[it.sheetId]
            }.run(refresh)
        }
        testScheduler.runCurrent()
        assertEquals(listOf("read", "save", "save"), calls)
        assertEquals(scopes.keys, entries.keys)
        assertEquals(more.keys.toList(), downloads)
        refresh.emit(Unit)
        testScheduler.runCurrent()
        assertEquals(more.keys.toList(), downloads)
    }

    @Test fun aConflictRereadsAndAdoptsTheOtherPhonesChoiceWithoutRepeatingOurWrite() = runTest(dispatcher) {
        val a = phone()
        val b = phone("b")
        backgroundScope.launch {
            automatic(a) { request ->
                if (request.write == null) answer(request) else {
                    calls += "conflict"
                    b.sync()
                    b.connect(scope, url.tabUrl(42), row, other, null)
                    b.sync()
                    SheetSyncReply.Conflict
                }
            }.run(refresh)
        }
        testScheduler.runCurrent()
        a.save()
        testScheduler.runCurrent()
        assertEquals(listOf("read", "read", "conflict", "read"), calls)
        assertEquals(1L, revision)
        assertEquals(other.formula, a.observe().first().single().formula)
        assertEquals("81", a.observe().first().single().baseline)
    }

    @Test fun unchangedRevisionAfterConflictDoesNotLoopOrRepeatTheSave() = runTest(dispatcher) {
        val a = phone()
        backgroundScope.launch {
            automatic(a) { request ->
                if (request.write == null) answer(request) else {
                    calls += "conflict"
                    SheetSyncReply.Conflict
                }
            }.run(refresh)
        }
        testScheduler.runCurrent()
        a.save()
        testScheduler.runCurrent()
        assertEquals(listOf("read", "read", "conflict", "read"), calls)
        assertEquals(0L, revision)
        assertEquals("66", a.observe().first().single().value)
    }

    @Test fun aSecondPhoneSavingAnotherSubjectCannotSilentlyCancelMyNewChoice() = runTest(dispatcher) {
        val a = phone()
        val b = phone("b")
        var intervened = false
        backgroundScope.launch {
            automatic(a) { request ->
                if (!intervened && request.write != null) {
                    intervened = true
                    b.sync()
                    b.save(second)
                    b.sync()
                    calls += "conflict"
                    SheetSyncReply.Conflict
                } else answer(request)
            }.run(refresh)
        }
        testScheduler.runCurrent()
        a.save()
        testScheduler.runCurrent()
        assertEquals(scopes.keys, entries.keys)
        assertEquals(2L, revision)
        assertEquals(listOf("read", "read", "conflict", "read", "save"), calls)
        b.sync()
        assertEquals(2, b.observe().first().size)
    }

    @Test fun aConcurrentChangeToAnotherSubjectCannotReconnectTheOneIJustRemoved() = runTest(dispatcher) {
        val a = phone()
        val b = phone("b")
        a.save()
        a.sync()
        b.sync()
        var intervened = false
        backgroundScope.launch {
            automatic(a) { request ->
                if (!intervened && request.write is SheetSyncAction.DeleteRemote) {
                    intervened = true
                    b.save(second)
                    b.sync()
                    SheetSyncReply.Conflict
                } else answer(request)
            }.run(refresh)
        }
        testScheduler.runCurrent()
        a.disconnect(scope)
        testScheduler.runCurrent()
        assertEquals(setOf(second.subjectId), entries.keys.map { it.subjectId }.toSet())
        assertEquals(3L, revision)
        assertEquals(second, a.observe().first().single().scope)
    }

    @Test fun anUnrelatedConflictStillDoesNotReplayAnInitialImport() = runTest(dispatcher) {
        val a = phone()
        val b = phone("b")
        a.save()
        var writes = 0
        backgroundScope.launch {
            automatic(a) { request ->
                if (request.write != null && writes++ == 0) {
                    b.sync()
                    b.save(second)
                    b.sync()
                    SheetSyncReply.Conflict
                } else answer(request)
            }.run(refresh)
        }
        testScheduler.runCurrent()
        refresh.emit(Unit)
        testScheduler.runCurrent()
        assertEquals(1, writes)
        assertFalse(key in entries)
        assertEquals(1L, revision)
    }

    @Test fun aReplacementDuringVerificationDoesNotSendTheSupersededChoice() = runTest(dispatcher) {
        val a = phone()
        val ready = CompletableDeferred<Unit>()
        backgroundScope.launch {
            SheetConnectionSync(a, gate, demo, { answer(it) }, { scopes }) {
                ready.await()
                books[it.sheetId]
            }.run(refresh)
        }
        testScheduler.runCurrent()
        a.save()
        testScheduler.runCurrent()
        a.changeTotal(scope, row, other, null)
        ready.complete(Unit)
        testScheduler.runCurrent()
        assertEquals(1L, revision)
        val b = phone("b")
        b.sync()
        assertEquals(other.formula, b.observe().first().single().formula)
    }

    @Test fun replacingTheChoiceWithSomebodyElsesRowDoesNotSendOrRemoveAnything() = runTest(dispatcher) {
        val a = phone()
        backgroundScope.launch { automatic(a).run(refresh) }
        testScheduler.runCurrent()
        a.save()
        testScheduler.runCurrent()
        a.save(match = row.copy(key = "654321"))
        testScheduler.runCurrent()
        assertEquals(1L, revision)
        assertEquals(1, downloads.size)
        assertEquals(setOf(key), entries.keys)
        assertEquals("654321", a.observe().first().single().rowKey)
    }

    @Test fun readingTheNewTotalWhileTheWorkbookIsBeingVerifiedCannotStrandTheSave() = runTest(dispatcher) {
        val a = phone()
        val ready = CompletableDeferred<Unit>()
        backgroundScope.launch {
            SheetConnectionSync(a, gate, demo, { answer(it) }, { scopes }) {
                ready.await()
                books[it.sheetId]
            }.run(refresh)
        }
        testScheduler.runCurrent()
        a.save()
        testScheduler.runCurrent()
        a.refresh(scope)
        ready.complete(Unit)
        testScheduler.runCurrent()
        assertEquals(1L, revision)
        assertEquals("72", a.observe().first().single().value)
        val previous = calls.toList()
        a.refresh(scope)
        testScheduler.runCurrent()
        assertEquals(previous, calls)
    }

    @Test fun connectChangeRestoreAndDisconnectSurviveRestartsWithoutBaselineNews() = runTest(dispatcher) {
        val a = phone()
        val b = phone("b")
        a.sync()
        a.save()
        val marker = assertNotNull(store("a").read()?.sync).toString()
        for (text in listOf("123456", "Synthetic", "Local tab", "Total", "66", url.spreadsheetId)) {
            assertFalse(text in marker)
        }
        phone().sync()
        assertEquals(1L, revision)
        b.sync(SheetSyncMode.RESTORE)
        val restored = b.observe().first().single()
        assertEquals("72", restored.baseline)
        assertEquals(SheetCheck(emptyList(), emptyList()), b.check(StudyHalf(2026, 1)))
        b.sync()
        assertEquals(1L, revision)

        assertEquals(AppResult.Success(Unit), b.changeTotal(scope, row, other, null))
        phone("b").sync()
        phone().sync()
        assertEquals("81", phone().observe().first().single().baseline)
        phone().disconnect(scope)
        phone().sync()
        phone("b").sync()
        assertTrue(entries.isEmpty())
        assertTrue(phone("b").observe().first().isEmpty())
        assertEquals(3L, revision)
    }

    @Test fun aLostResponseRetriesOnlyItsOriginalConditionAndKeepsUnrelatedOfflineEdits() = runTest(dispatcher) {
        val a = phone()
        a.sync()
        a.save()
        a.save(second)
        val get = assertNotNull(a.beginSync())
        val first = assertNotNull(a.applySync(get, snapshot(get), scopes, books))
        val retry = phone().let { restarted ->
            val request = assertNotNull(restarted.beginSync())
            assertNotNull(restarted.applySync(request, snapshot(request), scopes, books))
        }
        assertEquals(first.write?.ifMatch, retry.write?.ifMatch)
        send(retry)
        // The reply was lost. Another phone chooses a different total before the first one restarts.
        val b = phone("b")
        b.sync(SheetSyncMode.RESTORE)
        assertEquals(AppResult.Success(Unit), b.changeTotal(scope, row, other, null))
        b.sync()
        phone().sync()
        assertEquals(3L, revision)
        assertEquals(2, entries.size)
        assertEquals("81", phone().observe().first().single { it.scope == scope }.value)
        assertEquals(other.formula, phone().observe().first().single { it.scope == scope }.formula)
    }

    @Test fun initialImportIsNotReplayedAfterAConflictOrOnAnotherPhone() = runTest(dispatcher) {
        val a = phone()
        a.save()
        assertNull(store("a").read()?.sync)
        val get = assertNotNull(a.beginSync())
        val lost = assertNotNull(a.applySync(get, snapshot(get), scopes, books, SheetSyncMode.FIRST_AGENT))
        val b = phone("b")
        b.sync()
        b.save(second)
        b.sync()
        assertNull(a.applySync(lost, snapshot(lost), scopes, books, SheetSyncMode.FIRST_AGENT))
        phone().sync(SheetSyncMode.FIRST_AGENT)
        assertFalse(key in entries)
        assertEquals(total.formula, phone().observe().first().single { it.scope == scope }.formula)
        phone("b").disconnect(second)
        phone("b").sync()
        assertTrue(entries.isEmpty())
        assertEquals(2L, revision)
        phone().sync(SheetSyncMode.FIRST_AGENT)
        assertTrue(entries.isEmpty())
    }

    @Test fun anEmptyButUsedGenerationNeverImportsFromASecondPhone() = runTest(dispatcher) {
        val a = phone()
        val b = phone("b")
        a.save()
        b.save()
        a.sync()
        a.disconnect(scope)
        a.sync()
        assertEquals(2L, revision)
        assertTrue(entries.isEmpty())
        b.sync(SheetSyncMode.FIRST_AGENT)
        assertTrue(entries.isEmpty())
        assertEquals("66", b.observe().first().single().baseline)
        assertEquals(AppResult.Success(Unit), b.changeTotal(scope, row, other, null))
        b.sync()
        assertEquals(3L, revision)
        assertEquals(other.formula, phone("b").observe().first().single().formula)
    }

    @Test fun initialBatchCanAdvanceOnlyAcrossItsOwnSuccessfulWrites() = runTest(dispatcher) {
        val a = phone()
        a.save()
        a.save(second)
        a.sync(SheetSyncMode.FIRST_AGENT)
        assertEquals(2, entries.size)
        assertEquals(2L, revision)
        generation = Uuid.parse("00000000-0000-4000-8000-000000000002")
        revision = 0
        entries.clear()
        val get = assertNotNull(a.beginSync())
        val pending = assertNotNull(a.applySync(get, snapshot(get), scopes, books))
        val b = phone("b")
        b.sync()
        b.save(second)
        b.sync()
        b.disconnect(second)
        b.sync()
        assertEquals(2L, revision)
        assertNull(a.applySync(pending, snapshot(pending), scopes, books))
        phone().sync(SheetSyncMode.FIRST_AGENT)
        assertTrue(entries.isEmpty())
        assertEquals(2, phone().observe().first().size)
    }

    @Test fun aLateResponseLosesToAnEditAndAPrivateReplacementProtectsBothChoices() = runTest(dispatcher) {
        val a = phone()
        a.sync()
        a.save()
        val get = assertNotNull(a.beginSync())
        val sending = assertNotNull(a.applySync(get, snapshot(get), scopes, books))
        send(sending)
        a.save(match = row.copy(key = "Synthetic Student", kind = KeyKind.NAME))
        assertNull(a.applySync(sending, snapshot(sending), scopes, books))
        phone().sync()
        assertEquals(KeyKind.NAME, phone().observe().first().single().keyKind)
        phone().disconnect(scope)
        phone().sync()
        assertTrue(phone().observe().first().isEmpty())
        assertEquals(1L, revision)
        assertTrue(key in entries)
    }

    @Test fun incompleteSnapshotsAndUnconfirmedWorkbooksCannotChangeEitherSide() = runTest(dispatcher) {
        val a = phone()
        a.sync()
        a.save()
        val get = assertNotNull(a.beginSync())
        assertNull(a.applySync(get, snapshot(get), scopes, emptyMap()))
        assertTrue(entries.isEmpty())
        a.sync()
        val original = store("a").read()
        val b = phone("b")
        val missing = assertNotNull(b.beginSync())
        assertNull(b.applySync(missing, snapshot(missing), emptyMap(), books))
        assertTrue(b.observe().first().isEmpty())
        val response = assertNotNull(a.beginSync())
        val absent = snapshot(response).copy(entries = emptyMap())
        assertNull(a.applySync(response, absent.copy(complete = false), scopes, books))
        assertNull(a.applySync(response, absent.copy(entries = mapOf(key to RemoteSheet.Unsupported)), scopes, books))
        assertEquals(original, store("a").read())
    }

    @Test fun revocationOrSignOutCannotReuseOldReceiptsOrAnOldResponse() = runTest(dispatcher) {
        val a = phone()
        a.sync()
        a.save()
        a.sync()
        val old = assertNotNull(a.beginSync())
        val late = snapshot(old)
        generation = null
        entries.clear()
        revision = 0
        a.sync()
        assertNull(a.applySync(old, late, scopes, books))
        assertNull(store("a").read()?.sync)
        assertEquals("66", a.observe().first().single().value)
        generation = Uuid.parse("00000000-0000-4000-8000-000000000003")
        a.sync()
        assertEquals(1L, revision)
        assertEquals(setOf(key), entries.keys)
        val previous = assertNotNull(a.beginSync())
        a.clearSessionData()
        assertNull(a.applySync(previous, snapshot(previous), scopes, books))
        assertNull(store("a").read())
        assertTrue(a.observe().first().isEmpty())
        a.sync(SheetSyncMode.RESTORE)
        a.save()
        val held = assertNotNull(a.beginSync())
        owner = 654321
        assertNull(a.applySync(held, snapshot(held), scopes, books))
        assertEquals(123456, store("a").read()?.owner)
        demo.active.value = true
        assertNull(a.beginSync())
    }

    @Test fun lastRevocationDropsPendingChangesAndLeavesBothTheFileAndNewEditsLocal() = runTest(dispatcher) {
        val a = phone()
        a.sync()
        a.save()
        val get = assertNotNull(a.beginSync())
        val pending = assertNotNull(a.applySync(get, snapshot(get), scopes, books))
        val stale = snapshot(pending)
        generation = null
        a.sync()
        assertNull(a.applySync(pending, stale, scopes, books))
        assertEquals(total.formula, a.observe().first().single().formula)
        assertEquals(AppResult.Success(Unit), a.changeTotal(scope, row, other, null))
        assertNull(store("a").read()?.sync)
        phone().sync()
        assertEquals(other.formula, phone().observe().first().single().formula)
        assertTrue(entries.isEmpty())
    }

    @Test fun neitherAnOwnerlessFileNorADuplicateIsuCanSeedTheAgent() = runTest(dispatcher) {
        val a = phone()
        a.save()
        val original = assertNotNull(store("a").read())
        store("b").write(original.copy(owner = null))
        assertNull(phone("b").beginSync())
        val duplicate = SheetGrid(grid.rows + listOf(grid.rows.last()))
        val ambiguous = mapOf(url.spreadsheetId to SheetWorkbook(url, listOf(SheetTabGrid(tab, duplicate))))
        val get = assertNotNull(a.beginSync())
        assertNull(a.applySync(get, snapshot(get), scopes, ambiguous, SheetSyncMode.FIRST_AGENT))
        assertTrue(entries.isEmpty())
        assertEquals(original.connections, store("a").read()?.connections)
    }

    @Test fun offlineTotalChangesRetainTheConfirmedDisconnectAcrossRestarts() = runTest(dispatcher) {
        val a = phone()
        a.save()
        a.sync()
        assertEquals(1L, revision)
        assertEquals(AppResult.Success(Unit), a.changeTotal(scope, row, other, null))
        assertEquals(AppResult.Success(Unit), phone().changeTotal(scope, row, total, null))
        phone().disconnect(scope)
        phone().sync()
        assertTrue(entries.isEmpty())
        assertEquals(2L, revision)
    }

    @Test fun disconnectDuringAConfirmedEditTakesPrecedenceOverItsLateResponse() = runTest(dispatcher) {
        val a = phone()
        a.save()
        a.sync()
        assertEquals(AppResult.Success(Unit), a.changeTotal(scope, row, other, null))
        val get = assertNotNull(a.beginSync())
        val pending = assertNotNull(a.applySync(get, snapshot(get), scopes, books))
        a.disconnect(scope)
        send(pending)
        assertNull(a.applySync(pending, snapshot(pending), scopes, books))
        phone().sync()
        assertTrue(entries.isEmpty())
        assertTrue(phone().observe().first().isEmpty())
    }

    @Test fun aNewRowDoesNotInheritTheOldReceipt() = runTest(dispatcher) {
        val a = phone()
        a.save()
        a.sync()
        for (replacement in listOf(
            row.copy(key = "654321"), row.copy(kind = KeyKind.NAME, key = "Synthetic Student"),
            row.copy(keyColumn = 2), row.copy(occurrence = 1),
        )) {
            val until = phone("replacement")
            until.clearSessionData()
            until.sync(SheetSyncMode.RESTORE)
            assertEquals(AppResult.Success(Unit), until.changeTotal(scope, replacement, other, null))
            until.disconnect(scope)
            until.sync()
            assertTrue(key in entries)
            assertEquals(1L, revision)
        }
    }

    @Test fun anAmbiguousEditAndAnUnconfirmedFirstWriteCannotDeleteRemoteChoices() = runTest(dispatcher) {
        val a = phone()
        a.save()
        val get = assertNotNull(a.beginSync())
        val first = assertNotNull(a.applySync(get, snapshot(get), scopes, books))
        a.disconnect(scope)
        send(first)
        assertNull(a.applySync(first, snapshot(first), scopes, books))
        phone().sync()
        assertTrue(key in entries)

        val b = phone("b")
        b.sync(SheetSyncMode.RESTORE)
        assertEquals(AppResult.Success(Unit), b.changeTotal(scope, row, other, null))
        val duplicate = SheetGrid(grid.rows + listOf(grid.rows.last()))
        val ambiguous = mapOf(url.spreadsheetId to SheetWorkbook(url, listOf(SheetTabGrid(tab, duplicate))))
        val check = assertNotNull(b.beginSync())
        assertNull(b.applySync(check, snapshot(check), scopes, ambiguous))
        phone("b").disconnect(scope)
        phone("b").sync()
        assertEquals(1L, revision)
        assertTrue(key in entries)
    }

    @Test fun missingWorkbookDefersTheFirstImportAcrossRestart() = runTest(dispatcher) {
        val a = phone()
        a.save()
        val get = assertNotNull(a.beginSync())
        assertNull(a.applySync(get, snapshot(get), scopes, emptyMap()))
        assertTrue(entries.isEmpty())
        phone().sync()
        assertEquals(setOf(key), entries.keys)
        assertEquals(1L, revision)
    }

    @Test fun aPartialFirstBatchCanVerifyTheOtherWorkbookLater() = runTest(dispatcher) {
        val a = phone()
        val url2 = GoogleSheetUrl(url.spreadsheetId + "-other", 42)
        val both = books + (url2.spreadsheetId to SheetWorkbook(url2, listOf(SheetTabGrid(tab, grid))))
        a.save()
        assertEquals(AppResult.Success(Unit), a.connect(second, url2.tabUrl(42), row, total, null))
        a.sync()
        assertEquals(setOf(key), entries.keys)
        val restarted = phone()
        val get = assertNotNull(restarted.beginSync())
        val next = assertNotNull(restarted.applySync(get, snapshot(get), scopes, both))
        send(next)
        assertNull(restarted.applySync(next, snapshot(next), scopes, both))
        assertEquals(scopes.keys, entries.keys)
        assertEquals(2L, revision)
    }

    @Test fun anotherPhonesRemovalCannotBeUndoneByALateWorkbook() = runTest(dispatcher) {
        val a = phone()
        a.save()
        val get = assertNotNull(a.beginSync())
        assertNull(a.applySync(get, snapshot(get), scopes, emptyMap()))
        val b = phone("b")
        b.save()
        b.sync()
        b.disconnect(scope)
        b.sync()
        assertEquals(2L, revision)
        phone().sync()
        assertTrue(entries.isEmpty())
        assertEquals("66", phone().observe().first().single().value)
    }

    @Test fun restoreAtRevisionZeroDoesNotConsumeTheFirstImport() = runTest(dispatcher) {
        val a = phone()
        a.save()
        a.sync(SheetSyncMode.RESTORE)
        assertTrue(entries.isEmpty())
        phone().sync()
        assertEquals(setOf(key), entries.keys)
        assertEquals(1L, revision)
    }

    @Test fun aMissingWorkbookCannotBlockOrLoseAnotherEdit() = runTest(dispatcher) {
        val a = phone()
        val secondUrl = GoogleSheetUrl(url.spreadsheetId + "-other", 42)
        val later = mapOf(secondUrl.spreadsheetId to SheetWorkbook(secondUrl, listOf(SheetTabGrid(tab, grid))))
        val both = books + later
        a.sync()
        a.save()
        assertEquals(AppResult.Success(Unit), a.connect(second, secondUrl.tabUrl(42), row, total, null))
        val get = assertNotNull(a.beginSync())
        val lost = assertNotNull(a.applySync(get, snapshot(get), scopes, both))
        assertEquals(key, lost.write?.edit?.key)

        // The first conditional PUT did not reach Backend. A later GET sees the
        // same revision, but this time only the second workbook is available.
        phone().sync(workbooks = later)
        assertEquals(setOf(SheetSyncKey(second.subjectId, second.periodKey)), entries.keys)
        assertEquals(1L, revision)
        phone().sync(workbooks = both)
        assertEquals(scopes.keys, entries.keys)
        assertEquals(2L, revision)
    }

    @Test fun aLateFirstPutCanWinWhileTheSecondIsInFlightWithoutLosingTheSecond() = runTest(dispatcher) {
        val a = phone()
        val secondUrl = GoogleSheetUrl(url.spreadsheetId + "-other", 42)
        val later = mapOf(secondUrl.spreadsheetId to SheetWorkbook(secondUrl, listOf(SheetTabGrid(tab, grid))))
        val both = books + later
        a.sync()
        a.save()
        a.connect(second, secondUrl.tabUrl(42), row, total, null)
        val original = assertNotNull(a.beginSync())
        val firstPut = assertNotNull(a.applySync(original, snapshot(original), scopes, both))
        val read = assertNotNull(a.beginSync())
        val secondPut = assertNotNull(a.applySync(read, snapshot(read), scopes, later))
        assertEquals(firstPut.write?.ifMatch, secondPut.write?.ifMatch)
        assertEquals(second.subjectId, secondPut.write?.edit?.key?.subjectId)
        send(firstPut)
        // The second write received a conflict; restart and read both subjects again.
        phone().sync(workbooks = both)
        assertEquals(scopes.keys, entries.keys)
        assertEquals(2L, revision)
    }

    @Test fun anEditOfTheFirstImportedSubjectDoesNotDropAnotherDeferredSubject() = runTest(dispatcher) {
        val a = phone()
        val secondUrl = GoogleSheetUrl(url.spreadsheetId + "-other", 42)
        val both = books + (secondUrl.spreadsheetId to SheetWorkbook(secondUrl, listOf(SheetTabGrid(tab, grid))))
        a.save()
        assertEquals(AppResult.Success(Unit), a.connect(second, secondUrl.tabUrl(42), row, total, null))
        a.sync()
        assertEquals(setOf(key), entries.keys)
        assertEquals(AppResult.Success(Unit), a.changeTotal(scope, row, other, null))
        a.sync()
        assertEquals(2L, revision)

        phone().sync(workbooks = both)
        assertEquals(scopes.keys, entries.keys)
        assertEquals(3L, revision)
    }

    @Test fun aBackgroundReadDoesNotGiveAnOwnerlessFileAConfirmedOwner() = runTest(dispatcher) {
        phone().save()
        val original = assertNotNull(store("a").read())
        store("b").write(original.copy(owner = null))
        val b = phone("b")
        assertNull(b.beginSync())
        b.refresh(scope)
        assertNull(b.beginSync())
        assertNull(phone("b").beginSync())
        b.save() // An explicit replacement of the only remaining legacy row is new data.
        phone("b").sync()
        assertEquals(setOf(key), entries.keys)
    }

    @Test fun failedAtomicMoveNeverReleasesAWritableAttempt() = runTest(dispatcher) {
        val a = phone()
        a.sync()
        a.save()
        val previous = store("a").read()
        val get = assertNotNull(a.beginSync())
        failCommit = true
        assertNull(a.applySync(get, snapshot(get), scopes, books))
        assertEquals(previous, store("a").read())
        assertTrue(entries.isEmpty())
        failCommit = false
        phone().sync()
        assertEquals(1L, revision)
    }
}
