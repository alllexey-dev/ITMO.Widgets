package dev.alllexey.itmowidgets.core.network

import dev.alllexey.itmowidgets.core.network.ItmoIdWebWalk.Fetched
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.http.Parameters
import io.ktor.http.Url
import io.ktor.http.parameters

/**
 * The on-device ISU client: it signs in to ISU (`isu.ifmo.ru`, Oracle APEX) with the phone's own ITMO.ID SSO cookies,
 * as a browser that is already signed in to ITMO.ID would, and reads pages of the user's own cabinet. Nothing leaves
 * the phone. It writes in ISU only what the user changes by hand in the app, with the requests ISU's own page
 * sends ([IsuSession.call], [IsuSession.submit]; ADR 0037): today the user's own contacts.
 *
 * [ItmoIdWebWalk] follows the redirects: the ITMO.ID cookies ([ItmoIdCookies]) go only to `id.itmo.ru`, the ISU session
 * cookies live in a jar of one [IsuSession] and go only to ISU, and any other host or plain HTTP is refused.
 * Cookies, session numbers and page bodies are never logged or put into exceptions.
 */
class IsuWebClient(engine: HttpClientEngine, cookies: ItmoIdCookies) {
    private val walk = ItmoIdWebWalk(engine, cookies, "ISU", ISU_HOSTS, ::IsuException)

    /**
     * A fresh ISU session (the portal's start page, `f?p=2143:1`); null when ITMO.ID wants the user: the phone has no
     * SSO cookies (a refresh-token sign-in has none) or they no longer sign in.
     *
     * @throws IsuException when ISU answers something else; a network failure is thrown as it is.
     */
    suspend fun signIn(): IsuSession? {
        val jar = AcceptAllCookiesStorage()
        val page = fetch(jar, apexUrl("f?p=$PORTAL:1")) ?: return null
        val id = page.sessionOf(PORTAL) ?: throw IsuException("ISU sign-in ended without a session")
        return IsuSession(this, jar, id)
    }

    /**
     * The page of [app]:[page] in [session], with the rest of APEX's `f?p` [arguments] after the session (such as
     * `::NO:RP,26:P26_SETTINGS_TYPE:contact`); null when ISU or ITMO.ID wants a new sign-in.
     */
    internal suspend fun page(session: IsuSession, app: Int, page: String, arguments: String = ""): Fetched? {
        val fetched = fetch(session.jar, apexUrl("f?p=$app:$page:${session.id}$arguments")) ?: return null
        // With a live cookie APEX silently replaces an unknown session number and serves the page.
        return fetched.takeIf { it.sessionOf(app) != null }
    }

    /**
     * The answer of APEX's on-demand [process] of [app] (`wwv_flow.show`, as the page's own JavaScript asks it) with
     * [arguments] as `x01`, `x02`, ...; null when ISU or ITMO.ID wants a new sign-in.
     */
    internal suspend fun process(session: IsuSession, app: Int, page: Int, process: String, arguments: List<String>): Fetched? {
        require(arguments.size <= MAX_ARGUMENTS)
        val form = parameters {
            append("p_flow_id", app.toString())
            append("p_flow_step_id", page.toString())
            append("p_instance", session.id)
            append("p_request", "APPLICATION_PROCESS=$process")
            arguments.forEachIndexed { index, value -> append("x${(index + 1).toString().padStart(2, '0')}", value) }
        }
        return fetch(session.jar, apexUrl("wwv_flow.show"), form = form)
    }

    /** [post] sent to `wwv_flow.show` or `wwv_flow.accept` ([procedure]); null when ISU or ITMO.ID wants a new sign-in. */
    internal suspend fun post(session: IsuSession, procedure: String, post: ItmoIdWebWalk.Post): Fetched? =
        fetch(session.jar, apexUrl(procedure), post = post)

    /** The answer of [query] (`f?p=...`) in [session]'s cookies, at most [maxBytes]; null when a new sign-in is needed. */
    internal suspend fun file(session: IsuSession, query: String, maxBytes: Int): Fetched? =
        fetch(session.jar, apexUrl(query), maxBytes = maxBytes)

    /** The APEX answer the redirects from [start] end at; null when the chain reaches ITMO.ID's sign-in. */
    private suspend fun fetch(
        jar: CookiesStorage,
        start: Url,
        form: Parameters? = null,
        maxBytes: Int = MAX_PAGE_BYTES,
        post: ItmoIdWebWalk.Post? = null,
    ): Fetched? {
        val fetched = walk.fetch(jar, start, form, maxBytes, post) ?: return null
        if (fetched.status != OK || !fetched.url.isApex()) throw IsuException("ISU answered ${fetched.status}")
        return fetched
    }

    private fun Url.isApex(): Boolean = host in ISU_HOSTS && encodedPath.startsWith(APEX_PATH)

    private companion object {
        val ISU_HOSTS = setOf("isu.ifmo.ru", "isu.itmo.ru")
        const val APEX_PATH = "/pls/apex/"
        const val PORTAL = 2143
        const val MAX_ARGUMENTS = 10
        const val MAX_PAGE_BYTES = 4 * 1024 * 1024
        const val OK = 200

        fun apexUrl(query: String): Url = Url("https://isu.ifmo.ru$APEX_PATH$query")
    }
}

