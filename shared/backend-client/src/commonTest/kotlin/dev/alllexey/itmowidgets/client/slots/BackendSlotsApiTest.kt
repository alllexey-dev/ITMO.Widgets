package dev.alllexey.itmowidgets.client.slots

import dev.alllexey.itmowidgets.client.support.json
import dev.alllexey.itmowidgets.client.support.ok
import dev.alllexey.itmowidgets.client.support.runSuspend
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import okio.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class BackendSlotsApiTest {
    private val main = "https://widgets.alllexey.dev"
    private val fallback = "https://n5.widgets.alllexey.dev"
    private val active = """{"status":"active","node":"n2"}"""
    private val standby = """{"status":"standby","node":"n2"}"""

    @Test
    fun onlyExplicitAnonymousGetsToFixedOriginsAndNoRedirects() = runSuspend {
        val engine = MockEngine {
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://outside.test/"))
        }
        BackendSlotsApi(engine).use { slots ->
            assertEquals(main, slots.currentOrigin)
            assertTrue(engine.requestHistory.isEmpty())
            assertEquals(main, slots.refresh())
        }
        val expected = listOf(main) + (1..5).map { "https://n$it.widgets.alllexey.dev" }
        assertEquals(expected.map { "$it/api/health" }.sorted(), engine.requestHistory.map { it.url.toString() }.sorted())
        for (request in engine.requestHistory) {
            assertEquals(HttpMethod.Get, request.method)
            for (name in listOf(HttpHeaders.Authorization, HttpHeaders.Cookie, "X-Client", "X-App-Version")) {
                assertNull(request.headers[name], name)
            }
        }
        engine.close()
    }

    @Test
    fun twoFailuresSwitchToTheOnlyActiveEntryNotToTheNodeInItsBody() = runSuspend {
        val engine = MockEngine { request ->
            when (request.url.host) {
                "widgets.alllexey.dev" -> json(HttpStatusCode.ServiceUnavailable, standby)
                "n1.widgets.alllexey.dev" -> throw IOException("DNS unavailable")
                "n2.widgets.alllexey.dev" -> ok("not JSON")
                "n3.widgets.alllexey.dev" -> ok(standby)
                "n4.widgets.alllexey.dev" -> json(HttpStatusCode.BadGateway, active)
                else -> ok(active)
            }
        }
        BackendSlotsApi(engine).use { slots ->
            assertEquals(main, slots.refresh())
            assertEquals(fallback, slots.refresh())
            assertEquals(fallback, slots.currentOrigin)
        }
        engine.close()
    }

    @Test
    fun refusesOtherSchemasOversizeBodiesAndHtmlEvenWithStatus200() = runSuspend {
        val engine = MockEngine { request ->
            when (request.url.host) {
                "widgets.alllexey.dev" -> ok(standby)
                "n1.widgets.alllexey.dev" -> ok("""{"success":true,"data":$active}""")
                "n2.widgets.alllexey.dev" -> ok("""{"status":"active"}""")
                "n3.widgets.alllexey.dev" -> ok("""{"status":"active","node":" "}""")
                "n4.widgets.alllexey.dev" -> ok(active + " ".repeat(2048))
                else -> respond(active, headers = headersOf(HttpHeaders.ContentType, "text/html"))
            }
        }
        BackendSlotsApi(engine).use { slots ->
            repeat(3) { assertEquals(main, slots.refresh()) }
        }
        engine.close()
    }

    @Test
    fun aStalledEntryTimesOutWithoutCancellingItsSiblings() = runSuspend {
        val engine = MockEngine { request ->
            if (request.url.host == "n5.widgets.alllexey.dev") ok(active) else awaitCancellation()
        }
        BackendSlotsApi(engine, timeout = 250.milliseconds).use { slots ->
            assertEquals(main, slots.refresh())
            assertEquals(fallback, slots.refresh())
        }
        engine.close()
    }

    @Test
    fun overlappingRefreshDoesNotProbeAgainOrCountAnExtraFailure() = runSuspend {
        val started = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val engine = MockEngine { request ->
            started.complete(Unit)
            resume.await()
            ok(if (request.url.host == "n5.widgets.alllexey.dev") active else standby)
        }
        BackendSlotsApi(engine).use { slots ->
            val running = async { slots.refresh() }
            started.await()
            assertEquals(main, slots.refresh())
            resume.complete(Unit)
            assertEquals(main, running.await())
            assertEquals(6, engine.requestHistory.size)
            assertEquals(fallback, slots.refresh())
        }
        engine.close()
    }

    @Test
    fun cancelledRoundIsDiscardedAndTheNextCanProceed() = runSuspend {
        val started = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val engine = MockEngine { request ->
            started.complete(Unit)
            resume.await()
            ok(if (request.url.host == "n5.widgets.alllexey.dev") active else standby)
        }
        BackendSlotsApi(engine).use { slots ->
            val running = async { slots.refresh() }
            started.await()
            running.cancelAndJoin()
            resume.complete(Unit)
            assertEquals(main, slots.refresh())
            assertEquals(fallback, slots.refresh())
        }
        engine.close()
    }

    @Test
    fun engineCancellationIsNotAHealthSample() = runSuspend {
        val engine = MockEngine { throw CancellationException("stopped") }
        BackendSlotsApi(engine).use { slots ->
            assertFailsWith<CancellationException> { slots.refresh() }
            assertEquals(main, slots.currentOrigin)
        }
        engine.close()
    }
}
