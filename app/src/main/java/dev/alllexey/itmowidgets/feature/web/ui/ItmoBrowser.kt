package dev.alllexey.itmowidgets.feature.web.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSites
import dev.alllexey.itmowidgets.feature.web.domain.ItmoWebPolicy
import dev.alllexey.itmowidgets.feature.web.domain.ItmoWebScripts
import dev.alllexey.itmowidgets.feature.web.domain.WebDownload

/**
 * `ItmoWebScreen` over [browser]: the bar's title is the page's own or its site's name over the host of the last
 * official page, the slot is the browser's WebView, hidden while the error page covers it. [onCopyLink] and [onShare]
 * get that page's address. The Compose shell's `ItmoWeb` entry calls it.
 */
@Composable
fun ItmoWebContent(
    browser: ItmoBrowser,
    onClose: () -> Unit,
    onCopyLink: (url: String) -> Unit,
    onShare: (url: String) -> Unit,
    snackbarHostState: SnackbarHostState,
    onToggleDesktop: (() -> Unit)? = null,
) {
    val host = browser.lastTrustedUrl.toUri().host
    ItmoWebScreen(
        state = browser.screenState,
        title = itmoWebTitle(browser.title, host),
        host = host,
        canGoForward = browser.canGoForward,
        actions = ItmoWebActions(
            onClose = onClose,
            onReload = browser::loadPage,
            onForward = { browser.goForward() },
            onOpenExternal = browser::openCurrentExternally,
            onCopyLink = { onCopyLink(browser.lastTrustedUrl) },
            onShare = { onShare(browser.lastTrustedUrl) },
            onToggleDesktop = onToggleDesktop,
        ),
        desktop = browser.desktop,
        browser = { modifier ->
            AndroidView(
                factory = browser::create,
                modifier = modifier,
                onRelease = browser::release,
                // The error page covers the slot, but only a hidden view keeps its touches and TalkBack away.
                update = { it.isVisible = browser.screenState != ItmoWebState.Failed },
            )
        },
        snackbarHostState = snackbarHostState,
    )
}

/** Opens [url] in another app; [onFailed] when none can. */
fun openExternalPage(context: Context, url: String, onFailed: () -> Unit) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        onFailed()
    }
}

/**
 * One browser of the university websites: at most one WebView at a time, the last official page with its title, the
 * failure and the saved history, and the screen state derived from the WebView's callbacks. A host creates the
 * WebView through [create] and releases it through [release], forwards resume and pause, Back through [goBack]
 * (while [canGoBack]), and saves and restores through [save] and [restore]. It starts at [startUrl], an official page
 * (`ItmoWebPolicy.startUrl`). [openExternal] opens a page outside the app; [onDownload] gets a file an official page
 * offers; [chooseFiles] shows the system's picker for a page's file field and answers false when it cannot.
 * [onBrowserCreated] and [interceptRequest] are hooks for debug hosts.
 */
