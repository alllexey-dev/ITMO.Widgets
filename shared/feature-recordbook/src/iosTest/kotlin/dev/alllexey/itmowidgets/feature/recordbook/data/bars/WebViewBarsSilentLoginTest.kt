package dev.alllexey.itmowidgets.feature.recordbook.data.bars

import dev.alllexey.itmoapi.bars.auth.BarsLogin
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.testing.InMemorySecureStore
import dev.alllexey.itmowidgets.core.testing.RecordingAppLog
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** The hidden-WebView renewal over a scripted [HiddenBarsWebView]: Kotlin keeps the callback, state and time limit. */
@OptIn(ExperimentalCoroutinesApi::class)
class WebViewBarsSilentLoginTest {

    private val login = BarsLogin(MockEngine { respond("") })
    private val web = ScriptedWebView()
    private val secrets = InMemorySecureStore()
    private lateinit var cookies: KeychainItmoIdCookies

    @Test
    fun theExactCallbackWithTheSameStateYieldsTheCode() = runScenario { silentLogin ->
        web.answer = { url -> callback(state(url)) }

        assertEquals("synthetic-code", silentLogin.authorizationCode("synthetic-state"))
        assertEquals(listOf(login.loginUrl("synthetic-state")), web.loads)
    }

    @Test
    fun aCallbackWithAnotherStateIsRejected() = runScenario { silentLogin ->
        web.answer = { callback("another-state") }

        assertNull(silentLogin.authorizationCode("synthetic-state"))
    }

    @Test
    fun aSignInFormOrAStoppedFlowYieldsNoCode() = runScenario { silentLogin ->
        web.answer = { BarsWebAnswer.SignInRequired }

        assertNull(silentLogin.authorizationCode("synthetic-state"))
    }

    @Test
    fun aPageThatFailedIsARetriableFailureNotAnEndedSession() = runScenario { silentLogin ->
        for (error in listOf(AppError.Network, AppError.Unknown())) {
            web.answer = { BarsWebAnswer.Failed(error) }

            assertEquals(error, failure(silentLogin))
        }
    }

    @Test
    fun aFlowThatDoesNotFinishInTimeIsCancelledAsANetworkFailure() = runScenario { silentLogin ->
        web.answer = ScriptedWebView.NEVER

        assertEquals(AppError.Network, failure(silentLogin))
        assertEquals(1, web.cancels)
    }

    @Test
    fun everyRunCopiesTheCookiesItmoIdMayHaveReissued() = runScenario { silentLogin ->
        web.answer = { BarsWebAnswer.SignInRequired }
        web.cookies = listOf(WebKitCookie("KEYCLOAK_IDENTITY", "identity", "id.itmo.ru", "/", true, null))

        silentLogin.authorizationCode("synthetic-state")

        assertTrue(KeychainItmoIdCookies.ITEM in secrets.values)
    }

    @Test
    fun aSignInWebKitForgotWithTheAppIsRestoredAndRenews() = runScenario { silentLogin ->
        signInWithoutRememberMe()
        web.restartApp()
        web.answer = ::itmoId

        assertEquals("synthetic-code", silentLogin.authorizationCode("synthetic-state"))
        assertEquals(setOf("KEYCLOAK_IDENTITY=identity", "KEYCLOAK_SESSION=session"), keychainCookies())
        // The next launch renews again.
        web.restartApp()
        assertEquals("synthetic-code", silentLogin.authorizationCode("synthetic-state"))
    }

    @Test
    fun aRestoredSignInSurvivesAPageThatDidNotLoad() = runScenario { silentLogin ->
        signInWithoutRememberMe()
        web.restartApp()
        web.answer = { BarsWebAnswer.Failed(AppError.Network) }

        assertEquals(AppError.Network, failure(silentLogin))
        assertEquals(setOf("KEYCLOAK_IDENTITY=identity", "KEYCLOAK_SESSION=session"), keychainCookies())
    }

    @Test
    fun aSignInItmoIdNoLongerAcceptsLeavesTheKeychainToo() = runScenario { silentLogin ->
        signInWithoutRememberMe()
        web.restartApp()
        web.answer = {
            // Keycloak expires the cookie of an ended session and shows the form.
            web.cookies = web.cookies.filter { it.name != KeychainItmoIdCookies.IDENTITY }
            BarsWebAnswer.SignInRequired
        }

        assertNull(silentLogin.authorizationCode("synthetic-state"))
        assertEquals(setOf("KEYCLOAK_SESSION=session"), keychainCookies())
    }

    @Test
    fun webKitsOwnSignInIsNotReplaced() = runScenario { silentLogin ->
        signInWithoutRememberMe()
        web.cookies = listOf(identity("newer"))
        web.answer = ::itmoId

        assertEquals("synthetic-code", silentLogin.authorizationCode("synthetic-state"))
        assertEquals(setOf("KEYCLOAK_IDENTITY=newer"), keychainCookies())
    }

