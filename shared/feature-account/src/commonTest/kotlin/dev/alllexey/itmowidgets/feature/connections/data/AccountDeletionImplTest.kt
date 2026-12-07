package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmoapi.itmoid.InMemoryTokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.client.common.UserData
import dev.alllexey.itmowidgets.client.common.UserProfile
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.users.ConsentRequest
import dev.alllexey.itmowidgets.client.users.IdTokenRequest
import dev.alllexey.itmowidgets.client.users.UserLookupRequest
import dev.alllexey.itmowidgets.client.users.UserLookupResponse
import dev.alllexey.itmowidgets.client.users.UserPrivacySettings
import dev.alllexey.itmowidgets.client.users.UsersApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.storage.ServicesOptInPreferences
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.testing.RecordingDiagnostics
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionResult
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionSignIn
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionSignInResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

/**
 * The account deletion's data side: the confirming sign-in (forced login, the phone's own ISU only) and Backend's
 * answers to the deletion, each mapped to one outcome; the fresh session always ends, the opt-in goes off only once
 * Backend has no account.
 */
class AccountDeletionImplTest {

    private val dispatcher = StandardTestDispatcher()
    private val configuration = MyItmoConfiguration.DEFAULT
    private val itmoRequests = mutableListOf<String>()
    private val logouts = mutableListOf<String>()

    /** The ISU the confirming sign-in's id token names. */
    private var signedInIsu = PHONE_ISU
    private var exchangeFails = false

    private val engine = MockEngine { request ->
        val url = request.url.toString()
        itmoRequests += url
        when {
            url.startsWith(configuration.itmoId.tokenEndpoint) -> if (exchangeFails) {
                respond("""{"error":"invalid_grant"}""", HttpStatusCode.BadRequest, JSON)
            } else {
                respond(tokens(signedInIsu), HttpStatusCode.OK, JSON)
            }
            url.startsWith(configuration.itmoId.logoutEndpoint) -> {
                logouts += (request.body as? FormDataContent)?.formData?.get("refresh_token").orEmpty()
                respond("", HttpStatusCode.NoContent)
            }
            else -> respond("", HttpStatusCode.NoContent)
        }
    }

    private val users = RecordingUsers()
    private val demo = FakeDemoMode()
    private val gate = FakeBackendGate(optedIn = true, demo = demo)
    private val optIn = ServicesOptInPreferences(InMemoryPreferencesDataStore())
    private val diagnostics = RecordingDiagnostics()
    private var phone: CurrentUser? = CurrentUser(isu = PHONE_ISU, name = null, pictureUrl = null)

    private val deletion = AccountDeletionImpl(
        oidc = ItmoOidcClients(
            MyItmoClient(configuration, storage = InMemoryTokenStorage(), engine = engine, clock = Clock.System),
            engine,
            Clock.System,
            demo,
        ),
        users = users,
        currentUser = object : CurrentUserProvider {
            override suspend fun getCurrentUser() = phone
        },
        gate = gate,
        servicesOptIn = optIn,
        demo = demo,
        dispatchers = AppDispatchers(io = dispatcher, default = dispatcher, main = dispatcher),
        diagnostics = diagnostics,
    )

    @Test
    fun theSignInIsTheOfficialPageWithAForcedLogin() = runTest(dispatcher) {
        val page = begun()

        assertTrue(page.url.startsWith(configuration.itmoId.authorizationEndpoint), page.url)
        assertEquals("login", Url(page.url).parameters["prompt"])
        assertEquals(configuration.itmoId.clientId, Url(page.url).parameters["client_id"])
        assertTrue(page.isCallback(callback(page)))
        assertFalse(page.isCallback("https://id.itmo.ru/auth/realms/itmo/login-actions/authenticate"))
        assertEquals("DeletionSignIn(redacted)", page.toString())
    }

