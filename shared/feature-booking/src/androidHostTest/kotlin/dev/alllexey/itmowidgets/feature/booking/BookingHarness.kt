package dev.alllexey.itmowidgets.feature.booking

import dev.alllexey.itmoapi.itmoid.TokenSet
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.booking.data.RoomBookingFileStore
import dev.alllexey.itmowidgets.feature.booking.data.RoomBookingGatewayImpl
import dev.alllexey.itmowidgets.feature.booking.data.RoomBookingRepositoryImpl
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.io.IOException
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * Room bookings over the real MyItmoApi client on a `MockEngine`: my.itmo.ru answers `bookings/my` with [answer], the
 * stored token outlives every test. A fixed [clock] (Tuesday 15 December 2026, 12:00 in Moscow), and a fake file
 * system that outlives a [repository] as the device's files outlive the process. [offline] makes every request fail
 * before an answer.
 */
class BookingHarness(private val dispatcher: CoroutineDispatcher, demo: Boolean = false) {
    val clock = FakeClock(Instant.parse("2026-12-15T09:00:00Z"))

    /** The academic time over [clock], in Moscow. */
    val time = object : AcademicTimeProvider {
        override val timeZone: TimeZone = TimeZone.of("Europe/Moscow")

        override fun today(): LocalDate = now().toLocalDateTime(timeZone).date

        override fun now(): Instant = clock.now()
    }
    val files: FileSystem = FakeFileSystem()
    val requests = mutableListOf<HttpRequestData>()

    /** The fixture `bookings/my` answers with, by name under `myitmo/booking/`. */
    var answer: String = "my.json"
    var offline = false
    var isu: Int? = OWNER
    val demoMode = FakeDemoMode(active = demo)

    /**
     * What the writes and `users/status` answer: a fixture under `myitmo/booking/` with its HTTP status, or a lost
     * answer ([Answer.LOST]: the request leaves, the connection drops).
     */
    var createAnswer = Answer("create.json")
    var cancelAnswer = Answer("cancel.json")
    var statusAnswer = Answer("user-status.json")

    /** Runs once before the next my.itmo answer is sent, then clears itself: sign-out while a request is on its way. */
    var beforeAnswer: (suspend () -> Unit)? = null

    // On the test's dispatcher, so `advanceUntilIdle` waits for the answers too.
    private val engine = MockEngine(
        MockEngineConfig().apply {
            dispatcher = this@BookingHarness.dispatcher
            addHandler { request ->
                requests += request
                if (offline) throw IOException("offline")
                beforeAnswer?.let { beforeAnswer = null; it() }
                when {
                    request.url.host != "my.itmo.ru" -> throw AssertionError("Unexpected host ${request.url.host}")
                    request.url.encodedPath == MY_BOOKINGS -> respondJson(fixture(answer))
                    request.url.encodedPath == BOOKINGS && request.method == HttpMethod.Post -> respond(createAnswer)
                    request.url.encodedPath.startsWith(BOOKINGS) && request.method == HttpMethod.Delete -> respond(cancelAnswer)
                    request.url.encodedPath == USER_STATUS -> respond(statusAnswer)
                    else -> throw AssertionError("Unexpected MyITMO request ${request.url.encodedPath}")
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
    fun repository() = RoomBookingRepositoryImpl(
        client,
        demoMode,
        RoomBookingFileStore(DIRECTORY.toPath(), files),
        user,
        clock,
        time,
        dispatchers,
    )

    private fun MockRequestHandleScope.respond(answer: Answer): HttpResponseData {
        val name = answer.fixture ?: throw IOException("connection lost")
        return respondJson(fixture(name), HttpStatusCode.fromValue(answer.status))
    }

    /** A fixture and the HTTP status it comes with; a null fixture is a lost answer. */
    data class Answer(val fixture: String?, val status: Int = 200) {
        companion object {
            val LOST = Answer(null)
        }
    }

    /** A new gateway over [repository] (one per test: it is the process's single); the follow-up read in [scope]. */
    /** How many times a gateway asked the schedule widgets for a new snapshot. */
    var widgetRefreshes = 0

    fun gateway(repository: RoomBookingRepositoryImpl, scope: CoroutineScope) =
        RoomBookingGatewayImpl(client, demoMode, repository, time, dispatchers, scope, 1.seconds) { widgetRefreshes++ }

    fun paths(): List<String> = requests.filter { it.url.host == "my.itmo.ru" }.map { it.url.encodedPath }

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/myitmo/booking/$name")) { "No fixture $name" }
            .use { it.readBytes().decodeToString() }

    private class InMemoryTokenStorage(private var tokens: TokenSet?) : TokenStorage {

        override suspend fun read(): TokenSet? = tokens

        override suspend fun write(tokens: TokenSet?) {
            this.tokens = tokens
        }
    }

    companion object {
        const val OWNER = 100001
        const val MY_BOOKINGS = "/api/booking/bookings/my"
        const val BOOKINGS = "/api/booking/bookings/"
        const val USER_STATUS = "/api/booking/users/status"
        const val DIRECTORY = "/no-backup/booking"
    }
}
