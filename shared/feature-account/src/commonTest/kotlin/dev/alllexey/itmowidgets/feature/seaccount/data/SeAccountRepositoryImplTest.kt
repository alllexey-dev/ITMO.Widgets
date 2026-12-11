package dev.alllexey.itmowidgets.feature.seaccount.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.network.SeWebClient
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountAccess
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeCredentials
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.errors.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class SeAccountRepositoryImplTest {

    private val dispatcher = StandardTestDispatcher()
    private var passwdPage: () -> String = { page("Abcd(1234") }
    private var requests = 0
    private var pageRequests = 0

    @Test
    fun everyLoadReadsThePageAgain() = runTest(dispatcher) {
        val repository = repository()

        assertEquals(AppResult.Success(SeAccountAccess.Ready(CREDENTIALS)), repository.load())
        passwdPage = { page("Wxyz)5678") }
        assertEquals(AppResult.Success(SeAccountAccess.Ready(SeCredentials("s123456", "Wxyz)5678"))), repository.load())

        assertEquals(2, pageRequests)
    }

    @Test
    fun aPageWithoutCredentialsIsNoAccount() = runTest(dispatcher) {
        passwdPage = { "<html><body><h3>Student Name</h3></body></html>" }

        assertEquals(AppResult.Success(SeAccountAccess.NoAccount), repository().load())
    }

    @Test
    fun noSsoCookiesNeedTheUser() = runTest(dispatcher) {
        assertEquals(AppResult.Success(SeAccountAccess.SignInRequired), repository(cookie = null).load())
    }

    @Test
    fun aFailedLoadIsAnError() = runTest(dispatcher) {
        passwdPage = { throw IOException("offline") }
        assertEquals(AppResult.Failure(AppError.Network), repository().load())

        passwdPage = { page("Abcd(1234", login = "s654321") }
        assertIs<AppError.Unknown>((repository().load() as AppResult.Failure).error)
    }

    @Test
    fun theDemoAnswersItsOwnAccountWithoutTheNetwork() = runTest(dispatcher) {
        val demo = repository(demo = true)

        assertEquals(AppResult.Success(SeAccountAccess.Ready(DemoSeAccount.CREDENTIALS)), demo.load())
        assertEquals(0, requests)
    }

    private fun repository(cookie: String? = "KEYCLOAK_IDENTITY=sso", demo: Boolean = false) =
        SeAccountRepositoryImpl(
            SeWebClient(engine(), Cookies(cookie)),
            object : CurrentUserProvider {
                override suspend fun getCurrentUser() = CurrentUser(isu = 123456, name = null, pictureUrl = null)
            },
            FakeDemoMode(demo),
            AppDispatchers(io = dispatcher, default = dispatcher, main = dispatcher),
        )

    /** The page sends a browser without its cookie to ITMO.ID, which signs in at once with the SSO cookie. */
    private fun engine() = MockEngine { request ->
        requests++
        val url = request.url.toString()
        when {
            url.startsWith(AUTH) -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "$PAGE?code=c"))
            url == "$PAGE?code=c" -> respond(
                "",
                HttpStatusCode.Found,
                headersOf(HttpHeaders.Location to listOf(PAGE), HttpHeaders.SetCookie to listOf("SelfServiceSessionID=signed")),
            )
            url == PAGE && request.headers[HttpHeaders.Cookie] == null ->
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, AUTH))
            url == PAGE -> respond(passwdPage().also { pageRequests++ })
            else -> error("Unexpected $url")
        }
    }

    private class Cookies(private val header: String?) : ItmoIdCookies {
        override suspend fun cookieHeader(url: String): String? = header

        override suspend fun store(url: String, setCookies: List<String>) = Unit
    }

    private fun page(password: String, login: String = "s123456"): String =
        """<table border="1"><tr><td>Username</td><td><b><tt>$login</tt></b></td></tr>""" +
            """<tr><td>Password</td><td><b><tt>$password</tt></b></td></tr></table>"""

    private companion object {
        const val PAGE = "https://se.ifmo.ru/passwd/"
        const val AUTH = "https://id.itmo.ru/auth/realms/itmo/protocol/openid-connect/auth?client_id=se-ifmo"
        val CREDENTIALS = SeCredentials("s123456", "Abcd(1234")
    }
}
