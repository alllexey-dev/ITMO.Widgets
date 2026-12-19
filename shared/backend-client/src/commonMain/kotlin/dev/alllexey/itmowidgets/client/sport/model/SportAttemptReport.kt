package dev.alllexey.itmowidgets.client.sport.model

import dev.alllexey.itmowidgets.client.json.StrictEnumSerializer
import dev.alllexey.itmowidgets.client.json.WireInstantSerializer
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/**
 * What the device did with one sport queue push (`POST /api/sport/attempts/report`, Backend's "Attempt reports"):
 * [attempt] is the push's top-level `attempt` key as received, [lessonId] its lesson. [reason] is a short machine
 * code, `[a-z0-9_]{1,32}`, an open set ([SportAttemptReasons]). The instants are the device clock's: [receivedAt]
 * when the push was handed to the app, [startedAt] when the booking work began (null when it never did),
 * [finishedAt] when the device was done with the attempt. [priority] and [originalPriority] are the FCM priority the
 * message arrived and was sent with; null where the platform has none (iOS). Backend may use this report to schedule
 * retries or mark the corresponding queue entry satisfied. A report never makes a booking in My ITMO.
 */
@Serializable
data class SportAttemptReportRequest(
    val attempt: String,
    val lessonId: Long,
    val outcome: SportAttemptOutcome,
    val reason: String? = null,
    @Serializable(with = WireInstantSerializer::class) val receivedAt: Instant,
    @Serializable(with = WireInstantSerializer::class) val startedAt: Instant? = null,
    @Serializable(with = WireInstantSerializer::class) val finishedAt: Instant,
    val priority: PushPriority? = null,
    val originalPriority: PushPriority? = null,
) {
    init {
        require(attempt.length in 1..MAX_ATTEMPT_LENGTH) { "An attempt key is 1 to $MAX_ATTEMPT_LENGTH characters" }
        require(reason == null || REASON.matches(reason)) { "A reason is [a-z0-9_]{1,32}" }
    }

    companion object {
        const val MAX_ATTEMPT_LENGTH = 64
        private val REASON = Regex("[a-z0-9_]{1,32}")
    }
}

/**
 * What became of the attempt: [BOOKED] (MyITMO booked), [REJECTED] (MyITMO refused explicitly), [FULL] (no place
 * left), [FAILED] (no answer from MyITMO, see the reason), [SKIPPED] (the device decided not to book, see the reason).
 * Request-only, so strict.
 */
@Serializable(with = SportAttemptOutcomeSerializer::class)
enum class SportAttemptOutcome { BOOKED, REJECTED, FULL, FAILED, SKIPPED }

internal object SportAttemptOutcomeSerializer :
    StrictEnumSerializer<SportAttemptOutcome>("SportAttemptOutcome", SportAttemptOutcome.entries)

/** An FCM message priority as Android reports it; anything else Android reports is [UNKNOWN]. Request-only, so strict. */
@Serializable(with = PushPrioritySerializer::class)
enum class PushPriority { HIGH, NORMAL, UNKNOWN }

internal object PushPrioritySerializer : StrictEnumSerializer<PushPriority>("PushPriority", PushPriority.entries)

/**
 * The reason codes of Backend's contract (`sport-automation.md`, "Attempt reports"). Backend stores any code that
 * fits the pattern; these are the ones it documents.
 */
object SportAttemptReasons {
    /** No connection: the request failed before any answer. */
    const val NETWORK = "network"

    /** MyITMO did not answer in time. */
    const val TIMEOUT = "timeout"

    /** The MyITMO session could not be refreshed, or MyITMO refused the session. */
    const val AUTH = "auth"

    /** MyITMO answered with an unexpected error. */
    const val MYITMO_ERROR = "myitmo_error"
    const val LESSON_ENDED = "lesson_ended"
    const val SIGNED_OUT = "signed_out"
    const val OTHER_ACCOUNT = "other_account"
    const val OPT_OUT = "opt_out"
    const val MALFORMED = "malformed"
}
