package dev.alllexey.itmowidgets.core.session

import dev.alllexey.itmowidgets.core.network.Core2Harness
import dev.alllexey.itmowidgets.core.network.Core2Harness.Companion.contractFixture
import dev.alllexey.itmowidgets.core.network.Core2Harness.Companion.errorEnvelope
import dev.alllexey.itmowidgets.core.network.Core2Harness.Companion.session
import dev.alllexey.itmowidgets.core.storage.ServicesOptInPreferences
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.testing.MainDispatcherRule
import dev.alllexey.itmowidgets.core.testing.RecordingDiagnostics
import dev.alllexey.itmowidgets.testkit.bodyText
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The identity upload over Core 2.0, with the id token of the MyItmoApi 2.x session. */
class DefaultBackendIdentitySyncTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val diagnostics = RecordingDiagnostics()
    private val optIn = ServicesOptInPreferences(InMemoryPreferencesDataStore())

    /** The account of the session; without one (an unreadable id token) no consent can be told apart. */
    private var isu: Int? = null

    @Test
    fun `publishes the stored id token through the users API`() = runTest {
        val harness = Core2Harness(session()) { respondJson(contractFixture("http/users/updateIdTokenData.json")) }

        assertTrue(sync(harness))

        val request = harness.requests.single()
        assertEquals(HttpMethod.Put, request.method)
        assertEquals("/api/users/me/id-token", request.url.encodedPath)
        assertEquals("Bearer stored-access", request.headers[HttpHeaders.Authorization])
        assertEquals(Json.parseToJsonElement("""{"idToken":"stored.id.token"}"""), Json.parseToJsonElement(request.bodyText()))
        assertTrue(diagnostics.messages.isEmpty())
    }

    @Test
    fun `an expiring session is refreshed first and the new id token is published`() = runTest {
        val harness = Core2Harness(session(accessExpiresIn = (-1).minutes)) {
            respondJson(contractFixture("http/users/updateIdTokenData.json"))
        }

        assertTrue(sync(harness))

        assertEquals(Core2Harness.ITMO_ID_HOST, harness.requests.first().url.host)
        assertEquals(
            Json.parseToJsonElement("""{"idToken":"refreshed.id.token"}"""),
            Json.parseToJsonElement(harness.backendRequests.single().bodyText())
        )
    }

    @Test
    fun `without the opt-in nothing is read or sent`() = runTest {
        val harness = Core2Harness(session()) { throw AssertionError("Backend called without the opt-in") }

        assertTrue(sync(harness, gate = FakeBackendGate(optedIn = false)))

        assertTrue(harness.requests.isEmpty())
    }

    @Test
    fun `the demo session sends nothing, even with the stored opt-in`() = runTest {
        val demo = FakeDemoMode(active = true)
        val harness = Core2Harness(session()) { throw AssertionError("Backend called in the demo") }

        assertTrue(sync(harness, gate = FakeBackendGate(optedIn = true, demo = demo), demo = demo))

        assertTrue(harness.requests.isEmpty())
    }

    @Test
    fun `without a session nothing is sent and nothing is retried`() = runTest {
        val harness = Core2Harness(stored = null) { throw AssertionError("Backend called without a session") }

        assertTrue(sync(harness))

        assertTrue(harness.requests.isEmpty())
        assertEquals(listOf("WARNING:BackendIdentitySync:No id token in storage; identity not published"), diagnostics.messages)
    }

    @Test
    fun `a 401 from Backend is a failed upload for the retry`() = runTest {
        val harness = Core2Harness(session()) { respondJson(errorEnvelope("unauthorized"), HttpStatusCode.Unauthorized) }

        assertFalse(sync(harness))

        assertEquals(1, harness.requests.size)
        assertEquals(listOf("WARNING:BackendIdentitySync:Failed to publish identity to backend"), diagnostics.messages)
        assertEquals("stored-refresh", harness.storage.tokens?.refreshToken)
    }

    @Test
    fun `a failed foreground upload schedules the platform retry but the retry itself does not`() = runTest {
        val harness = Core2Harness(session()) { respondJson(errorEnvelope("unavailable"), HttpStatusCode.ServiceUnavailable) }
        var retries = 0

        assertFalse(sync(harness, scheduleRetry = true, retry = { retries++ }))
        assertFalse(sync(harness, scheduleRetry = false, retry = { retries++ }))

        assertEquals(1, retries)
    }

    @Test
    fun `the consent goes before the identity and only until Backend confirms it`() = runTest {
        isu = 100001
        optIn.setCustomServicesEnabled(true)
        val harness = Core2Harness(session()) { respondJson(contractFixture("http/users/updateIdTokenData.json")) }

        assertTrue(sync(harness))
        assertTrue(sync(harness))

        assertEquals(
            listOf("/api/users/me/consent", "/api/users/me/id-token", "/api/users/me/id-token"),
            harness.requests.map { it.url.encodedPath }
        )
        assertEquals(Json.parseToJsonElement("""{"version":1}"""), Json.parseToJsonElement(harness.requests.first().bodyText()))
        assertTrue(optIn.isConsentConfirmed(100001))
    }

    @Test
    fun `a lost consent is sent again by the next sync`() = runTest {
        isu = 100001
        optIn.setCustomServicesEnabled(true)
        var down = true
        val harness = Core2Harness(session()) {
            if (down) respondJson(errorEnvelope("unavailable"), HttpStatusCode.ServiceUnavailable)
            else respondJson(contractFixture("http/users/updateIdTokenData.json"))
        }
        var retries = 0

        assertFalse(sync(harness, scheduleRetry = true, retry = { retries++ }))
        down = false
        assertTrue(sync(harness))

        assertEquals(1, retries)
        assertEquals(
            listOf("/api/users/me/consent", "/api/users/me/consent", "/api/users/me/id-token"),
            harness.requests.map { it.url.encodedPath }
        )
    }

    @Test
    fun `another account on the phone and a new choice consent anew`() = runTest {
        isu = 100001
        optIn.setCustomServicesEnabled(true)
        optIn.confirmConsent(100001)
        assertFalse(optIn.isConsentConfirmed(100002))

        optIn.setCustomServicesEnabled(true)
        assertFalse(optIn.isConsentConfirmed(100001))

        optIn.setCustomServicesEnabled(false)
        optIn.confirmConsent(100001)
        assertFalse(optIn.isConsentConfirmed(100001))
    }

    @Test
    fun `an account deleted elsewhere switches the services off and is not created again`() = runTest {
        isu = 100001
        optIn.setCustomServicesEnabled(true)
        optIn.confirmConsent(100001)
        var retries = 0
        val harness = Core2Harness(session()) { respondJson(errorEnvelope("not_enrolled"), HttpStatusCode.Forbidden) }

        assertTrue(sync(harness, scheduleRetry = true, retry = { retries++ }))

        assertFalse(optIn.getCustomServicesEnabled())
        assertEquals(listOf("/api/users/me/id-token"), harness.requests.map { it.url.encodedPath })
        assertEquals(0, retries)
    }

    @Test
    fun `another refusal keeps the services on`() = runTest {
        isu = 100001
        optIn.setCustomServicesEnabled(true)
        optIn.confirmConsent(100001)
        val harness = Core2Harness(session()) { respondJson(errorEnvelope("client_session"), HttpStatusCode.Forbidden) }

        assertFalse(sync(harness))

        assertTrue(optIn.getCustomServicesEnabled())
    }

    /** `scheduleRetry = false` as the worker calls it: the retry itself is WorkManager's. */
    private suspend fun sync(
        harness: Core2Harness,
        gate: FakeBackendGate = FakeBackendGate(optedIn = true),
        demo: FakeDemoMode = FakeDemoMode(),
        scheduleRetry: Boolean = false,
        retry: () -> Unit = {},
    ): Boolean = DefaultBackendIdentitySync(
        gate = gate,
        tokens = harness.myItmo.tokens,
        storage = harness.storage,
        currentUser = object : CurrentUserProvider {
            override suspend fun getCurrentUser() = isu?.let { CurrentUser(it, null, null) }
        },
        servicesOptIn = optIn,
        users = harness.client.users,
        diagnostics = diagnostics,
        demo = demo,
        dispatchers = mainDispatcherRule.appDispatchers,
        retry = retry,
    ).sync(scheduleRetry = scheduleRetry)
}
