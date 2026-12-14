package dev.alllexey.itmowidgets.feature.requests

import dev.alllexey.itmoapi.itmoid.TokenSet
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.data.RequestsFileStore
import dev.alllexey.itmowidgets.feature.requests.data.RequestsRepositoryImpl
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.request.HttpRequestData
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.io.IOException
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * Requests over the real MyItmoApi client on a `MockEngine`: my.itmo.ru answers [MY] with [answer], the stored token
 * outlives every test. A fixed [clock] (15 December 2026, 12:00 in Moscow), and a fake file system that outlives a
 * [repository] as the device's files outlive the process. [offline] makes every request fail before an answer.
 */
class RequestsHarness(private val dispatcher: CoroutineDispatcher, demo: Boolean = false) {
    val clock = FakeClock(Instant.parse("2026-12-15T09:00:00Z"))

    /** The academic time over [clock], in Moscow. */
    val time = object : AcademicTimeProvider {
        override val timeZone: TimeZone = TimeZone.of("Europe/Moscow")

        override fun today(): LocalDate = now().toLocalDateTime(timeZone).date

        override fun now(): Instant = clock.now()
    }
    val files: FileSystem = FakeFileSystem()
    val requests = mutableListOf<HttpRequestData>()
    var answer: String? = null
    var offline = false
    var isu: Int? = OWNER
    val demoMode = FakeDemoMode(active = demo)

    /** Runs once before the next my.itmo answer is sent, then clears itself: sign-out while a request is on its way. */
    var beforeAnswer: (suspend () -> Unit)? = null

    // On the test's dispatcher, so `advanceUntilIdle` waits for the answers too.
    private val engine = MockEngine(
        MockEngineConfig().apply {
            dispatcher = this@RequestsHarness.dispatcher
            addHandler { request ->
                requests += request
                if (offline) throw IOException("offline")
                beforeAnswer?.let { beforeAnswer = null; it() }
                when {
                    request.url.host != "my.itmo.ru" -> throw AssertionError("Unexpected host ${request.url.host}")
                    request.url.encodedPath != MY -> throw AssertionError("Unexpected MyITMO request ${request.url.encodedPath}")
                    else -> respondJson(answer ?: throw AssertionError("No answer for $MY"))
                }
            }
        },
    )

    private val client = MyItmoClient(
        MyItmoConfiguration.DEFAULT,
        storage = InMemoryTokenStorage(TokenSet("stored-access", clock.now() + 365.days, "stored-refresh", clock.now() + 365.days, "header.payload.signature")),
        engine = engine,
        clock = clock,
    )

    private val user = object : CurrentUserProvider {
        override suspend fun getCurrentUser(): CurrentUser? = CurrentUser(isu, null, null)
    }

    val dispatchers = AppDispatchers(io = dispatcher, default = dispatcher, main = dispatcher)

    /** A new repository over the same files: a restart of the app. */
    fun repository() = RequestsRepositoryImpl(
        client,
        demoMode,
        RequestsFileStore("/no-backup/requests".toPath(), files),
        user,
        clock,
        dispatchers,
    )

    /** my.itmo answers [MY] with the fixture [name]. */
    fun answers(name: String) {
        answer = checkNotNull(javaClass.getResourceAsStream("/myitmo/requests/$name")) { "No fixture $name" }
            .use { it.readBytes().decodeToString() }
    }

    fun paths(): List<String> = requests.filter { it.url.host == "my.itmo.ru" }.map { it.url.encodedPath }

    private class InMemoryTokenStorage(private var tokens: TokenSet?) : TokenStorage {

        override suspend fun read(): TokenSet? = tokens

        override suspend fun write(tokens: TokenSet?) {
            this.tokens = tokens
        }
    }

    companion object {
        const val OWNER = 100001
        const val MY = "/api/requests/my"
    }
}
