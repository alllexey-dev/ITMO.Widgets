package dev.alllexey.itmowidgets.core.network

import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.http.Url

/**
 * The on-device client of `se.ifmo.ru/passwd`, the page of the VT department that shows a student the login and the
 * password of the department's services. It signs in as a browser that is already signed in to ITMO.ID would
 * (the OIDC client `se-ifmo`) and reads the page; the page only shows the password and changes nothing.
 *
 * [ItmoIdWebWalk] follows the redirects: the ITMO.ID cookies ([ItmoIdCookies]) go only to `id.itmo.ru`, the site's
 * session cookie lives in a jar of one read and goes only to `se.ifmo.ru`, and any other host or plain HTTP is
 * refused. Cookies and the page are never logged or put into exceptions.
 */
class SeWebClient(engine: HttpClientEngine, cookies: ItmoIdCookies) {
    private val walk = ItmoIdWebWalk(engine, cookies, HOST, setOf(HOST), ::SeWebException)

    /**
     * The HTML of the page, read in a session of its own; null when ITMO.ID wants the user: the phone has no SSO
     * cookies (a refresh-token sign-in has none) or they no longer sign in. What the site shows a student without an
     * account is not known, so a refusal (403, 404) is returned as a page too: it has no credentials either.
     *
     * @throws SeWebException when the site answers something else; a network failure is thrown as it is.
     */
    suspend fun passwdPage(): String? {
        val fetched = walk.fetch(AcceptAllCookiesStorage(), Url(PASSWD_URL), maxBytes = MAX_PAGE_BYTES) ?: return null
        // The sign-in comes back to the page with the code in the query, and the site redirects to the bare address.
        if (fetched.url.encodedPath != PASSWD_PATH || fetched.url.encodedQuery.isNotEmpty()) {
            throw SeWebException("$HOST sign-in ended at another page")
        }
        if (fetched.status !in ANSWERS) throw SeWebException("$HOST answered ${fetched.status}")
        return fetched.body
    }

    private companion object {
        const val HOST = "se.ifmo.ru"
        const val PASSWD_PATH = "/passwd/"
        const val PASSWD_URL = "https://$HOST$PASSWD_PATH"
        const val MAX_PAGE_BYTES = 1024 * 1024
        val ANSWERS = setOf(200, 403, 404)
    }
}

/** se.ifmo.ru answered something the client does not expect; the message names no cookie or page content. */
class SeWebException(message: String) : Exception(message)