    @Test
    fun theDemoNeverOpensThePage() = runTest(dispatcher) {
        demo.active.value = true

        assertEquals(AppResult.Failure(AppError.DemoUnavailable), deletion.begin())
        assertTrue(itmoRequests.isEmpty())
    }

    @Test
    fun theSameIsuConfirmsAndNothingIsLoggedOutYet() = runTest(dispatcher) {
        val page = begun()

        val result = deletion.finish(page, callback(page))

        assertIs<DeletionSignInResult.Confirmed>(result)
        assertTrue(logouts.isEmpty())
        assertTrue(users.deletions.isEmpty())
    }

    @Test
    fun anotherIsuIsRefusedAndItsSessionEnds() = runTest(dispatcher) {
        signedInIsu = OTHER_ISU
        val page = begun()

        assertEquals(DeletionSignInResult.OtherAccount, deletion.finish(page, callback(page)))
        assertEquals(listOf(REFRESH), logouts)
        assertTrue(users.deletions.isEmpty())
    }

    @Test
    fun withoutAPhoneUserTheSignInIsRefused() = runTest(dispatcher) {
        phone = null
        val page = begun()

        assertEquals(DeletionSignInResult.Failed(AppError.Unauthorized), deletion.finish(page, callback(page)))
        assertEquals(listOf(REFRESH), logouts)
    }

    @Test
    fun anErrorCallbackOrAWrongStateExchangesNothing() = runTest(dispatcher) {
        val page = begun()

        val denied = deletion.finish(page, "${configuration.itmoId.redirectUri}?error=access_denied&state=x")
        val wrongState = deletion.finish(page, "${configuration.itmoId.redirectUri}?code=test-code&state=other")

        assertEquals(DeletionSignInResult.Failed(AppError.Unauthorized), denied)
        assertEquals(DeletionSignInResult.Failed(AppError.Unauthorized), wrongState)
        assertTrue(itmoRequests.none { it.startsWith(configuration.itmoId.tokenEndpoint) })
    }

    @Test
    fun aRefusedExchangeFails() = runTest(dispatcher) {
        exchangeFails = true
        val page = begun()

        assertIs<DeletionSignInResult.Failed>(deletion.finish(page, callback(page)))
        assertTrue(logouts.isEmpty())
    }

    @Test
    fun aDeletionSendsTheFreshTokenEndsTheSignInAndTurnsTheOptInOff() = runTest(dispatcher) {
        optIn.setCustomServicesEnabled(true)

        assertEquals(DeletionResult.Deleted, deletion.delete(confirmed()))

        assertEquals(listOf(ACCESS), users.deletions)
        assertEquals(listOf(REFRESH), logouts)
        assertFalse(optIn.getCustomServicesEnabled())
    }

    @Test
    fun noAccountAtBackendIsNothingToDeleteAndTheOptInGoesOff() = runTest(dispatcher) {
        optIn.setCustomServicesEnabled(true)
        users.failure = BackendException.Forbidden("not_enrolled")

        assertEquals(DeletionResult.NoAccount, deletion.delete(confirmed()))

        assertEquals(listOf(REFRESH), logouts)
        assertFalse(optIn.getCustomServicesEnabled())
    }

    @Test
    fun aStaleOrRejectedSignInIsExpiredAndKeepsTheOptIn() = runTest(dispatcher) {
        for (failure in listOf(BackendException.Forbidden("recent_sign_in_required"), BackendException.Unauthorized())) {
            optIn.setCustomServicesEnabled(true)
            users.failure = failure

            assertEquals(DeletionResult.SignInExpired, deletion.delete(confirmed()), failure.toString())
            assertTrue(optIn.getCustomServicesEnabled())
        }
    }

