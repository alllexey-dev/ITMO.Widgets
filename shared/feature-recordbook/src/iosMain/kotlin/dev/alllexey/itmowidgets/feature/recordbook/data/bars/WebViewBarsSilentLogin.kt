package dev.alllexey.itmowidgets.feature.recordbook.data.bars

import dev.alllexey.itmoapi.bars.auth.BarsLogin
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The iOS [BarsSilentLogin] (11 row 13): Android's headless `BarsWebSilentLogin` as a hidden `WKWebView` on the
 * shared WebKit store, which Swift runs ([HiddenBarsWebView]). The official authorization URL of the `bars` client
 * loads with ITMO.ID's SSO cookies; only the exact callback with the same `state` yields a code ([BarsLogin]'s checks),
 * any other page stops the flow, and a rendered ITMO.ID page means the user must sign in; a page that failed or did
 * not load in time is a [BarsFailure]. The page loads after [ItmoIdCookieRestore], and the run then copies the cookies
 * ITMO.ID may have re-issued or removed ([ItmoIdCookieExport]); without the restore WebKit's store says nothing about
 * the session, and the copy stays. The code is never logged.
 */
class WebViewBarsSilentLogin internal constructor(
    private val web: HiddenBarsWebView,
    private val login: BarsLogin,
    private val restore: ItmoIdCookieRestore,
    private val export: ItmoIdCookieExport,
    private val dispatchers: AppDispatchers,
    private val timeout: Duration,
) : BarsSilentLogin {

    constructor(
        web: HiddenBarsWebView,
        login: BarsLogin,
        restore: ItmoIdCookieRestore,
        export: ItmoIdCookieExport,
        dispatchers: AppDispatchers,
    ) : this(web, login, restore, export, dispatchers, TIMEOUT)

    override suspend fun authorizationCode(state: String): String? {
        var restored = false
        return try {
            val answer = withContext(dispatchers.main) {
                withTimeoutOrNull(timeout) {
                    restored = restore.run()
                    load(login.loginUrl(state))
                }
            }
            when (answer) {
                null -> throw BarsFailure(AppError.Network)
                is BarsWebAnswer.Callback -> login.extractCode(answer.url, state)
                BarsWebAnswer.SignInRequired -> null
                is BarsWebAnswer.Failed -> throw BarsFailure(answer.error)
            }
        } finally {
            if (restored) withContext(NonCancellable) { export.run() }
        }
    }

    private suspend fun load(url: String): BarsWebAnswer = suspendCancellableCoroutine { continuation ->
        val load = web.loadHiddenBarsPage(url, BarsWebNavigation(login)) { answer ->
            if (continuation.isActive) continuation.resume(answer)
        }
        continuation.invokeOnCancellation { load.cancel() }
    }

    private companion object {
        /** As Android's `BarsWebSilentLogin`. */
        val TIMEOUT = 20.seconds
    }
}
