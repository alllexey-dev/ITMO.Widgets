package dev.alllexey.itmowidgets.feature.recap.data.page

import dev.alllexey.itmoapi.itmoid.TokenSet
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.feature.recap.data.official.OfficialRecapClient
import dev.alllexey.itmowidgets.feature.recap.data.official.OfficialRecapSource
import dev.alllexey.itmowidgets.feature.recap.data.official.OfficialRecapStore
import dev.alllexey.itmowidgets.feature.recap.data.official.RecapFixtures
import dev.alllexey.itmowidgets.feature.recap.data.official.officialRecapHttpClient
import dev.alllexey.itmowidgets.feature.recap.data.year.RecapYearFixtures
import dev.alllexey.itmowidgets.feature.recap.data.year.RecapYearReader
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.http.HttpStatusCode
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/** An invented student's year behind the feature: My ITMO and the official recap on a `MockEngine`, and Backend's [part]. */
abstract class RecapYearHarness {

    protected val clock = FakeClock(Instant.parse("2026-12-24T09:00:00Z"))
    protected val demo = FakeDemoMode()
    protected var requests = 0

    /** Hosts and paths that answer with an error. */
    protected val failing = mutableSetOf<String>()

    /** Everyone answers, and there is nothing in the answers. */
    protected var nothing = false

    internal var part: BackendPart? =
        BackendPart(listOf(PageFriend("Анна", "Условная", 2)), PageWidgets(5, 12, emptyMap(), emptyMap()), PageTotals(700, 80))

    internal fun TestScope.builder(backend: BackendPartSource = BackendPartSource { part }): RecapPageBuilder {
        val io = StandardTestDispatcher(testScheduler)
        val dispatchers = AppDispatchers(io = io, default = io, main = io)
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = io
                addHandler { request ->
                    requests++
                    val (host, path) = request.url.host to request.url.encodedPath
                    when {
                        host in failing || path in failing -> respondJson("{}", HttpStatusCode.InternalServerError)
                        host == "my.itmo.ru" -> respondJson(if (nothing) RecapYearFixtures.nothing(path) else RecapYearFixtures.answer(path))
                        host == "actual.itmo.su" && nothing -> respondJson(RecapFixtures.relevant(null))
                        host == "actual.itmo.su" -> respondJson(RecapFixtures.relevant(RecapFixtures.ANIMATIONS.keys.map { RecapFixtures.address(it) }))
                        else -> respondJson(RecapFixtures.ANIMATIONS.getValue(checkNotNull(request.url.parameters["column"])))
                    }
                }
            },
        )
        val storage = object : TokenStorage {
            override suspend fun read() =
                TokenSet("stored-access", clock.now() + 1.days, "stored-refresh", clock.now() + 30.days, "header.payload.signature")

            override suspend fun write(tokens: TokenSet?) = error("Nothing here writes tokens")
        }
        val user = object : CurrentUserProvider {
            override suspend fun getCurrentUser() = CurrentUser(100001, null, null)
        }
        val itmo = MyItmoClient(MyItmoConfiguration.DEFAULT, storage = storage, engine = engine, clock = clock)
        return RecapPageBuilder(
            OfficialRecapSource(
                OfficialRecapClient(officialRecapHttpClient(engine), itmo, demo, dispatchers),
                OfficialRecapStore(AtomicTextFile("/no-backup/recap-official.json".toPath(), FakeFileSystem())),
                user,
                dispatchers,
            ),
            RecapYearReader(itmo, demo, dispatchers),
            backend,
            clock,
        )
    }
}