class ItmoBrowser(
    private val openExternal: (url: String) -> Unit,
    startUrl: String = ItmoWebPolicy.HOME_URL,
    private val onDownload: (WebDownload) -> Unit = {},
    private val chooseFiles: (picker: Intent, onChosen: (Array<Uri>?) -> Unit) -> Boolean = { _, _ -> false },
    private val onBrowserCreated: (WebView) -> Unit = {},
    private val interceptRequest: (WebResourceRequest) -> WebResourceResponse? = { null },
) {
    private var web: WebView? = null
    private var browserState: Bundle? = null
    private var failed = false

    /** The last official page the browser started; its host is the bar's subtitle. */
    var lastTrustedUrl by mutableStateOf(startUrl.takeIf(ItmoWebPolicy::isInternal) ?: ItmoWebPolicy.HOME_URL)
        private set
    var screenState by mutableStateOf(ItmoWebState.Loading)
        private set

    /** The title of the shown page; empty until the page names itself. */
    var title by mutableStateOf("")
        private set

    /**
     * Whether the shown WebView has history to go back to. While it is false a host leaves Back to the screen's own
     * handler, so the predictive gesture previews leaving the screen.
     */
    var canGoBack by mutableStateOf(false)
        private set

    var canGoForward by mutableStateOf(false)
        private set

    /** The page shows the site's desktop version: a computer's user agent and a page as wide as one. */
    var desktop by mutableStateOf(false)
        private set

    /** Switches [desktop] and loads the page again in that version. */
    fun applyDesktop(desktop: Boolean) {
        if (this.desktop == desktop) return
        this.desktop = desktop
        web?.let { page ->
            applyLayout(page)
            page.reload()
        }
    }

    /** The desktop viewport script of the shown site while [desktop]; removed when the mode goes off. */
    private var desktopScript: ScriptHandler? = null

    private fun applyLayout(page: WebView) = with(page.settings) {
        desktopScript?.remove()
        desktopScript = null
        val hosts = ItmoSites.of(lastTrustedUrl.toUri().host)?.hosts
        if (desktop && hosts != null && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = ItmoWebScripts.desktopViewport(hosts)
            desktopScript = WebViewCompat.addDocumentStartJavaScript(page, script.source, script.origins)

        }
        userAgentString = if (desktop) desktopUserAgent(WebSettings.getDefaultUserAgent(page.context)) else null
        useWideViewPort = desktop
        loadWithOverviewMode = desktop
        setSupportZoom(desktop)
        builtInZoomControls = desktop
        displayZoomControls = false
    }

    /** The WebView while a host shows it. */
    val page: WebView? get() = web

    /**
     * Restores what [save] wrote, if anything, and shows the failure or the loading line again; call it before the
     * first composition of a host's view creates the WebView.
     */
    fun restore(state: Bundle?) {
        lastTrustedUrl = state?.getString(STATE_URL)?.takeIf(ItmoWebPolicy::isInternal) ?: lastTrustedUrl
        failed = state?.getBoolean(STATE_ERROR, failed) ?: failed
        state?.getBundle(STATE_BROWSER)?.let { browserState = it }
        screenState = if (failed) ItmoWebState.Failed else ItmoWebState.Loading
    }

    /** The history of the shown WebView, or the one saved when it was released, with the page and the failure. */
    fun save(): Bundle {
        web?.let { page -> browserState = Bundle().also { page.saveState(it) } }
        return Bundle().apply {
            putBundle(STATE_BROWSER, browserState)
            putString(STATE_URL, lastTrustedUrl)
            putBoolean(STATE_ERROR, failed)
        }
    }

    fun create(context: Context): WebView = WebView(context).also { page ->
        // Fill the slot: a WebView that wraps its content gives pages a viewport height of 0, so `100vh` was 0 and
        // sites laid out by the screen height (My ITMO's sidebar) came out empty or cut off.
        page.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        web = page
        configure(page, context)
        onBrowserCreated(page)
        val saved = browserState
        if (!failed && (saved == null || page.restoreState(saved) == null)) loadPage()
        syncHistory()
    }

    fun loadPage() {
        val page = web ?: return
        failed = false
        screenState = ItmoWebState.Loading
        if (page.url == lastTrustedUrl) page.reload()
        else page.loadUrl(lastTrustedUrl)
    }

    /** Opens the last official page outside the app, for the menu's "open in the browser" item. */
    fun openCurrentExternally() = openExternal(lastTrustedUrl)

    /** One step back in the browser's history; false when there is none and Back leaves the screen. */
    fun goBack(): Boolean {
        val page = web
        if (page == null || !page.canGoBack()) return false
        failed = false
        page.goBack()
        syncHistory()
        return true
    }

    /** One step forward in the browser's history; false when there is none. */
    fun goForward(): Boolean {
        val page = web
        if (page == null || !page.canGoForward()) return false
        failed = false
        page.goForward()
        syncHistory()
        return true
    }

    fun onResume() { web?.onResume() }
    fun onPause() { web?.onPause() }

    /**
     * Saves the history and destroys [page] once: when the composition disposes the slot (the view lifecycle's
     * ON_DESTROY, before the host's view goes), or through [releaseShown] if it has not. Never on a recomposition.
     */
    fun release(page: WebView) {
        if (web !== page) return
        web = null
        canGoBack = false
        canGoForward = false
        browserState = Bundle().also { page.saveState(it) }
        page.stopLoading()
        page.webViewClient = WebViewClient()
        page.webChromeClient = null
        (page.parent as? ViewGroup)?.removeView(page)
        page.removeAllViews()
        page.destroy()
    }

    /** Releases the shown WebView, if the composition has not. */
    fun releaseShown() {
        web?.let(::release)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(page: WebView, context: Context) = with(page) {
        // A page that does not paint its own background is white, as in a browser: under a short page the app's
        // dark surface looked like a broken page.
        setBackgroundColor(Color.WHITE)
        // The app's own page scripts (ADR 0044), each on its site's origins only: they press a site's ITMO.ID sign-in.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            ItmoWebScripts.autoSignIn.forEach { WebViewCompat.addDocumentStartJavaScript(page, it.source, it.origins) }
        }
        applyLayout(page)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(this@with, false)
        }
        // A file an official page offers: the page stays, the host saves the file with the page's cookies.
        setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (web === page) onDownload(WebDownload(url, userAgent, contentDisposition, mimeType))
        }
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                interceptRequest(request)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                when (ItmoWebPolicy.navigation(request.url.toString(), request.isForMainFrame, request.hasGesture())) {
                    ItmoWebPolicy.Navigation.INTERNAL -> false
                    ItmoWebPolicy.Navigation.EXTERNAL -> { openExternal(request.url.toString()); true }
                    ItmoWebPolicy.Navigation.BLOCKED -> { if (request.isForMainFrame) showError(); true }
                }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                if (web === view) syncHistory()
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (web !== view) return
                if (url == null || !ItmoWebPolicy.isInternal(url)) {
                    view.stopLoading()
                    showError()
                    return
                }
                lastTrustedUrl = url
                this@ItmoBrowser.title = ""
                // WebView can deliver HTTP failure before onPageStarted. Only an explicit
                // retry or Back clears that failure; a late callback must not hide the error.
                if (!failed) screenState = ItmoWebState.Loading
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (web !== view || failed) return
                screenState = ItmoWebState.Shown
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (web === view && request.isForMainFrame) showError()
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                if (web === view && request.isForMainFrame) showError()
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                if (web === view) showError()
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean = true

            override fun onReceivedTitle(view: WebView, pageTitle: String?) {
                // Before a page names itself WebView reports its address; the bar shows the site's name instead.
                if (web === view) this@ItmoBrowser.title = pageTitle?.takeUnless { it.startsWith("http://") || it.startsWith("https://") }.orEmpty()
            }

            override fun onShowFileChooser(
                view: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean {
                val shown = web === view && chooseFiles(fileChooserParams.createIntent()) { filePathCallback.onReceiveValue(it) }
                // The page waits for an answer either way; none lets it ask again.
                if (!shown) filePathCallback.onReceiveValue(null)
                return true
            }

            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (web === view && !failed) {
                    screenState = if (newProgress < 100) ItmoWebState.Loading else ItmoWebState.Shown
                }
            }
        }
    }

    private fun syncHistory() {
        canGoBack = web?.canGoBack() == true
        canGoForward = web?.canGoForward() == true
    }

    private fun showError() {
        failed = true
        screenState = ItmoWebState.Failed
    }

    private companion object {
        const val STATE_BROWSER = "itmo_web_browser"
        const val STATE_URL = "itmo_web_url"
        const val STATE_ERROR = "itmo_web_error"
    }
}

/**
 * The user agent of a computer's Chrome of the same version as [mobile], WebView's own: sites that pick a layout by
 * user agent serve their desktop version. Without a Chrome version in [mobile] a current one stands in.
 */
internal fun desktopUserAgent(mobile: String): String {
    val chrome = Regex("""Chrome/([\d.]+)""").find(mobile)?.groupValues?.get(1) ?: "140.0.0.0"
    return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chrome Safari/537.36"
}
