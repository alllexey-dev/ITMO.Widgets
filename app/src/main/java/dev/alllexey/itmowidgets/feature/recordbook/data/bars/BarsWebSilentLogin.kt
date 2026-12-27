package dev.alllexey.itmowidgets.feature.recordbook.data.bars

import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.alllexey.itmoapi.bars.auth.BarsLogin
import dev.alllexey.itmowidgets.core.result.AppError
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Headless copy of the interactive flow: same official URLs, no JavaScript bridge, no token reading. */
class BarsWebSilentLogin(
    private val context: Context,
    private val auth: BarsLogin
) : BarsSilentLogin {
    @Suppress("SetJavaScriptEnabled")
    override suspend fun authorizationCode(state: String): String? = withContext(Dispatchers.Main.immediate) {
        val web = WebView(context)
        try {
            val answer = withTimeoutOrNull(TIMEOUT_MS) {
                suspendCancellableCoroutine<Answer> { continuation ->
                    fun finish(code: String?) { if (continuation.isActive) continuation.resume(Answer(code)) }
                    fun fail(error: AppError) { if (continuation.isActive) continuation.resumeWithException(BarsFailure(error)) }
                    fun handle(url: String): Boolean {
                        if (auth.isCallback(url)) { finish(auth.extractCode(url, state)); return true }
                        if (auth.isAllowedPage(url)) return false
                        finish(null)
                        return true
                    }
                    web.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        cacheMode = WebSettings.LOAD_NO_CACHE
                    }
                    CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)
                    web.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            request.isForMainFrame && handle(request.url.toString())
                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            if (url != null && handle(url)) view.stopLoading()
                        }
                        override fun onPageFinished(view: WebView, url: String?) {
                            // A rendered ITMO.ID page is a sign-in form: only the user can continue from here.
                            if (url != null && !auth.isCallback(url)) finish(null)
                        }
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) fail(AppError.Network)
                        }
                        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                            handler.cancel()
                            // The cancelled load may end in onPageFinished alone, which would look like the form.
                            if (auth.isAllowedPage(error.url)) fail(AppError.Network)
                        }
                        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                            if (request.isForMainFrame) fail(AppError.Unknown())
                        }
                    }
                    web.loadUrl(auth.loginUrl(state))
                }
            } ?: throw BarsFailure(AppError.Network)
            answer.code
        } finally {
            web.stopLoading()
            web.webViewClient = WebViewClient()
            web.destroy()
        }
    }

    /** ITMO.ID's answer; without a [code] it wants the user. */
    private class Answer(val code: String?)

    private companion object { const val TIMEOUT_MS = 20_000L }
}