    @Test
    fun aStoreThatCannotBeReadKeepsTheKeychainCopy() = runScenario { silentLogin ->
        signInWithoutRememberMe()
        web.restartApp()
        web.failReads = true
        web.answer = { BarsWebAnswer.SignInRequired }

        assertNull(silentLogin.authorizationCode("synthetic-state"))
        web.failReads = false
        assertEquals(setOf("KEYCLOAK_IDENTITY=identity", "KEYCLOAK_SESSION=session"), keychainCookies())
    }

    @Test
    fun theNavigationFollowsTheBarsLoginChecks() {
        val navigation = BarsWebNavigation(login)

        assertEquals(BarsWebStep.ALLOW, navigation.step(login.loginUrl("synthetic-state")))
        assertEquals(BarsWebStep.CALLBACK, navigation.step("${login.configuration.redirectUri}?state=x&code=y"))
        assertEquals(BarsWebStep.STOP, navigation.step("https://example.com/"))
        assertEquals(BarsWebStep.STOP, navigation.step("http://id.itmo.ru/auth/realms/itmo/"))
        assertEquals(BarsWebStep.STOP, navigation.step("https://bars.itmo.ru/other"))
    }

    private fun runScenario(block: suspend TestScope.(WebViewBarsSilentLogin) -> Unit) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val dispatchers = AppDispatchers(dispatcher, dispatcher, dispatcher)
        cookies = KeychainItmoIdCookies(secrets, Clock.System, dispatchers)
        val export = ItmoIdCookieExport(web, cookies, dispatchers, RecordingAppLog())
        val restore = ItmoIdCookieRestore(web, web, cookies, dispatchers, RecordingAppLog())
        block(WebViewBarsSilentLogin(web, login, restore, export, dispatchers, 20.seconds))
    }

    /** What ITMO.ID leaves without `Запомнить меня`: the sign-in for the browser session, `KEYCLOAK_SESSION` for long. */
    private suspend fun signInWithoutRememberMe() {
        val expires = (Clock.System.now() + 90.days).toEpochMilliseconds()
        web.cookies = listOf(
            identity("identity"),
            WebKitCookie("KEYCLOAK_SESSION", "session", "id.itmo.ru", ScriptedWebView.REALM, true, expires),
        )
        cookies.replaceFromWebKit(web.cookies)
    }

    private fun identity(value: String) =
        WebKitCookie(KeychainItmoIdCookies.IDENTITY, value, "id.itmo.ru", ScriptedWebView.REALM, true, null)

    /** ITMO.ID: a code for a signed-in browser, the form for any other. */
    private fun itmoId(url: String): BarsWebAnswer =
        callback(state(url)).takeIf { web.cookies.any { it.name == KeychainItmoIdCookies.IDENTITY } }
            ?: BarsWebAnswer.SignInRequired

    private fun callback(state: String): BarsWebAnswer =
        BarsWebAnswer.Callback("${login.configuration.redirectUri}?state=$state&code=synthetic-code")

    private suspend fun failure(silentLogin: WebViewBarsSilentLogin): AppError =
        assertFailsWith<BarsFailure> { silentLogin.authorizationCode("synthetic-state") }.error

    private suspend fun keychainCookies(): Set<String> =
        cookies.cookieHeader(login.loginUrl("next")).orEmpty().split("; ").toSet()

    private fun state(url: String): String = url.substringAfter("state=").substringBefore('&')

    /** Answers each load at once with [answer], or never for [NEVER]. */
    private class ScriptedWebView : HiddenBarsWebView, WebKitCookieSource, WebKitCookieTarget {
        var answer: ((String) -> BarsWebAnswer)? = null
        var cookies: List<WebKitCookie> = emptyList()
        val loads = mutableListOf<String>()
        var cancels = 0
        var failReads = false

        /** WebKit keeps session cookies only while the app's process lives. */
        fun restartApp() {
            cookies = cookies.filter { it.expiresAtEpochMillis != null }
        }

        override fun loadHiddenBarsPage(
            url: String,
            navigation: BarsWebNavigation,
            completion: (BarsWebAnswer) -> Unit,
        ): BarsWebLoad {
            loads += url
            answer.takeIf { it !== NEVER }?.let { completion(it(url)) }
            return object : BarsWebLoad {
                override fun cancel() {
                    cancels += 1
                }
            }
        }

        override fun webKitCookies(completion: (List<WebKitCookie>) -> Unit) {
            check(!failReads) { "synthetic" }
            completion(cookies)
        }

        override fun setWebKitCookie(cookie: WebKitCookie, completion: () -> Unit) {
            cookies = cookies.filter { it.name != cookie.name } + cookie
            completion()
        }

        companion object {
            const val REALM = "/auth/realms/itmo/"
            val NEVER: (String) -> BarsWebAnswer = { error("never answers") }
        }
    }
}
