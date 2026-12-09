package dev.alllexey.itmowidgets.feature.web.data

import android.content.Context
import android.webkit.WebView
import android.webkit.CookieManager
import android.webkit.WebStorage
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.session.WebStoreDataCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Web sessions must not survive native sign-out or switching to another account, nor does the file the browser
 * downloaded last ([downloads]).
 */
class WebSessionDataCleaner(
    private val context: Context,
    private val dispatchers: AppDispatchers,
    private val downloads: WebFileDownloader,
) : WebStoreDataCleaner {
    override suspend fun clearSessionData() {
        val cookies = withContext(Dispatchers.Main.immediate) {
            WebStorage.getInstance().deleteAllData()
            WebView(context).apply { clearCache(true); destroy() }
            CookieManager.getInstance().also { manager ->
                suspendCancellableCoroutine<Unit> { continuation ->
                    manager.removeAllCookies { if (continuation.isActive) continuation.resume(Unit) }
                }
            }
        }
        withContext(dispatchers.io) {
            cookies.flush()
            downloads.clear()
        }
    }
}