    @Test
    fun noAnswerIsAnUncertainFailure() = runTest(dispatcher) {
        optIn.setCustomServicesEnabled(true)
        val cases = listOf(
            BackendException.Transport(IllegalStateException("offline")) to AppError.Network,
            BackendException.Http(503, null) to null,
            BackendException.Contract(IllegalStateException("broken")) to null,
        )
        for ((failure, error) in cases) {
            users.failure = failure

            val result = assertIs<DeletionResult.Failed>(deletion.delete(confirmed()), failure.toString())

            assertTrue(result.uncertain, failure.toString())
            if (error != null) assertEquals(error, result.error)
            assertTrue(optIn.getCustomServicesEnabled())
        }
    }

    @Test
    fun aClearRefusalIsACertainFailure() = runTest(dispatcher) {
        for (failure in listOf(BackendException.Forbidden("client_session"), BackendException.Http(429, null), BackendException.NotFound(null))) {
            users.failure = failure

            val result = assertIs<DeletionResult.Failed>(deletion.delete(confirmed()), failure.toString())

            assertFalse(result.uncertain, failure.toString())
        }
    }

    @Test
    fun aDiscardedSignInEndsWithoutADeletion() = runTest(dispatcher) {
        deletion.discard(confirmed())

        assertEquals(listOf(REFRESH), logouts)
        assertTrue(users.deletions.isEmpty())
    }

    @Test
    fun theDemoDeletesNothing() = runTest(dispatcher) {
        val signIn = confirmed()
        demo.active.value = true

        assertEquals(DeletionResult.Failed(AppError.DemoUnavailable, uncertain = false), deletion.delete(signIn))
        assertTrue(users.deletions.isEmpty())
    }

    @Test
    fun theOptInOffIsNoReasonToRefuse() = runTest(dispatcher) {
        gate.optedIn.value = false

        assertEquals(DeletionResult.Deleted, deletion.delete(confirmed()))
        assertEquals(listOf(ACCESS), users.deletions)
    }

    private suspend fun begun(): DeletionSignIn = (deletion.begin() as AppResult.Success).value

    private suspend fun confirmed() = begun().let { page ->
        assertIs<DeletionSignInResult.Confirmed>(deletion.finish(page, callback(page))).signIn
    }

    private fun callback(page: DeletionSignIn): String =
        "${configuration.itmoId.redirectUri}?code=test-code&state=${Url(page.url).parameters["state"]}"

    /** Records the deletions' tokens; answers [failure] when set. Nothing else is called. */
    private class RecordingUsers : UsersApi {
        val deletions = mutableListOf<String>()
        var failure: BackendException? = null

        override suspend fun deleteMe(accessToken: String) {
            failure?.let { throw it }
            deletions += accessToken
        }

        override suspend fun userProfile(isu: Int): UserProfile = error("unexpected")
        override suspend fun userFriends(isu: Int): List<UserProfile> = error("unexpected")
        override suspend fun lookupUsers(request: UserLookupRequest): UserLookupResponse = error("unexpected")
        override suspend fun myPrivacySettings(): UserPrivacySettings = error("unexpected")
        override suspend fun updateMyPrivacySettings(settings: UserPrivacySettings): UserPrivacySettings = error("unexpected")
        override suspend fun updateIdTokenData(request: IdTokenRequest) = error("unexpected")
        override suspend fun myUserData(): UserData = error("unexpected")
        override suspend fun updateConsent(request: ConsentRequest) = error("unexpected")
    }

    private companion object {
        const val PHONE_ISU = 100001
        const val OTHER_ISU = 100002
        const val ACCESS = "test-fresh-access"
        const val REFRESH = "test-fresh-refresh"
        val JSON = headersOf(HttpHeaders.ContentType, "application/json")
        val BASE64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

        fun jwt(payload: String) = "eyJhbGciOiJSUzI1NiJ9.${BASE64.encode(payload.encodeToByteArray())}.c2ln"

        fun tokens(isu: Int) = """{"access_token":"$ACCESS","expires_in":300,"refresh_token":"$REFRESH",
            "refresh_expires_in":2592000,"id_token":"${jwt("""{"isu":$isu,"sid":"sid-fresh"}""")}"}"""
    }
}
