package dev.alllexey.itmowidgets.feature.recap.data.official

import dev.alllexey.itmoapi.itmoid.TokenSet
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.feature.recap.domain.OfficialRecap
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

@OptIn(ExperimentalCoroutinesApi::class)
class OfficialRecapSourceTest {

    private val all = OfficialRecap(hours = 321, place = 4567, nights = 7, streamStudents = 123, barsTotal = 987.5)

    @Test
    fun theNumbersAreReadOnceAndKept() = runTest {
        val itmo = Itmo(this)

        assertEquals(AppResult.Success(all), itmo.source().read())
        assertEquals(6, itmo.requests.size)
        // After a restart and with the recap taken down.
        itmo.offline = true
        assertEquals(AppResult.Success(all), itmo.source().read())
        assertEquals(6, itmo.requests.size)
    }

    @Test
    fun onlyTheListGetsTheTokenAndNeitherItNorTheAddressIsKept() = runTest {
        val itmo = Itmo(this)

        itmo.source().read()

        val (list, animations) = itmo.requests.partition { it.url.host == "actual.itmo.su" }
        assertEquals("Bearer stored-access", list.single().headers[HttpHeaders.Authorization])
        assertEquals("4.14.0", list.single().headers["x-app-version"])
        assertEquals(5, animations.size)
        assertTrue(animations.all { it.url.host == ANIMATIONS_HOST && it.headers[HttpHeaders.Authorization] == null })
        val kept = itmo.files.read(FILE) { readUtf8() }
        assertFalse(RecapFixtures.KEY in kept || "stored-access" in kept, "The stored file has a secret")
    }

    @Test
    fun aStudentWithoutOneOfThePagesHasNoSuchNumberAndIsNotAskedAgain() = runTest {
        val itmo = Itmo(this)
        itmo.columns -= listOf("nights", "student_bars")

        assertEquals(AppResult.Success(all.copy(nights = null, barsTotal = null)), itmo.source().read())
        assertEquals(4, itmo.requests.size)
        itmo.source().read()
        assertEquals(4, itmo.requests.size)
    }

    @Test
    fun aGapIsAskedAgainAndWhatWasReadStays() = runTest {
        val itmo = Itmo(this)
        itmo.failing += "hours"
        assertEquals(AppResult.Success(all.copy(hours = null)), itmo.source().read())

        itmo.failing.clear()
        itmo.failing += "nights"
        assertEquals(AppResult.Success(all), itmo.source().read())

        itmo.offline = true
        assertEquals(AppResult.Success(all), itmo.source().read())
    }

    @Test
    fun aFailureWithNothingStoredSaysWhy() = runTest {
        val itmo = Itmo(this)
        itmo.offline = true
        assertEquals(AppResult.Failure(AppError.Network), itmo.source().read())

        itmo.offline = false
        itmo.failing += itmo.columns
        assertEquals(AppResult.Failure(AppError.Network), itmo.source().read())

        itmo.listStatus = HttpStatusCode.Unauthorized
        assertEquals(AppResult.Failure(AppError.Unauthorized), itmo.source().read())

        itmo.listStatus = HttpStatusCode.OK
        for (other in listOf("<html>", "<!doctype html><p>", """{"code":500,"result":null}""")) {
            itmo.list = other
            assertEquals(AppResult.Failure(AppError.Unknown()), itmo.source().read(), other)
        }
        assertFalse(itmo.files.exists(FILE))
    }

    @Test
    fun noRecapAtItmoIsAnEmptyAnswerThatIsNotKept() = runTest {
        val itmo = Itmo(this)
        itmo.list = RecapFixtures.relevant(null)

        assertEquals(AppResult.Success(OfficialRecap()), itmo.source().read())
        assertFalse(itmo.files.exists(FILE))
        itmo.list = null
        assertEquals(AppResult.Success(all), itmo.source().read())
    }

    @Test
    fun anAnswerTooLargeIsNotRead() = runTest {
        val itmo = Itmo(this)
        itmo.list = "[" + "0,".repeat(1024 * 1024) + "0]"

        assertEquals(AppResult.Failure(AppError.Unknown()), itmo.source().read())
    }

    @Test
    fun twoReadersAskOnce() = runTest {
        val itmo = Itmo(this)
        val source = itmo.source()

        val both = List(2) { async { source.read() } }.map { it.await() }

        assertEquals(List(2) { AppResult.Success(all) }, both)
        assertEquals(6, itmo.requests.size)
    }

