package dev.alllexey.itmowidgets.feature.map.data.booking

import dev.alllexey.itmoapi.core.MyItmoException
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Runs the booking read [block] up to [attempts] times while it fails with a server error (HTTP 5xx): the booking
 * service, `roomsInCategory` most of all, sometimes answers 500 and succeeds on a retry. Only reads: a write that
 * failed may have been carried out. Waits [step] times the attempt number between tries.
 */
internal suspend fun <T> retryingRead(attempts: Int = READ_ATTEMPTS, step: Duration = RETRY_STEP, block: suspend () -> T): T {
    repeat(attempts - 1) { attempt ->
        try {
            return block()
        } catch (failure: MyItmoException) {
            if (!failure.isServerError()) throw failure
            delay(step * (attempt + 1))
        }
    }
    return block()
}

private fun MyItmoException.isServerError(): Boolean = when (this) {
    is MyItmoException.Http -> status in SERVER_ERRORS
    is MyItmoException.Api -> status in SERVER_ERRORS
    else -> false
}

private val SERVER_ERRORS = 500..599
internal const val READ_ATTEMPTS = 3
private val RETRY_STEP = 400.milliseconds
