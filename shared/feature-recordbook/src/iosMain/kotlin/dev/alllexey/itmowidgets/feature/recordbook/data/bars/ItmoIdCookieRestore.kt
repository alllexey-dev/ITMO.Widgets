package dev.alllexey.itmowidgets.feature.recordbook.data.bars

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Puts the ITMO.ID sign-in of the Keychain copy ([KeychainItmoIdCookies.identity]) back into WebKit's store when the
 * store has none. A sign-in without `Запомнить меня`, or through VK ID or Yandex, gets it as a session cookie, and
 * WebKit forgets those with the process, while Android's `CookieManager` keeps them. It runs before a page that signs
 * in with ITMO.ID's session loads, never before the app's own sign-in page, which starts from an empty store. Nothing
 * but the failure's type is logged.
 */
class ItmoIdCookieRestore(
    private val source: WebKitCookieSource,
    private val target: WebKitCookieTarget,
    private val cookies: KeychainItmoIdCookies,
    private val dispatchers: AppDispatchers,
    private val log: AppLog,
) {

    /** False when a store could not be read: WebKit's cookies must not replace the Keychain copy then. */
    suspend fun run(): Boolean = try {
        withContext(dispatchers.main) {
            if (source.readAll().none { it.isIdentity }) cookies.identity()?.let { put(it) }
        }
        true
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (failure: Exception) {
        log.warn(TAG, "Could not restore the ITMO.ID cookie: ${failure::class.simpleName}")
        false
    }

    private suspend fun put(cookie: WebKitCookie) = suspendCancellableCoroutine { continuation ->
        target.setWebKitCookie(cookie) { if (continuation.isActive) continuation.resume(Unit) }
    }

    private val WebKitCookie.isIdentity: Boolean
        get() = name == KeychainItmoIdCookies.IDENTITY &&
            domain.trimStart('.').lowercase() == KeychainItmoIdCookies.ITMO_ID_HOST

    private companion object {
        const val TAG = "ItmoIdCookies"
    }
}