    @Test
    fun anotherAccountGetsItsOwnNumbersAndRemovesTheOldOnes() = runTest {
        val itmo = Itmo(this)
        itmo.source().read()

        itmo.isu = 100002
        itmo.offline = true
        assertEquals(AppResult.Failure(AppError.Network), itmo.source().read())
        assertFalse(itmo.files.exists(FILE))
    }

    @Test
    fun signOutRemovesTheNumbersAndTheOnesOnTheirWay() = runTest {
        val itmo = Itmo(this)
        val source = itmo.source()
        source.read()
        source.clearSessionData()
        assertFalse(itmo.files.exists(FILE))

        val gate = CompletableDeferred<Unit>().also { itmo.gate = it }
        val reading = async { source.read() }
        runCurrent()
        source.clearSessionData()
        gate.complete(Unit)
        reading.await()
        assertFalse(itmo.files.exists(FILE))
    }

    @Test
    fun aBrokenFileIsReadAgainFromItmo() = runTest {
        val itmo = Itmo(this)
        itmo.files.createDirectories(checkNotNull(FILE.parent))
        itmo.files.write(FILE) { writeUtf8("{") }

        assertEquals(AppResult.Success(all), itmo.source().read())
    }

    @Test
    fun theDemoSendsNothing() = runTest {
        val itmo = Itmo(this, demo = true)

        assertEquals(AppResult.Failure(AppError.DemoUnavailable), itmo.source().read())
        assertEquals(emptyList(), itmo.requests)
    }

    @Test
    fun withoutAnAccountNothingIsAsked() = runTest {
        val itmo = Itmo(this)
        itmo.isu = null

        assertEquals(AppResult.Failure(AppError.Unauthorized), itmo.source().read())
        assertNull(itmo.requests.firstOrNull())
    }

    /** ITMO's list and Yandex Cloud's animations on a `MockEngine`, and the device's files that outlive a [source]. */
    private class Itmo(scope: TestScope, demo: Boolean = false) {
        val files = FakeFileSystem()
        val requests = mutableListOf<HttpRequestData>()
        val columns = RecapFixtures.ANIMATIONS.keys.toMutableList()
        val failing = mutableSetOf<String>()
        var list: String? = null
        var listStatus = HttpStatusCode.OK
        var offline = false
        var gate: CompletableDeferred<Unit>? = null
        var isu: Int? = 100001

        private val demoMode = FakeDemoMode(active = demo)
        private val io = StandardTestDispatcher(scope.testScheduler)
        private val dispatchers = AppDispatchers(io = io, default = io, main = io)
        private val clock = FakeClock(Instant.parse("2026-12-24T09:00:00Z"))

        private val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = io
                addHandler { request ->
                    requests += request
                    gate?.await()
                    if (offline) throw IOException("offline: ${request.url}")
                    val column = request.url.parameters["column"]
                    when {
                        request.url.host == "actual.itmo.su" ->
                            respondJson(list ?: RecapFixtures.relevant(columns.map { RecapFixtures.address(it) }), listStatus)
                        column in failing -> respondJson("{}", HttpStatusCode.BadGateway)
                        else -> respondJson(RecapFixtures.ANIMATIONS.getValue(checkNotNull(column)))
                    }
                }
            },
        )

        private val itmo = MyItmoClient(
            MyItmoConfiguration.DEFAULT,
            storage = object : TokenStorage {
                override suspend fun read() =
                    TokenSet("stored-access", clock.now() + 1.days, "stored-refresh", clock.now() + 30.days, "header.payload.signature")

                override suspend fun write(tokens: TokenSet?) = error("Nothing here writes tokens")
            },
            engine = engine,
            clock = clock,
        )

        private val user = object : CurrentUserProvider {
            override suspend fun getCurrentUser() = CurrentUser(isu, null, null)
        }

        fun source() = OfficialRecapSource(
            OfficialRecapClient(officialRecapHttpClient(engine), itmo, demoMode, dispatchers),
            OfficialRecapStore(AtomicTextFile(FILE, files)),
            user,
            dispatchers,
        )
    }

    private companion object {
        val FILE = "/no-backup/recap-official.json".toPath()
    }
}
