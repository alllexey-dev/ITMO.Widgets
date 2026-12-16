package dev.alllexey.itmowidgets.feature.requests.data

import dev.alllexey.itmoapi.core.MyItmoException
import dev.alllexey.itmowidgets.core.network.asAppError
import dev.alllexey.itmowidgets.core.network.isCausedByNetworkFailure
import dev.alllexey.itmowidgets.core.result.AppError

/** How a write to My ITMO (a submit, a cancel) failed when it is known that nothing changed. */
internal sealed interface WriteFailure {
    /** My ITMO refused with its own [text]. */
    data class Refused(val text: String) : WriteFailure

    /** Nothing changed: [error]. */
    data class Failed(val error: AppError) : WriteFailure
}

/**
 * What a failed write means: null when the answer was lost and the write may have gone through (no connection or a
 * timeout, a 5xx without My ITMO's text, an answer that cannot be read); otherwise the refusal or the error, with
 * nothing changed.
 */
internal fun classifyWriteFailure(e: Exception): WriteFailure? {
    if (e.isCausedByNetworkFailure()) return null
    val failure = generateSequence<Throwable>(e) { it.cause }.take(MAX_CAUSES).filterIsInstance<MyItmoException>().firstOrNull()
        ?: return null
    return when (failure) {
        is MyItmoException.Network, is MyItmoException.Decode, is MyItmoException.Empty -> null
        is MyItmoException.Auth -> WriteFailure.Failed(AppError.Unauthorized)
        is MyItmoException.Http -> if (failure.status >= SERVER_ERROR) null else WriteFailure.Failed(failure.asAppError())
        is MyItmoException.Api -> {
            val text = failure.serverMessage?.trim().orEmpty()
            when {
                failure.errorCode == UNAUTHORIZED -> WriteFailure.Failed(AppError.Unauthorized)
                text.isNotEmpty() -> WriteFailure.Refused(text)
                failure.status >= SERVER_ERROR -> null
                else -> WriteFailure.Failed(failure.asAppError())
            }
        }
    }
}

private const val SERVER_ERROR = 500
private const val UNAUTHORIZED = 401
private const val MAX_CAUSES = 16
