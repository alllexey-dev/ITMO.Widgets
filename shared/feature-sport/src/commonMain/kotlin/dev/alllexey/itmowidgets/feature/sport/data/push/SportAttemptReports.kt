package dev.alllexey.itmowidgets.feature.sport.data.push

import dev.alllexey.itmoapi.core.MyItmoException
import dev.alllexey.itmoapi.myitmo.sport.SportSignResult
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptOutcome
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReasons
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReportRequest
import dev.alllexey.itmowidgets.core.network.isCausedByNetworkFailure
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException

/**
 * Where the push booker leaves its attempt reports: the platform queues each for delivery outside the booking
 * (Android: `SportAttemptReportWork`). Never blocks for the network.
 */
fun interface SportAttemptReportQueue {
    suspend fun submit(report: SportAttemptReportRequest)

    companion object {
        /** Reports nothing: a push without an attempt key, or a caller with no queue. */
        val None = SportAttemptReportQueue { }
    }
}

/** The outcome and reason of an attempt report for one MyITMO answer. */
internal data class AttemptVerdict(val outcome: SportAttemptOutcome, val reason: String? = null)

/**
 * MyITMO's answer as the attempt report states it. Only [SportSignResult.RetryLater] needs a reason, and only what
 * its cause tells apart: a request or read timeout, any other failure before an answer (a connect timeout included),
 * a session MyITMO or ITMO.ID refused, and every other answer MyITMO gave.
 */
internal fun SportSignResult.attemptVerdict(): AttemptVerdict = when (this) {
    SportSignResult.Booked -> AttemptVerdict(SportAttemptOutcome.BOOKED)
    is SportSignResult.Rejected -> AttemptVerdict(SportAttemptOutcome.REJECTED)
    SportSignResult.Full -> AttemptVerdict(SportAttemptOutcome.FULL)
    is SportSignResult.RetryLater -> AttemptVerdict(SportAttemptOutcome.FAILED, failureReason(cause))
}

/** The reason of a sign-up that ended without MyITMO's answer, also for a failure MyItmoApi did not classify. */
internal fun failureReason(failure: Throwable): String = when {
    failure.inCauses { it is ConnectTimeoutException } -> SportAttemptReasons.NETWORK
    failure.inCauses { it is HttpRequestTimeoutException || it is SocketTimeoutException } -> SportAttemptReasons.TIMEOUT
    failure.isCausedByNetworkFailure() -> SportAttemptReasons.NETWORK
    failure.inCauses { it is MyItmoException.Auth || it is MyItmoException.Api && it.errorCode == 401 } ->
        SportAttemptReasons.AUTH
    else -> SportAttemptReasons.MYITMO_ERROR
}

private fun Throwable.inCauses(test: (Throwable) -> Boolean): Boolean {
    val seen = mutableSetOf<Throwable>()
    var current: Throwable? = this
    while (current != null && seen.add(current)) {
        if (test(current)) return true
        current = current.cause
    }
    return false
}
