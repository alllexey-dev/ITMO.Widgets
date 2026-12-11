package dev.alllexey.itmowidgets.core.network

import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.errors.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * The sign-in of `se.ifmo.ru/passwd` over synthetic redirects in the shape it had on 2026-12-07: the page sets its
 * session cookie without a path and sends the browser to ITMO.ID, which comes back with a code; the page takes the
 * code, redirects to itself and answers.
 */
class SeWebClientTest {

    private val cookies = FakeCookies("KEYCLOAK_IDENTITY=sso")
    private val requests = mutableListOf<HttpRequestData>()

    @Test
    fun signsInThroughItmoIdAndReadsThePage() = runTest {
        val client = client { request ->
            val url = request.url.toString()
            when {
                url == PAGE && request.headers[HttpHeaders.Cookie] == "SelfServiceSessionID=signed" -> respond("<html>page</html>")
                url == PAGE -> redirect("$AUTH?client_id=se-ifmo&response_type=code", setCookie = "SelfServiceSessionID=fresh")
                request.url.host == "id.itmo.ru" ->
                    redirect("$PAGE?session_state=s&code=c", setCookie = "KEYCLOAK_SESSION=rotated; Path=/auth/realms/itmo/")
                url == "$PAGE?session_state=s&code=c" -> redirect(PAGE, setCookie = "SelfServiceSessionID=signed")
                else -> error("Unexpected $url")
            }
        }

        assertEquals("<html>page</html>", client.passwdPage())

        val sent = requests.map { it.headers[HttpHeaders.Cookie] }
        assertEquals(listOf(null, "KEYCLOAK_IDENTITY=sso", "SelfServiceSessionID=fresh", "SelfServiceSessionID=signed"), sent)
        assertTrue(cookies.stored.single().startsWith("KEYCLOAK_SESSION=rotated"))
        assertTrue(requests.all { it.headers[HttpHeaders.UserAgent].orEmpty().startsWith("Mozilla/5.0") })
    }

    @Test
    fun everyReadSignsInAfreshAndKeepsNoSiteCookie() = runTest {
        val client = client { request ->
            if (request.headers[HttpHeaders.Cookie] == null) redirect(PAGE, setCookie = "SelfServiceSessionID=one") else respond("page")
        }

        client.passwdPage()
        client.passwdPage()

        assertEquals(listOf(null, "SelfServiceSessionID=one", null, "SelfServiceSessionID=one"), requests.map { it.headers[HttpHeaders.Cookie] })
    }

    @Test
    fun withoutSsoCookiesItAsksNothingOfItmoIdAndNeedsTheUser() = runTest {
        cookies.header = null
        val client = client { redirect("$AUTH?client_id=se-ifmo") }

        assertNull(client.passwdPage())
        assertEquals(1, requests.size, "no request reaches ITMO.ID without its cookies")
    }

    @Test
    fun itmoIdsSignInPageNeedsTheUser() = runTest {
        val client = client { request ->
            if (request.url.host == "se.ifmo.ru") redirect("$AUTH?client_id=se-ifmo") else respond("<html>sign in</html>")
        }

        assertNull(client.passwdPage())
    }

    @Test
    fun aRefusalIsAPageAndAServerErrorFails() = runTest {
        assertEquals("denied", client { respond("denied", HttpStatusCode.Forbidden) }.passwdPage())
        assertEquals("gone", client { respond("gone", HttpStatusCode.NotFound) }.passwdPage())
        assertFailsWith<SeWebException> { client { respond("busy", HttpStatusCode.ServiceUnavailable) }.passwdPage() }
        assertFailsWith<IOException> { client { throw IOException("offline") }.passwdPage() }
    }

    @Test
    fun anotherPageHostOrPlainHttpIsRefused() = runTest {
        assertFailsWith<SeWebException> { client { redirect("https://example.com/") }.passwdPage() }
        assertFailsWith<SeWebException> { client { redirect("http://se.ifmo.ru/passwd/") }.passwdPage() }
        assertFailsWith<SeWebException> { client { redirect("https://isu.ifmo.ru/pls/apex/f?p=2143:1") }.passwdPage() }
        val elsewhere = client { request -> if (request.url.toString() == PAGE) redirect("https://se.ifmo.ru/") else respond("site") }
        assertFailsWith<SeWebException> { elsewhere.passwdPage() }
        val unfinished = client { request -> if (request.url.toString() == PAGE) redirect("$PAGE?error=denied") else respond("error") }
        assertFailsWith<SeWebException> { unfinished.passwdPage() }
    }

    @Test
    fun aRedirectLoopEnds() = runTest {
        assertFailsWith<SeWebException> { client { redirect(PAGE) }.passwdPage() }
    }

    private fun client(answer: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): SeWebClient =
        SeWebClient(MockEngine { request -> requests += request; answer(request) }, cookies)

    private fun MockRequestHandleScope.redirect(location: String, setCookie: String? = null): HttpResponseData {
        val headers = listOfNotNull(HttpHeaders.Location to listOf(location), setCookie?.let { HttpHeaders.SetCookie to listOf(it) })
        return respond("", HttpStatusCode.Found, headersOf(*headers.toTypedArray()))
    }

    private class FakeCookies(var header: String?) : ItmoIdCookies {
        val stored = mutableListOf<String>()

        override suspend fun cookieHeader(url: String): String? = header?.takeIf { url.startsWith("https://id.itmo.ru/") }

        override suspend fun store(url: String, setCookies: List<String>) {
            stored += setCookies
        }
    }

    private companion object {
        const val PAGE = "https://se.ifmo.ru/passwd/"
        const val AUTH = "https://id.itmo.ru/auth/realms/itmo/protocol/openid-connect/auth"
    }
}
