package dev.alllexey.itmowidgets.feature.recordbook.data.sheets

import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.testing.noDemo
import dev.alllexey.itmowidgets.feature.recordbook.MainDispatcherRule
import dev.alllexey.itmowidgets.feature.recordbook.MutableClock
import dev.alllexey.itmowidgets.feature.recordbook.blockingIoAppDispatchers
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkEventKind
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.StudyHalf
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RowSearch
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetCell
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetCellRef
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetChange
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetCheck
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetColumnRef
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetFixtures
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetFormula
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetInspection
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetReading
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetScore
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetStatus
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTotalPick
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTotals
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.TotalChoice
import io.ktor.http.Url
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SheetScoresRepositoryImplTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** The fake network holds a request on a blocked thread; see [blockingIoAppDispatchers]. */
    private val dispatchers = blockingIoAppDispatchers(mainDispatcherRule.dispatcher)

    @get:Rule val temporary = TemporaryFolder()

    private val id = "1TestSheetIdForUnitTests_0123456789-abc"
    private val url = "https://docs.google.com/spreadsheets/d/$id/edit#gid=22"
    private val scope = ResourceScope(1, "Тестовый предмет", "2026-1")
    private val directory by lazy { File(temporary.root, "sheet_scores") }
    private val store get() = SheetScoresFileStore(directory.toOkioPath(), FileSystem.SYSTEM)
    private val clock = MutableClock(Instant.parse("2026-09-07T09:00:00Z"))
    private var isu: Int? = 123456
    private val users = object : CurrentUserProvider {
        override suspend fun getCurrentUser() = isu?.let { CurrentUser(it, "Тестов Тест Тестович", null) }
    }

    private val server = MockWebServer()
    private var tabsPage: () -> MockResponse = { html("tabs_htmlview.html") }
    private val tabs = mutableMapOf(
        "0" to { csvText("ИСУ,ФИО,Группа\n") },
        "11" to { csv("roster.csv") },
        "22" to { csv("grades_multiheader.csv") },
        "33" to { csv("name_only.csv") },
    )
    private val requests: MutableList<String> = Collections.synchronizedList(mutableListOf())
    /** When set, a tab download takes its answer, announces itself through [held] and waits on it. */
    @Volatile private var gate: CountDownLatch? = null
    @Volatile private var held = CountDownLatch(1)

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!
                requests += request.path!!
                return when {
                    path.encodedPath.endsWith("/htmlview") -> tabsPage()
                    path.encodedPath.endsWith("/export") -> {
                        val response = tabs[path.queryParameter("gid")]?.invoke() ?: MockResponse().setResponseCode(404)
                        gate?.let { held.countDown(); it.await(10, TimeUnit.SECONDS) }
                        response
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
    }

    @After fun stop() {
        gate?.countDown()
        server.shutdown()
    }

    @Test
    fun `the demo shows its connected total and downloads nothing`() = runTest {
        val repository = repository(FakeDemoMode(active = true))

        val scores = repository.observe().first()
        val inspection = repository.inspect(url)

        assertEquals("64", scores.single().value)
        assertEquals(SheetInspection.Failed(SheetStatus.NETWORK), inspection)
        repository.disconnect(scope)
        assertEquals(SheetCheck(emptyList(), emptyList()), repository.check(StudyHalf(2026, 1)))
        assertTrue(requests.isEmpty())
        assertFalse(directory.exists())
    }

    private fun repository(demo: DemoMode = noDemo()) = SheetScoresRepositoryImpl(
        PublicSheetClient(publicSheetHttpClient(publicSheetEngine()), Url(server.url("/").toString()), demo, dispatchers), store, users, clock,
        FixedAcademicTime(), demo,
        dispatchers = dispatchers,
    )

    private fun html(name: String) = MockResponse().setHeader("Content-Type", "text/html; charset=utf-8").setBody(SheetFixtures.text(name))
    private fun csvText(text: String) = MockResponse().setHeader("Content-Type", "text/csv; charset=utf-8").setBody(text)
    private fun csv(name: String) = csvText(SheetFixtures.text(name))

    /** The grades tab with [transform] applied to its rows. */
    private fun grades(transform: (List<List<String>>) -> List<List<String>>): MockResponse =
        csvText(transform(SheetFixtures.csv("grades_multiheader.csv").rows).joinToString("\n") { row ->
            row.joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" }
        })

    private fun withOwnTotal(value: String) = grades { rows -> rows.mapIndexed { i, row -> if (i == 5) row.take(11) + value + row.drop(12) else row } }

    private suspend fun SheetScoresRepositoryImpl.connectGrades(target: ResourceScope = scope): SheetScore {
        val ready = inspect(url) as SheetInspection.Ready
        val match = (ready.search as RowSearch.Found).matches.single { it.tab.gid == 22L }
        val tab = ready.workbook.tabs.single { it.tab.gid == 22L }
        val total = SheetTotals.decide(listOf(tab), listOf(match))!!.total
        assertEquals(AppResult.Success(Unit), connect(target, url, match, pick(total, TotalChoice.AUTO), linkId = null))
        return observe().first().single { it.scope == target }
    }

    private fun pick(cell: SheetCell, choice: TotalChoice) = SheetTotalPick(
        SheetFormula.Direct(SheetCellRef(cell.tab.gid, SheetColumnRef(cell.headerPath, cell.column))),
        choice,
        SheetReading(cell.value.ifEmpty { null }, SheetStatus.OK),
    )

    @Test fun `inspect downloads every tab, the link's tab first, and finds the own row`() = runTest {
        val ready = repository().inspect(url) as SheetInspection.Ready

        assertEquals(listOf(22L, 0L, 11L, 33L), ready.workbook.tabs.map { it.tab.gid })
        assertEquals(listOf("P3110", "All"), (ready.search as RowSearch.Found).matches.map { it.tab.name })
    }

    @Test fun `a sign-in page instead of the tab list is closed`() = runTest {
        tabsPage = { MockResponse().setResponseCode(302).setHeader("Location", "/v3/signin/identifier") }

        assertEquals(SheetInspection.Failed(SheetStatus.CLOSED), repository().inspect(url))
    }

    @Test fun `a lost tab fails the inspection as no connection`() = runTest {
        tabs["11"] = { MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST) }

        assertEquals(SheetInspection.Failed(SheetStatus.NETWORK), repository().inspect(url))
    }

    @Test fun `too large tabs are skipped and all of them are too large`() = runTest {
        val tooLarge = { csvText("a").setHeader("Content-Length", PublicSheetClient.MAX_BYTES + 1L) }
        tabs["33"] = tooLarge

        val ready = repository().inspect(url) as SheetInspection.Ready
        assertEquals(listOf(22L, 0L, 11L), ready.workbook.tabs.map { it.tab.gid })

        tabs.keys.toList().forEach { tabs[it] = tooLarge }
        assertEquals(SheetInspection.Failed(SheetStatus.TOO_LARGE), repository().inspect(url))
    }

    @Test fun `a connection is stored for the account with its value as the baseline`() = runTest {
        val repository = repository()

        val score = repository.connectGrades()

        assertEquals("66,3", score.value)
        assertEquals("66,3", score.baseline)
        assertEquals(score.connectedAt, score.editedAt)
        assertTrue(score.tracked)
        assertEquals(SheetStatus.OK, score.status)
        assertEquals(22L, score.tabGid)
        assertEquals(SheetFormula.Direct(SheetCellRef(22, SheetColumnRef("ИТОГО баллов", 11))), score.formula)
        val stored = store.read()!!
        assertEquals(123456, stored.owner)
        assertEquals(listOf(score), stored.connections.map { it.toModel() })
    }

    @Test fun `refresh stores the new value and moves the baseline without news`() = runTest {
        val repository = repository()
        repository.connectGrades()
        tabs["22"] = { withOwnTotal("70") }
        clock.now += 1.hours

        repository.refresh(scope)

        val score = repository.observe().first().single()
        assertEquals("70", score.value)
        assertEquals("70", score.baseline)
        assertEquals(clock.now(), score.updatedAt)
        assertEquals(score.connectedAt, score.editedAt)
        assertEquals(SheetCheck(emptyList(), emptyList()), repository.check(StudyHalf(2026, 1)))
    }

    @Test fun `refresh finds a moved row and keeps the value when the column or the network is gone`() = runTest {
        val repository = repository()
        val connected = repository.connectGrades()
        tabs["22"] = { grades { rows -> rows.take(4) + rows.drop(4).reversed() } }

        repository.refresh(scope)
        assertEquals("66,3", repository.observe().first().single().value)

        tabs["22"] = { grades { rows -> rows.map { it.take(10) } } }
        repository.refresh(scope)
        assertEquals(SheetStatus.COLUMN_NOT_FOUND, repository.observe().first().single().status)
        assertEquals("66,3", repository.observe().first().single().value)

        tabs["22"] = { MockResponse().setResponseCode(503) }
        clock.now += 1.hours
        repository.refresh(scope)
        val failed = repository.observe().first().single()
        assertEquals(SheetStatus.NETWORK, failed.status)
        assertEquals("66,3", failed.value)
        assertEquals(connected.updatedAt, failed.updatedAt)
        assertEquals(connected.editedAt, failed.editedAt)
    }

    @Test fun `a computed total reads every tab it names and keeps the official total beside it`() = runTest {
        val repository = repository()
        val ready = repository.inspect(url) as SheetInspection.Ready
        val match = (ready.search as RowSearch.Found).matches.single { it.tab.gid == 22L }
        val sum = SheetFormula.sum(listOf(SheetCellRef(22, SheetColumnRef("КР Итог · Min = 4", 10)), SheetCellRef(11, SheetColumnRef("", 2))))
        val official = SheetFormula.Direct(SheetCellRef(22, SheetColumnRef("ИТОГО баллов", 11)))
        val total = SheetTotalPick(sum, TotalChoice.AI, SheetReading("12", SheetStatus.OK, official = "66,3"), official, "Сумма")
        repository.connect(scope, url, match, total, linkId = "link-1")
        tabs["22"] = { withOwnTotal("70") }
        requests.clear()

        repository.refresh(scope)

        val score = repository.observe().first().single()
        assertEquals(listOf("22", "11"), requests.map { Url("http://x$it").parameters["gid"] })
        // The roster's group column is text, so the sum has no value and keeps no guessed number.
        assertNull(score.value)
        assertEquals("12", score.baseline)
        assertEquals("70", score.officialValue)
        assertEquals(TotalChoice.AI, score.choice)
        assertEquals(listOf(score), store.read()!!.connections.map { it.toModel() })
    }

    @Test fun `a background check reports a changed total of the half-year only`() = runTest {
        val repository = repository()
        repository.connectGrades()
        val previous = ResourceScope(2, "Тестовый предмет прошлого года", "2025-2")
        repository.connectGrades(previous)
        tabs["22"] = { withOwnTotal("70") }
        requests.clear()

        val check = repository.check(StudyHalf(2026, 1))

        assertEquals(SheetCheck(listOf(SheetChange(scope, MarkEventKind.MARK_CHANGED)), emptyList()), check)
        assertEquals(1, requests.size)
        assertEquals("66,3", repository.observe().first().single { it.scope == previous }.value)
    }

    @Test fun `an untracked connection only takes the baseline and is tracked again`() = runTest {
        val repository = repository()
        repository.connectGrades()
        repository.untrack()
        assertFalse(repository.observe().first().single().tracked)
        tabs["22"] = { withOwnTotal("70") }

        assertEquals(SheetCheck(emptyList(), emptyList()), repository.check(StudyHalf(2026, 1)))
        assertTrue(repository.observe().first().single().tracked)

        tabs["22"] = { withOwnTotal("75") }
        assertEquals(listOf(SheetChange(scope, MarkEventKind.MARK_CHANGED)), repository.check(StudyHalf(2026, 1)).changes)
    }

    @Test fun `a network failure in the check is an error`() = runTest {
        val repository = repository()
        repository.connectGrades()
        tabs["22"] = { MockResponse().setResponseCode(503) }

        assertEquals(SheetCheck(emptyList(), listOf(AppError.Network)), repository.check(StudyHalf(2026, 1)))
    }

    @Test fun `a reading for a disconnected or replaced connection is dropped`() = runTest {
        val repository = repository()
        repository.connectGrades()
        tabs["22"] = { withOwnTotal("70") }
        gate = CountDownLatch(1)

        val refresh = async { repository.refresh(scope) }
        runCurrent()
        assertTrue(held.await(10, TimeUnit.SECONDS))
        repository.disconnect(scope)
        gate!!.countDown()
        refresh.await()
        assertEquals(emptyList<SheetScore>(), repository.observe().first())

        gate = null
        tabs["22"] = { csv("grades_multiheader.csv") }
        repository.connectGrades()
        tabs["22"] = { withOwnTotal("70") }
        held = CountDownLatch(1)
        val release = CountDownLatch(1)
        gate = release
        val again = async { repository.refresh(scope) }
        runCurrent()
        assertTrue(held.await(10, TimeUnit.SECONDS))
        gate = null
        tabs["22"] = { csv("grades_multiheader.csv") }
        clock.now += 1.minutes
        val reconnected = repository.connectGrades()
        release.countDown()
        again.await()
        assertEquals(listOf(reconnected), repository.observe().first())
        assertEquals("66,3", store.read()!!.connections.single().value)
    }

    /** Capture the old response, make another change, then let the pending call finish. */
    private suspend fun <T> TestScope.delayed(call: suspend () -> T, meanwhile: suspend () -> Unit): T {
        val release = CountDownLatch(1)
        gate = release
        val pending = async { call() }
        try {
            runCurrent()
            assertTrue(held.await(10, TimeUnit.SECONDS))
            gate = null
            meanwhile()
        } finally {
            release.countDown()
        }
        return pending.await()
    }

    @Test fun `a late check cannot replace an identical reconnection in the same millisecond`() = runTest {
        val repository = repository()
        val original = repository.connectGrades()
        tabs["22"] = { withOwnTotal("70") }

        val check = delayed({ repository.check(StudyHalf(2026, 1)) }) {
            tabs["22"] = { csv("grades_multiheader.csv") }
            assertEquals(original, repository.connectGrades())
        }

        assertEquals(SheetCheck(emptyList(), emptyList()), check)
        assertEquals(original, repository.observe().first().single())
        assertEquals("66,3", store.read()!!.connections.single().baseline)
    }

    @Test fun `a late refresh cannot replace a new baseline of the same column with another key column`() = runTest {
        val repository = repository()
        val original = repository.connectGrades()
        val ready = repository.inspect(url) as SheetInspection.Ready
        val match = (ready.search as RowSearch.Found).matches.single { it.tab.gid == 22L }
        val row = match.copy(keyColumn = match.keyColumn + 1)
        val total = SheetTotalPick(original.formula, TotalChoice.MANUAL, SheetReading("85", SheetStatus.OK))
        tabs["22"] = { withOwnTotal("70") }

        delayed({ repository.refresh(scope) }) {
            assertEquals(AppResult.Success(Unit), repository.changeTotal(scope, row, total, "link-2"))
        }

        val current = repository.observe().first().single()
        assertEquals("85", current.baseline)
        assertEquals(row.keyColumn, current.keyColumn)
        assertEquals(current, store.read()!!.connections.single().toModel())
    }

    @Test fun `a late check cannot overwrite a newer refresh or notify an already viewed change`() = runTest {
        val repository = repository()
        val original = repository.connectGrades()
        tabs["22"] = { withOwnTotal("70") }
        val check = delayed({ repository.check(StudyHalf(2026, 1)) }) {
            tabs["22"] = { withOwnTotal("78") }
            repository.refresh(scope)
        }

        assertEquals(SheetCheck(emptyList(), emptyList()), check)
        assertEquals(original.copy(value = "78", baseline = "78"), store.read()!!.connections.single().toModel())
    }

    @Test fun `a check reports only the connections still current after the last download`() = runTest {
        val repository = repository()
        val second = scope.copy(subjectId = 2)
        repository.connectGrades()
        repository.connectGrades(second)
        requests.clear()
        val release = CountDownLatch(1)
        tabs["22"] = {
            if (requests.size == 2) gate = release
            withOwnTotal("70")
        }
        val check = async(dispatchers.io) { repository.check(StudyHalf(2026, 1)) }
        try {
            assertTrue(held.await(10, TimeUnit.SECONDS))
            repository.disconnect(scope)
        } finally {
            release.countDown()
        }

        assertEquals(listOf(SheetChange(second, MarkEventKind.MARK_CHANGED)), check.await().changes)
    }

    @Test fun `a late check cannot undo a tracking reset`() = runTest {
        val repository = repository()
        val original = repository.connectGrades()
        tabs["22"] = { withOwnTotal("70") }

        val check = delayed({ repository.check(StudyHalf(2026, 1)) }) { repository.untrack() }

        assertEquals(SheetCheck(emptyList(), emptyList()), check)
        assertEquals(original.copy(tracked = false), store.read()!!.connections.single().toModel())
    }

    @Test fun `an inspection of the previous account does not open its workbook`() = runTest {
        val repository = repository()
        tabsPage = {
            gate?.let { held.countDown(); it.await(10, TimeUnit.SECONDS) }
            html("tabs_htmlview.html")
        }

        val result = delayed({ repository.inspect(url) }) { repository.clearSessionData() }

        assertTrue(result is SheetInspection.Failed)
        assertEquals(1, requests.size)
    }

    @Test fun `a late check cannot move a sheet into another account`() = runTest {
        val repository = repository()
        repository.connectGrades()
        val original = store.read()
        tabs["22"] = { withOwnTotal("70") }

        val check = delayed({ repository.check(StudyHalf(2026, 1)) }) { isu = 654321 }

        assertEquals(SheetCheck(emptyList(), emptyList()), check)
        assertEquals(original, store.read())
        assertTrue(repository.observe().first().isEmpty())
    }

    @Test fun `a late error in demo mode neither schedules a retry nor changes the real file`() = runTest {
        val demo = FakeDemoMode()
        val repository = repository(demo)
        repository.connectGrades()
        val original = store.read()
        tabs["22"] = { MockResponse().setResponseCode(503) }

        val check = delayed({ repository.check(StudyHalf(2026, 1)) }) { demo.active.value = true }

        assertEquals(SheetCheck(emptyList(), emptyList()), check)
        assertEquals(original, store.read())
    }

    @Test fun `a session cleared during a download writes nothing`() = runTest {
        val repository = repository()
        repository.connectGrades()
        tabs["22"] = { withOwnTotal("70") }
        val release = CountDownLatch(1)
        gate = release

        val check = async { repository.check(StudyHalf(2026, 1)) }

        runCurrent()
        assertTrue(held.await(10, TimeUnit.SECONDS))
        repository.clearSessionData()
        release.countDown()

        assertEquals(emptyList<SheetChange>(), check.await().changes)
        assertFalse(File(directory, "state.json").exists())
        assertEquals(emptyList<SheetScore>(), repository.observe().first())
    }

    @Test fun `another account's file and a corrupt file give no connections`() = runTest {
        repository().connectGrades()
        isu = 654321

        assertEquals(emptyList<SheetScore>(), repository().observe().first())
        assertFalse(directory.exists())

        directory.mkdirs()
        File(directory, "state.json").writeText("{broken")
        assertEquals(emptyList<SheetScore>(), repository().observe().first())
    }

    @Test fun `another total keeps the connection time and takes its value as the baseline`() = runTest {
        val repository = repository()
        val connected = repository.connectGrades()
        clock.now += 1.hours
        val ready = repository.inspect(url) as SheetInspection.Ready
        val match = (ready.search as RowSearch.Found).matches.single { it.tab.gid == 22L }
        val grade = SheetTotals.cells(ready.workbook.tabs.single { it.tab.gid == 22L }, match).single { it.column == 12 }

        assertEquals(AppResult.Success(Unit), repository.changeTotal(scope, match, pick(grade, TotalChoice.MANUAL), "link-1"))

        val score = repository.observe().first().single()
        assertEquals(SheetFormula.Direct(SheetCellRef(22, SheetColumnRef("Оценка · 60-100", 12))), score.formula)
        assertEquals(TotalChoice.MANUAL, score.choice)
        assertEquals("link-1", score.linkId)
        assertEquals("5A", score.value)
        assertEquals("5A", score.baseline)
        assertEquals(connected.connectedAt, score.connectedAt)
        assertEquals(clock.now(), score.updatedAt)
        assertEquals(clock.now(), score.editedAt)
        clock.now += 1.hours
        repository.check(StudyHalf(2026, 1))
        repository.untrack()
        val restored = repository().observe().first().single()
        assertEquals(clock.now(), restored.updatedAt)
        assertEquals(score.editedAt, restored.editedAt)
        assertNull(ResourceScope(9, "x", "2026-1").let { s -> repository.observe().first().firstOrNull { it.scope == s } })
    }
}
