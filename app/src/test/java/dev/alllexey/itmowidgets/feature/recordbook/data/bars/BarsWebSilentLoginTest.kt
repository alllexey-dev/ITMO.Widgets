package dev.alllexey.itmowidgets.feature.recordbook.data.bars

import android.app.Application
import android.net.Uri
import android.net.http.SslCertificate
import android.net.http.SslError
import android.os.Looper
import android.webkit.SslErrorHandler
import android.webkit.SyntheticWebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.alllexey.itmoapi.bars.auth.BarsLogin
import dev.alllexey.itmoapi.core.defaultEngine
import dev.alllexey.itmowidgets.core.result.AppError
import java.time.Duration
import java.util.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWebView

/**
 * The hidden renewal tells ITMO.ID's sign-in form (null: only the user can go on) from a failure that a retry may
 * fix ([BarsFailure]). The browser is Robolectric's shadow, so nothing here talks to a real host.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [BarsWebSilentLoginTest.HiddenWebView::class])
class BarsWebSilentLoginTest {

    private val engine = defaultEngine()
    private val login = BarsLogin(engine)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @After
    fun tearDown() {
        scope.cancel()
        engine.close()
    }

    @Test
    fun `the callback with the same state yields the code`() {
        val renewal = start()

        client.shouldOverrideUrlLoading(browser, request("${login.configuration.redirectUri}?state=$STATE&code=synthetic-code"))
        idle()

        assertEquals("synthetic-code", renewal.getCompleted())
    }

    @Test
    fun `a rendered sign-in form is an ended session`() {
        val renewal = start()

        client.onPageFinished(browser, page)
        idle()

        assertNull(renewal.getCompleted())
    }

    @Test
    fun `a failed load is a network failure, not an ended session`() {
        val renewal = start()

        client.onReceivedError(browser, request(page), SyntheticWebResourceError(WebViewClient.ERROR_HOST_LOOKUP))
        // Chromium finishes the page it shows instead of the failed one.
        client.onPageFinished(browser, page)
        idle()

        assertEquals(AppError.Network, renewal.failure())
    }

    @Test
    fun `a rejected certificate is a network failure, not an ended session`() {
        val renewal = start()
        val handler = Shadow.newInstanceOf(SslErrorHandler::class.java)

        val certificate = SslCertificate("CN=synthetic", "CN=synthetic", Date(0), Date(0))
        client.onReceivedSslError(browser, handler, SslError(SslError.SSL_UNTRUSTED, certificate, page))
        client.onPageFinished(browser, page)
        idle()

        assertEquals(AppError.Network, renewal.failure())
        assertTrue(shadowOf(handler).wasCancelCalled())
        assertFalse(shadowOf(handler).wasProceedCalled())
    }

    @Test
    fun `an HTTP error is a retriable failure, not an ended session`() {
        val renewal = start()

        client.onReceivedHttpError(browser, request(page), WebResourceResponse("text/html", "utf-8", 503, "Unavailable", emptyMap(), null))
        client.onPageFinished(browser, page)
        idle()

        assertEquals(AppError.Unknown(), renewal.failure())
    }

    @Test
    fun `an error of a page's own resource does not end the renewal`() {
        val renewal = start()

        client.onReceivedError(browser, request("https://id.itmo.ru/logo.png", mainFrame = false), SyntheticWebResourceError(WebViewClient.ERROR_CONNECT))
        idle()

        assertFalse(renewal.isCompleted)
    }

    @Test
    fun `a page that does not load in time is a network failure, not an ended session`() {
        val renewal = start()

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(21))

        assertEquals(AppError.Network, renewal.failure())
        assertTrue(shadowOf(browser).wasDestroyCalled())
    }

    private val page: String get() = login.loginUrl(STATE)

    private val browser: WebView get() = checkNotNull(HiddenWebView.browser)

    private lateinit var client: WebViewClient

    private fun start(): Deferred<String?> {
        val renewal = scope.async { BarsWebSilentLogin(RuntimeEnvironment.getApplication(), login).authorizationCode(STATE) }
        idle()
        client = shadowOf(browser).webViewClient
        assertEquals(page, shadowOf(browser).lastLoadedUrl)
        return renewal
    }

    private fun Deferred<String?>.failure(): AppError? {
        assertTrue(isCompleted)
        return (getCompletionExceptionOrNull() as? BarsFailure)?.error
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun request(url: String, mainFrame: Boolean = true) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = mainFrame
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = "GET"
        override fun getRequestHeaders(): Map<String, String> = emptyMap()
    }

    /** Keeps the browser that the renewal makes for itself; a load calls nothing back until the test does. */
    @Implements(WebView::class)
    class HiddenWebView : ShadowWebView() {
        @RealObject private lateinit var self: WebView

        @Implementation
        public override fun loadUrl(url: String) {
            performNoPageLoadClientCallbacks()
            browser = self
            super.loadUrl(url)
        }

        companion object {
            var browser: WebView? = null
        }
    }

    private companion object {
        const val STATE = "synthetic-state"
    }
}
