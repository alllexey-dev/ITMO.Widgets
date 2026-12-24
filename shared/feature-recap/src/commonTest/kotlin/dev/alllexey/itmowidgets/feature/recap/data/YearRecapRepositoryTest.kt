package dev.alllexey.itmowidgets.feature.recap.data

import dev.alllexey.itmowidgets.client.recap.Recap
import dev.alllexey.itmowidgets.client.recap.RecapApi
import dev.alllexey.itmowidgets.client.recap.RecapMe
import dev.alllexey.itmowidgets.client.recap.RecapTotals
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.debug.DebugBuild
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.feature.recap.data.backend.BackendRecapSource
import dev.alllexey.itmowidgets.feature.recap.data.demo.DemoRecap
import dev.alllexey.itmowidgets.feature.recap.data.page.RecapYearHarness
import dev.alllexey.itmowidgets.feature.recap.domain.RecapPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

@OptIn(ExperimentalCoroutinesApi::class)
class YearRecapRepositoryTest : RecapYearHarness() {

    private val files = FakeFileSystem()
    private var recap = Recap(visible = true, me = RecapMe(42, 12, emptyList(), emptyList()), totals = RecapTotals(700, 80))
    private var asked = 0

    @Test
    fun theStudentGetsTheirOwnYearOnThePageOfTheSite() = runTest {
        val repository = repository()
        assertEquals(listOf(false, true), offeredBy(repository))

        repository.prepare()
        val (itmo, backend) = requests to asked
        val page = pageOf(repository)
        assertEquals("https://widgets.alllexey.dev/recap/2026/", page.url)
        val year = Json.parseToJsonElement(page.data).jsonObject
        val student = year.getValue("student").jsonObject
        assertEquals(1, student.getValue("lessons").jsonArray.size)
        assertEquals(42, student.getValue("widgets").jsonObject.getValue("rank").jsonPrimitive.int)
        assertEquals(700, year.getValue("all").jsonObject.getValue("students").jsonPrimitive.int)
        // What the card has collected opens at once, and Backend has answered both questions together.
        assertEquals(itmo to backend, requests to asked)
        assertEquals(1, asked)
    }

    @Test
    fun theRecapIsNotOfferedUntilItIsSwitchedOn() = runTest {
        recap = Recap(visible = false)
        assertEquals(listOf(false), offeredBy(repository()))
    }

    @Test
    fun theDemoHasTheInventedYearAndAsksNobody() = runTest {
        demo.active.value = true
        val repository = repository(debug = true)

        assertEquals(listOf(true), offeredBy(repository))
        repository.prepare()
        val page = pageOf(repository)
        assertEquals("http://localhost:8847/app/index.html", page.url)
        assertEquals(DemoRecap.year, page.data)
        assertEquals("RecapPage", page.toString())
        assertEquals(0 to 0, requests to asked)
    }

    @Test
    fun aYearWithNothingInItTakesTheOfferAway() = runTest {
        nothing = true
        val repository = repository()
        val seen = mutableListOf<Boolean>()
        val watching = launch { repository.observeOffered().collect { seen += it } }
        runCurrent()
        repository.prepare()
        runCurrent()
        watching.cancel()

        assertEquals(listOf(false, true, false), seen)
        assertEquals(AppResult.Failure(AppError.NotFound), repository.page())
        // Nor on the next start.
        assertEquals(listOf(false), offeredBy(repository()))
    }

    @Test
    fun nothingWithAGapMayStillComeAndIsNotTakenForAnEmptyYear() = runTest {
        nothing = true
        failing += "actual.itmo.su"
        val repository = repository()

        assertIs<AppResult.Failure>(repository.page())
        assertEquals(true, offeredBy(repository).last())
    }

    @Test
    fun withoutTheScheduleThePageSaysWhy() = runTest {
        failing += "/api/schedule/schedule/personal"
        assertIs<AppResult.Failure>(repository().page())
    }

    private suspend fun pageOf(repository: YearRecapRepository): RecapPage =
        assertIs<AppResult.Success<RecapPage>>(repository.page()).value

    /** What the card sees until nothing more happens. */
    private fun TestScope.offeredBy(repository: YearRecapRepository): List<Boolean> {
        val seen = mutableListOf<Boolean>()
        val watching = launch { repository.observeOffered().collect { seen += it } }
        runCurrent()
        watching.cancel()
        runCurrent()
        return seen
    }

    /** A new repository over the same files: a restart of the app. */
    private fun TestScope.repository(debug: Boolean = false): YearRecapRepository {
        val io = StandardTestDispatcher(testScheduler)
        val dispatchers = AppDispatchers(io, io, io)
        val api = object : RecapApi {
            override suspend fun recap2026(): Recap {
                asked++
                return recap
            }
        }
        val file = AtomicTextFile("/no-backup/recap-shown".toPath(), files)
        val backend = BackendRecapSource(api, FakeBackendGate(optedIn = true, demo = demo), demo, file, clock, dispatchers)
        return YearRecapRepository(demo, DebugBuild(debug), backend, builder(backend), dispatchers)
    }
}
