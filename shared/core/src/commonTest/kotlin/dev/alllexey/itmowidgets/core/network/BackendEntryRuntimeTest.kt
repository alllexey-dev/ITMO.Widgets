package dev.alllexey.itmowidgets.core.network

import dev.alllexey.itmowidgets.core.platform.AppForeground
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.testing.FakeAppForeground
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BackendEntryRuntimeTest {
    private val dispatcher = StandardTestDispatcher()
    private val sessions = MutableStateFlow<SessionState>(SessionState.SignedIn(null))
    private val foreground = FakeAppForeground()
    private val demo = FakeDemoMode()
    private val gate = FakeBackendGate(true, demo)
    private val engines = mutableListOf<MockEngine>()
    private val requests = mutableListOf<HttpRequestData>()
    private var onRequest: suspend () -> Unit = {}

    @Test
    fun offByDefaultAndOnlyTheExactMainOriginCanOptIn() = runTest(dispatcher) {
        val unused = object : BackendGate by gate {
            override fun observeConnected(): Nothing = error("Unexpected gate observer")
            override suspend fun mayCallBackend(): Nothing = error("Unexpected gate read")
        }
        val inactive = AppForeground { error("Unexpected foreground observer") }
        val disabled = BackendEntryRuntime(MAIN, sessions, demo, unused, newEngine = ::mockEngine)
        disabled.run(inactive)
        assertEquals(MAIN, disabled.currentOrigin)
        for (origin in listOf(
            "https://dev.widgets.alllexey.dev", OTHER, "https://custom.test", "http://widgets.alllexey.dev",
            "$MAIN/", "$MAIN:443", "$MAIN.example.com", "$MAIN@example.com", "$MAIN?url=$OTHER",
        )) {
            val runtime = BackendEntryRuntime(origin, sessions, demo, unused, enabled = true, newEngine = ::mockEngine)
            runtime.run(inactive)
            assertEquals(origin, runtime.currentOrigin)
        }
        assertTrue(engines.isEmpty())
    }

    @Test
    fun noEngineUntilARealSessionConsentAndAnInteractiveLaunch() = runTest(dispatcher) {
        sessions.value = SessionState.Initializing
        val runtime = runtime()
        backgroundScope.launch { runtime.run(foreground) }
        runCurrent()
        for (inactive in listOf(
            SessionState.SignedOut, SessionState.SigningOut, SessionState.ReauthenticationRequired,
            SessionState.SignedIn(null, demo = true),
        )) {
            sessions.value = inactive
            wake()
        }
        gate.optedIn.value = false
        sessions.value = SessionState.SignedIn(null)
        wake()
        demo.active.value = true
        gate.optedIn.value = true
        wake()
        demo.active.value = false
        runCurrent()
        assertTrue(engines.isEmpty())
        wake()
        assertEquals(6, requests.size)
    }

    @Test
    fun aPermissionReadInterruptedByOptOutCannotReleaseAStaleRound() = runTest(dispatcher) {
        val reading = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        gate.beforeAnswer = {
            reading.complete(Unit)
            resume.await()
        }
        val runtime = runtime()
        backgroundScope.launch { runtime.run(foreground) }
        wake()
        assertTrue(reading.isCompleted)
        gate.optedIn.value = false
        runCurrent()
        resume.complete(Unit)
        wake()
        assertTrue(engines.isEmpty())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun aSecondStartCannotDuplicateProbesAndASelectionNeverTriggersAnApplicationRequest() = runTest(dispatcher) {
        val runtime = runtime()
        val owner = backgroundScope.launch { runtime.run(foreground) }
        wake()
        assertEquals(MAIN, runtime.currentOrigin)
        val duplicate = backgroundScope.launch { runtime.run(foreground) }
        runCurrent()
        assertTrue(duplicate.isCompleted)
        wake()
        assertEquals(OTHER, runtime.currentOrigin)
        assertEquals(1, engines.size)
        val entries = listOf(MAIN) + (1..5).map { "https://n$it.widgets.alllexey.dev" }
        val probes = entries.map { "$it/api/health" }
        assertEquals((probes + probes).sorted(), requests.map { it.url.toString() }.sorted())
        for (request in requests) {
            assertEquals(HttpMethod.Get, request.method)
            for (name in listOf(HttpHeaders.Authorization, HttpHeaders.Cookie, "Proxy-Authorization", "X-Client", "X-App-Version")) {
                assertNull(request.headers[name], name)
            }
        }
        owner.cancelAndJoin()
        assertClosed(runtime)
    }

    @Test
    fun optingOutCancelsAllInflightProbesAndForgetsThePreviousWins() = runTest(dispatcher) {
        val runtime = runtime()
        backgroundScope.launch { runtime.run(foreground) }
        wake()
        wake()
        assertEquals(OTHER, runtime.currentOrigin)
        var cancelled = 0
        onRequest = { try { awaitCancellation() } finally { cancelled++ } }
        wake()
        assertEquals(18, requests.size)
        gate.optedIn.value = false
        wake()
        assertEquals(6, cancelled)
        assertClosed(runtime)
        assertEquals(18, requests.size)

        onRequest = {}
        gate.optedIn.value = true
        wake()
        assertEquals(2, engines.size)
        assertEquals(MAIN, runtime.currentOrigin)
        wake()
        assertEquals(OTHER, runtime.currentOrigin)
    }

    @Test
    fun demoWithoutAConnectionChangeAndSignOutBothDiscardTheSelection() = runTest(dispatcher) {
        val runtime = runtime()
        backgroundScope.launch { runtime.run(foreground) }
        wake()
        wake()
        assertEquals(OTHER, runtime.currentOrigin)
        demo.active.value = true
        assertTrue(gate.isConnected())
        wake()
        assertClosed(runtime)
        assertEquals(12, requests.size)
        demo.active.value = false
        wake()
        wake()
        assertEquals(OTHER, runtime.currentOrigin)
        sessions.value = SessionState.SigningOut
        wake()
        assertClosed(runtime)
        assertEquals(24, requests.size)
    }

    @Test
    fun aConnectionIndicatorAloneIsNotAuthorityToProbeOrPublish() = runTest(dispatcher) {
        var allowed = false
        val laggingIndicator = object : BackendGate by gate {
            override suspend fun mayCallBackend(): Boolean = allowed
        }
        val runtime = runtime(laggingIndicator)
        backgroundScope.launch { runtime.run(foreground) }
        wake()
        assertTrue(engines.isEmpty())

        gate.optedIn.value = false
        runCurrent()
        allowed = true
        gate.optedIn.value = true
        wake()
        assertEquals(6, requests.size)
        onRequest = { allowed = false }
        wake()
        assertEquals(12, requests.size)
        assertClosed(runtime)
    }

    private fun runtime(access: BackendGate = gate) =
        BackendEntryRuntime(MAIN, sessions, demo, access, enabled = true, newEngine = ::mockEngine)

    private fun TestScope.wake() {
        runCurrent()
        foreground.comeBack()
        runCurrent()
    }

    private fun assertClosed(runtime: BackendEntryRuntime) {
        assertEquals(MAIN, runtime.currentOrigin)
        assertTrue(engines.isNotEmpty())
        for (engine in engines) assertFalse(engine.coroutineContext[Job]!!.isActive)
    }

    private fun mockEngine(): MockEngine = MockEngine(MockEngineConfig().apply {
        dispatcher = this@BackendEntryRuntimeTest.dispatcher
        addHandler { request ->
            requests += request
            onRequest()
            if (request.url.host == "n1.widgets.alllexey.dev") {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://outside.test/"))
            } else {
                val state = if (request.url.host == "n3.widgets.alllexey.dev") "active" else "standby"
                respond(
                    """{"status":"$state","node":"https://outside.test"}""",
                    headers = headersOf(
                        HttpHeaders.ContentType to listOf("application/json"),
                        HttpHeaders.SetCookie to listOf("fake=value; Path=/"),
                    ),
                )
            }
        }
    }).also { engines += it }

    private companion object {
        const val MAIN = "https://widgets.alllexey.dev"
        const val OTHER = "https://n3.widgets.alllexey.dev"
    }
}
