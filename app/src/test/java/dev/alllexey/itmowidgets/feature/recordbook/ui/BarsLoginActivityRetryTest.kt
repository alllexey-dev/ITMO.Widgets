package dev.alllexey.itmowidgets.feature.recordbook.ui

import android.app.Application
import android.net.Uri
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.SyntheticWebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.di.bridge.StopKoinRule
import dev.alllexey.itmowidgets.feature.recordbook.domain.BarsSessionRepository
import dev.alllexey.itmowidgets.feature.recordbook.presentation.BarsLoginViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** `Повторить` keeps the ITMO.ID session of the web store unless the account itself was refused. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BarsLoginActivityRetryTest {

    @get:Rule
    val stopKoin = StopKoinRule()

    private val bars = SyntheticBars()

    @Before
    fun setUp() {
        startKoin {
            modules(module { viewModel { BarsLoginViewModel(bars, get<SavedStateHandle>()) } })
        }
        CookieManager.getInstance().setCookie(ITMO_ID, "synthetic=session")
    }

    @Test
    fun `a retry after a page that did not open keeps the session`() {
        val activity = start()
        val browser = browser(activity)
        val first = shadowOf(browser).lastLoadedUrl

        browser.webViewClient.onReceivedError(browser, request(first), SyntheticWebResourceError(WebViewClient.ERROR_HOST_LOOKUP))
        retry(activity)

        assertEquals("synthetic=session", CookieManager.getInstance().getCookie(ITMO_ID))
        assertNotEquals(first, shadowOf(browser).lastLoadedUrl)
    }

    @Test
    fun `a retry after a network failure of the code exchange keeps the session`() {
        bars.answer = AppResult.Failure(AppError.Network)
        val activity = start()

        signIn(activity)
        retry(activity)

        assertEquals("synthetic=session", CookieManager.getInstance().getCookie(ITMO_ID))
    }

    @Test
    fun `a retry after another account forgets the session`() {
        bars.answer = AppResult.Failure(AppError.Forbidden)
        val activity = start()

        signIn(activity)
        retry(activity)

        assertNull(CookieManager.getInstance().getCookie(ITMO_ID))
    }

    private fun start(): BarsLoginActivity =
        Robolectric.buildActivity(BarsLoginActivity::class.java).setup().get().also { idle() }

    private fun browser(activity: BarsLoginActivity): WebView = activity.findViewById(R.id.login_web_view)

    private fun signIn(activity: BarsLoginActivity) {
        val browser = browser(activity)
        browser.webViewClient.shouldOverrideUrlLoading(browser, request("${SyntheticBars.CALLBACK}?code=synthetic-code"))
        idle()
    }

    private fun retry(activity: BarsLoginActivity) {
        val button = activity.findViewById<View>(R.id.login_retry_button)
        assertTrue(button.isShown)
        button.performClick()
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun request(url: String) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame() = true
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = "GET"
        override fun getRequestHeaders(): Map<String, String> = emptyMap()
    }

    private class SyntheticBars : BarsSessionRepository {
        var answer: AppResult<Unit> = AppResult.Success(Unit)

        override fun loginUrl(state: String): String = "https://bars.example/login?state=$state"

        override fun isCallback(url: String): Boolean = url.startsWith(CALLBACK)

        override suspend fun completeLogin(callbackUrl: String, expectedState: String): AppResult<Unit> = answer

        companion object {
            const val CALLBACK = "https://bars.example/callback"
        }
    }

    private companion object {
        const val ITMO_ID = "https://id.example/"
    }
}
