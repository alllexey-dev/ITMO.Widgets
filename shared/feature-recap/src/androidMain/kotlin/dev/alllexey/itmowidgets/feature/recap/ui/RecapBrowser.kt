package dev.alllexey.itmowidgets.feature.recap.ui

import android.annotation.SuppressLint
import android.content.Context
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.graphics.toArgb
import androidx.core.net.toUri
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapLoadError
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapMessages
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapParticles

/** What happens to the page; every call comes on the main thread. */
internal interface RecapBrowserListener {
    fun onMessage(text: String)

    /** The page's own address changed: the student turned a page. */
    fun onAddress(url: String) {}
    fun onFailed(error: RecapLoadError)
    fun onGone()
}

/**
 * The web view of the recap's page at [url]. It opens nothing but the page's own origin, hears messages only from it
 * and lives in a profile without cookies, apart from the app's other web views. A web view older than the profiles shows
 * the page in the common one: the page keeps nothing there, and the cookies stay on for the sign-in pages.
 */
@SuppressLint("SetJavaScriptEnabled")
internal class RecapBrowser(context: Context, url: String, private val listener: RecapBrowserListener) {

    private val origin = url.toUri().let { "${it.scheme}://${it.encodedAuthority}" }
    private var page: JavaScriptReplyProxy? = null

    val view: WebView = WebView(context).apply {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            WebViewCompat.setProfile(this, PROFILE)
            ProfileStore.getInstance().getProfile(PROFILE)?.cookieManager?.setAcceptCookie(false)
        }
        // Without a size of its own to match, the page's `vh` is zero.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(rgb(RecapParticles.NIGHT).toArgb())
        overScrollMode = View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            setGeolocationEnabled(false)
            // The page draws and measures its words itself.
            textZoom = 100
            // The page plays the video it has just recorded.
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        webViewClient = Client()
        WebViewCompat.addWebMessageListener(this, RecapMessages.BRIDGE, setOf(origin)) { _, message, _, isMainFrame, reply ->
            if (isMainFrame) {
                page = reply
                message.data?.let(listener::onMessage)
            }
        }
        loadUrl(url)
    }

    fun send(text: String) {
        page?.postMessage(text)
    }

    fun destroy() {
        page = null
        view.stopLoading()
        view.destroy()
    }

    private inner class Client : WebViewClient() {

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            request.url.let { "${it.scheme}://${it.encodedAuthority}" } != origin

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            if (url.startsWith("$origin/")) listener.onAddress(url)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            listener.onFailed(if (error.errorCode in NO_NETWORK) RecapLoadError.OFFLINE else RecapLoadError.BROKEN)
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (request.isForMainFrame) listener.onFailed(RecapLoadError.BROKEN)
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            if (error.url.startsWith("$origin/")) listener.onFailed(RecapLoadError.BROKEN)
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            page = null
            listener.onGone()
            return true
        }
    }

    companion object {
        private const val PROFILE = "itmo-recap"

        private val NO_NETWORK = setOf(
            WebViewClient.ERROR_HOST_LOOKUP,
            WebViewClient.ERROR_CONNECT,
            WebViewClient.ERROR_TIMEOUT,
            WebViewClient.ERROR_IO,
        )

        /** Without messages the page cannot get the year; whether it can draw itself it says on its own. */
        fun isSupported(context: Context): Boolean = WebViewCompat.getCurrentWebViewPackage(context) != null &&
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
    }
}