/** The APEX session number of `f?p=<app>:<page>:<session>` in the address the redirects ended at. */
private fun Fetched.sessionOf(app: Int): String? =
    Regex("""(?:^|&)p=$app:[^:&]*:([0-9]+)""").find(url.encodedQuery)?.groupValues?.get(1)

/**
 * One signed-in ISU session: the APEX session number and the ISU cookies of the sign-in, kept in memory for as long
 * as the caller holds it. Each [page] reads one page of the user's cabinet.
 */
class IsuSession internal constructor(
    private val client: IsuWebClient,
    internal val jar: CookiesStorage,
    id: String,
) {
    internal var id: String = id
        private set

    /** The HTML of `f?p=[app]:[page]`; null when ISU lost the session and wants a new sign-in. */
    suspend fun page(app: Int, page: String): String? = open(app, page)?.html

    /**
     * The page `f?p=[app]:[page]:<session>[arguments]` with the address it was served at; null when ISU lost the
     * session and wants a new sign-in.
     */
    suspend fun open(app: Int, page: String, arguments: String = ""): IsuPage? {
        val fetched = client.page(this, app, page, arguments) ?: return null
        fetched.sessionOf(app)?.let { id = it }
        return IsuPage(fetched.url.toString(), fetched.body)
    }

    /**
     * The answer of APEX's on-demand [process] on [app]:[page] with [arguments] as `x01`, `x02`, ... (the JSON the
     * page's JavaScript reads); null when ISU lost the session (a page instead of the answer). Only processes that
     * change nothing in ISU may be named.
     */
    suspend fun process(app: Int, page: Int, process: String, arguments: List<String>): String? {
        val fetched = client.process(this, app, page, process, arguments) ?: return null
        return fetched.body.takeUnless { it.trimStart().startsWith("<") }
    }

    /**
     * A request that CHANGES something in ISU, sent to `wwv_flow.show` exactly as the page's own JavaScript builds
     * it ([ApexCalls]): an on-demand process of the legacy `htmldb_Get`, or a dynamic action's PL/SQL call. Only for
     * a change the user makes by hand in the app (ADR 0037). The answer is returned as ISU wrote it; null when ISU
     * lost the session: a page instead of the answer, or the marker of ISU's own scripts, which then sign the user
     * out. Nothing was changed then.
     */
    suspend fun call(call: ApexCall): String? {
        val fetched = client.post(this, SHOW, ItmoIdWebWalk.Post(call.contentType, call.body.encodeToByteArray(), call.script))
            ?: return null
        val answer = fetched.body
        return answer.takeUnless { it.trimStart().startsWith("<") || SIGNED_OUT in it || EXPIRED_COOKIE in it }
    }

    /**
     * Submits a page's own form ([ApexForm.submission]) to `wwv_flow.accept` as a browser does, and follows ISU's
     * redirect. This CHANGES the user's data in ISU and is only for a change the user makes by hand in the app
     * (ADR 0037). The page ISU answered with is returned: a page of [app] after APEX's branch, or the answer of
     * `wwv_flow.accept` itself (an error page, a page with validation messages). Null when ISU lost the session: the
     * redirects reached ITMO.ID's sign-in, or ended in a session other than this one (APEX signed in anew and ran
     * nothing of the submit).
     */
    suspend fun submit(app: Int, submission: ApexSubmission): IsuPage? {
        val post = ItmoIdWebWalk.Post(submission.contentType, submission.body, script = false)
        val fetched = client.post(this, ACCEPT, post) ?: return null
        val landed = fetched.sessionOf(app)
        if (landed == null && fetched.url.encodedPath.endsWith("/$ACCEPT").not()) return null
        if (landed != null && landed != id) return null
        return IsuPage(fetched.url.toString(), fetched.body)
    }

    /**
     * A file ISU serves at [query] (`f?p=<app>:0::<download request>...`, as the page links it), at most [maxBytes];
     * null when ISU lost the session (a page instead of the file).
     */
    suspend fun download(query: String, maxBytes: Int): ByteArray? {
        val fetched = client.file(this, query, maxBytes) ?: return null
        return fetched.bytes.takeUnless { fetched.html }
    }

    override fun toString(): String = "IsuSession(redacted)"

    private companion object {
        const val SHOW = "wwv_flow.show"
        const val ACCEPT = "wwv_flow.accept"
        /** What ISU's `ajax.js` takes for a lost session (`isExitCond`) before it signs the user out. */
        const val SIGNED_OUT = "c2adf6ecc220f2711801d6e466340183"
        const val EXPIRED_COOKIE = "expired cookie"
    }
}

/** A page ISU served and the address it was served at; it holds the session number and the user's data: never logged. */
class IsuPage(val url: String, val html: String) {
    override fun toString(): String = "IsuPage(redacted)"
}

/** ISU answered something the client does not expect; the message names no cookie, session or page content. */
class IsuException(message: String) : Exception(message)
