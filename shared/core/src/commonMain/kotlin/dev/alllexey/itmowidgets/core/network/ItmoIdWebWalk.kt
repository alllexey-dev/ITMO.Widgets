package dev.alllexey.itmowidgets.core.network

import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.Url
import io.ktor.http.contentLength
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.contentType
import io.ktor.http.hostWithPort
import io.ktor.http.renderSetCookieHeader
import io.ktor.http.setCookie

/**
 * The walk of one university site's sign-in as a browser that is already signed in to ITMO.ID would make it: the part
 * the on-device clients ([IsuWebClient], [SeWebClient]) share (ADR 0037).
 *
 * Redirects are followed by hand: the ITMO.ID cookies ([ItmoIdCookies]) go only to `id.itmo.ru`, the site's own
 * cookies live in the jar the caller passes and go only to [hosts], and any other host or plain HTTP is refused.
 * `Set-Cookie` of ITMO.ID goes back to the WebView's store as the WebView would keep it. Cookies and page bodies are
 * never logged or put into exceptions; [failure] makes the site's exception from a message that names none.
 *
 * @param name the site in exception messages, such as `ISU`.
 */
internal class ItmoIdWebWalk(
    engine: HttpClientEngine,
    private val cookies: ItmoIdCookies,
    private val name: String,
    private val hosts: Set<String>,
    private val failure: (String) -> Exception,
) {
    private val http = HttpClient(engine) {
        followRedirects = false
        expectSuccess = false
    }

    /**
     * Follows redirects from [start] to the site's answer, whatever its status; null when the chain reaches ITMO.ID's
     * sign-in: the phone has no SSO cookies (a refresh-token sign-in has none) or they no longer sign in. A [form] or
     * a [post] is POSTed to [start]; redirects after it are GETs, as a browser follows them. A network failure is
     * thrown as it is.
     */
    suspend fun fetch(
        jar: CookiesStorage,
        start: Url,
        form: Parameters? = null,
        maxBytes: Int,
        post: Post? = null,
    ): Fetched? {
        var url = start
        var body = form
        var raw = post
        repeat(MAX_REDIRECTS) {
            val response = request(jar, url, body, raw) ?: return null
            val location = response.headers[HttpHeaders.Location]
            if (response.status.value in REDIRECTS && location != null) {
                url = url.resolve(location)
                body = null
                raw = null
                return@repeat
            }
            if ((response.contentLength() ?: 0) > maxBytes) throw failure("$name answer is too large")
            val bytes = response.bodyAsBytes()
            if (bytes.size > maxBytes) throw failure("$name answer is too large")
            val html = response.contentType()?.match(ContentType.Text.Html) != false
            if (url.host == ITMO_ID_HOST || html && LOGIN_FORM in bytes.decodeToString()) return null
            return Fetched(url, response.status.value, bytes, html)
        }
        throw failure("$name redirected more than $MAX_REDIRECTS times")
    }

    /** One request with the cookies of its host; null when ITMO.ID is asked but the phone has no SSO cookies. */
    private suspend fun request(jar: CookiesStorage, url: Url, form: Parameters?, post: Post?): HttpResponse? {
        if (url.protocol.name != "https") throw failure("$name redirected to plain HTTP")
        return when (url.host) {
            ITMO_ID_HOST -> {
                val header = cookies.cookieHeader(url.toString())?.takeIf { it.isNotBlank() } ?: return null
                send(url, header).also { response ->
                    cookies.store(url.toString(), response.setCookie().map(::setCookieLine))
                }
            }
            in hosts -> {
                val header = jar.get(url).joinToString("; ") { "${it.name}=${it.value}" }
                send(url, header.ifEmpty { null }, form, post).also { response ->
                    response.setCookie().forEach { jar.addCookie(url, it.withDefaultPath(url)) }
                }
            }
            else -> throw failure("$name redirected to another host")
        }
    }

    private suspend fun send(
        url: Url,
        cookieHeader: String?,
        form: Parameters? = null,
        post: Post? = null,
    ): HttpResponse =
        http.request(url) {
            header(HttpHeaders.UserAgent, USER_AGENT)
            cookieHeader?.let { header(HttpHeaders.Cookie, it) }
            when {
                post != null -> {
                    method = HttpMethod.Post
                    if (post.script) header("X-Requested-With", "XMLHttpRequest") else header(HttpHeaders.Accept, "text/html")
                    setBody(ByteArrayContent(post.bytes, ContentType.parse(post.contentType)))
                }
                form != null -> {
                    method = HttpMethod.Post
                    header("X-Requested-With", "XMLHttpRequest")
                    setBody(FormDataContent(form))
                }
                else -> {
                    method = HttpMethod.Get
                    header(HttpHeaders.Accept, "text/html")
                }
            }
        }

    /** [location] against this address: absolute, host-relative (`/...`) or relative to its directory (`f?p=...`). */
    private fun Url.resolve(location: String): Url = when {
        "://" in location -> Url(location)
        location.startsWith("//") -> Url("${protocol.name}:$location")
        location.startsWith("/") -> Url("${protocol.name}://$hostWithPort$location")
        else -> Url("${protocol.name}://$hostWithPort${encodedPath.substringBeforeLast('/')}/$location")
    }

    /**
     * A cookie without `Path` gets the directory of [url] (RFC 6265 default-path): Ktor's jar would take the whole path,
     * so ISU's session cookies set on `/pls/apex/f` would never reach `/pls/apex/wwv_flow.show`.
     */
    private fun Cookie.withDefaultPath(url: Url): Cookie =
        if (path?.startsWith("/") == true) this else copy(path = url.encodedPath.substringBeforeLast('/').ifEmpty { "/" })

    /** A parsed cookie back as the `Set-Cookie` line a WebView stores, without Ktor's own `${'$'}x-enc` marker. */
    private fun setCookieLine(cookie: Cookie): String = with(cookie) {
        renderSetCookieHeader(name, value, encoding, maxAge, expires, domain, path, secure, httpOnly, extensions, false)
    }

    /**
     * A POST body sent byte for byte, as the page's own code or form builds it. [script] marks a request the page's
     * jQuery sends (it adds `X-Requested-With`); a form the browser submits and a bare `XMLHttpRequest` do not.
     */
    class Post(val contentType: String, val bytes: ByteArray, val script: Boolean) {
        override fun toString(): String = "Post(redacted)"
    }

    /** What a site answered: where the redirects ended, the status, the bytes and whether they are HTML. */
    class Fetched(val url: Url, val status: Int, val bytes: ByteArray, val html: Boolean) {
        val body: String by lazy { bytes.decodeToString() }

        override fun toString(): String = "Fetched(redacted)"
    }

    private companion object {
        const val ITMO_ID_HOST = "id.itmo.ru"
        const val MAX_REDIRECTS = 10
        val REDIRECTS = 300..399
        const val LOGIN_FORM = "id=\"kc-form-login\""

        /** The sites serve their cabinets to browsers; the same one the backend's ISU client sends. */
        const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/129.0.0.0 Safari/537.36"
    }
}
