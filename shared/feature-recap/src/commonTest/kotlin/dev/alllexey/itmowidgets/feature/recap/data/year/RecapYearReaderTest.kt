package dev.alllexey.itmowidgets.feature.recap.data.year

import dev.alllexey.itmoapi.itmoid.TokenSet
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.errorOrNull
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

class RecapYearReaderTest {

    private val asked = mutableListOf<String>()
    private val failing = mutableSetOf<String>()
    private var offline = false

    @Test
    fun theYearIsAskedOnceAndOnlyItsSemesters() = runTest {
        val year = reader().read()

        assertEquals(1, year.lessons.valueOrNull()?.size)
        assertEquals(listOf(YearGrade("Физика", 90.0, 1), YearGrade("Физика", 90.0, 2), YearGrade("Физика", 90.0, 3)), year.grades.valueOrNull())
        assertEquals(YearSport(20, listOf("Йога" to 2), 0), year.sport.valueOrNull())
        assertEquals(
            setOf(
                "/api/schedule/schedule/personal?date_start=2026-01-01&date_end=2026-12-23",
                "/api/record_book/specializations",
                "/api/record_book/77/1", "/api/record_book/77/2", "/api/record_book/77/3",
                "/api/sport/semesters/list",
                "/api/sport/personal/score?semester_id=8", "/api/sport/personal/score?semester_id=9",
            ),
            asked.toSet(),
        )
        assertEquals(asked.toSet().size, asked.size)
    }

    @Test
    fun aPartThatFailedDoesNotHideTheOthers() = runTest {
        failing += "/api/record_book/77/2"
        val year = reader().read()

        assertIs<AppResult.Failure>(year.grades)
        assertEquals(1, year.lessons.valueOrNull()?.size)
        assertEquals(20, year.sport.valueOrNull()?.points)
    }

    @Test
    fun offlineEveryPartSaysSo() = runTest {
        offline = true
        val year = reader().read()

        assertEquals(List(3) { AppError.Network }, listOf(year.lessons, year.grades, year.sport).map { it.errorOrNull() })
    }

    @Test
    fun theDemoSendsNothing() = runTest {
        val year = reader(demo = true).read()

        assertEquals(List(3) { AppError.DemoUnavailable }, listOf(year.lessons, year.grades, year.sport).map { it.errorOrNull() })
        assertEquals(emptyList(), asked)
    }

    /** My ITMO on a `MockEngine` with an invented student of the second year. */
    private fun TestScope.reader(demo: Boolean = false): RecapYearReader {
        val io = StandardTestDispatcher(testScheduler)
        val clock = FakeClock(Instant.parse("2026-12-24T09:00:00Z"))
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = io
                addHandler { request ->
                    val path = request.url.encodedPathAndQuery
                    asked += path
                    if (offline) throw IOException("offline")
                    if (path in failing) return@addHandler respondJson("{}", HttpStatusCode.InternalServerError)
                    respondJson(RecapYearFixtures.answer(request.url.encodedPath))
                }
            },
        )
        val storage = object : TokenStorage {
            override suspend fun read() =
                TokenSet("stored-access", clock.now() + 1.days, "stored-refresh", clock.now() + 30.days, "header.payload.signature")

            override suspend fun write(tokens: TokenSet?) = error("Nothing here writes tokens")
        }
        return RecapYearReader(
            MyItmoClient(MyItmoConfiguration.DEFAULT, storage = storage, engine = engine, clock = clock),
            FakeDemoMode(active = demo),
            AppDispatchers(io = io, default = io, main = io),
        )
    }
}
