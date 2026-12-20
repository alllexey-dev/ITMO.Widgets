package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmoapi.itmoid.ItmoIdSessions
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FakeSessionTokenStore
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLogins
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class ItmoLoginsRepositoryImplTest {
    private val dispatcher = StandardTestDispatcher()
    private val started = CompletableDeferred<Unit>()
    private val release = CompletableDeferred<Unit>()
    private var delayList = false
    private var cookie: String? = "synthetic=test"
    private val sid = "00000000-0000-4000-8000-0000000000a1"
    private val engine = MockEngine(MockEngineConfig().apply {
        dispatcher = this@ItmoLoginsRepositoryImplTest.dispatcher
        addHandler { request ->
            when (request.url.encodedPath) {
                "/auth/realms/itmo/protocol/openid-connect/auth" -> {
                    val url = "https://id.itmo.ru/login/callback?state=${request.url.parameters["state"]}&code=test"
                    respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, url))
                }
                "/auth/realms/itmo/protocol/openid-connect/token" -> respondJson(
                    """{"access_token":"test","expires_in":300,"refresh_token":"test","refresh_expires_in":3600,"id_token":"test"}""",
                )
                "/api/profile/sessions" -> {
                    if (delayList) {
                        started.complete(Unit)
                        release.await()
                    }
                    respondJson("""[{"id":"$sid","started":1790000000,"lastAccess":1790003600,"expires":1797776000}]""")
                }
                "/api/account/sessions/$sid" -> respond("", HttpStatusCode.NoContent)
                else -> error("Unexpected request")
            }
        }
    })
    private val client = ItmoIdSessions(engine, FakeClock(Instant.parse("2026-09-22T09:00:00Z")))
    private val repository = ItmoLoginsRepositoryImpl(
        client,
        object : ItmoIdCookies {
            override suspend fun cookieHeader(url: String) = cookie
            override suspend fun store(url: String, setCookies: List<String>) = error("Unexpected write")
        },
        FakeSessionTokenStore(), FakeDemoMode(), AppDispatchers(dispatcher, dispatcher, dispatcher),
    )

    @AfterTest fun close() {
        client.close()
        engine.close()
    }

    @Test fun anEndedLoginIsNotShownAgainByAnEarlierList() = runTest(dispatcher) {
        assertIs<AppResult.Success<*>>(repository.list())
        assertEquals(sid, repository.lastListed.first()?.sessions?.single()?.sid)
        delayList = true
        val early = async { repository.list() }
        started.await()
        assertEquals(AppResult.Success(Unit), repository.end(listOf(sid)))
        release.complete(Unit)
        assertEquals(AppResult.Success(ItmoLogins.Listed(emptyList(), null)), early.await())
        assertEquals(0, repository.lastListed.first()?.sessions?.size)
    }

    @Test fun aMissingCookieAndSignOutBothForgetThePrivateListing() = runTest(dispatcher) {
        assertIs<AppResult.Success<*>>(repository.list())
        cookie = null
        assertEquals(AppResult.Success(ItmoLogins.NoCookie), repository.list())
        assertNull(repository.lastListed.first())
        cookie = "synthetic=new"
        delayList = true
        val early = async { repository.list() }
        started.await()
        repository.clearSessionData()
        release.complete(Unit)
        assertEquals(AppResult.Failure(AppError.Unauthorized), early.await())
        assertNull(repository.lastListed.first())
    }
}
