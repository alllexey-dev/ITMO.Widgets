package dev.alllexey.itmowidgets.core.notification

import dev.alllexey.itmowidgets.client.sport.model.PushPriority
import kotlin.time.Instant

/**
 * What the platform knew about one push besides its payload, for the sport attempt report (Backend's "Attempt
 * reports"): [attempt] is the top-level `attempt` key of a sport queue push (null from an older Backend, or for another
 * type); [receivedAt] when the message was handed to the app; [startedAt] when the work handling it began;
 * [priority] and [originalPriority] the FCM priority it arrived and was sent with (null where there is none).
 */
data class PushReceipt(
    val attempt: String?,
    val receivedAt: Instant?,
    val startedAt: Instant?,
    val priority: PushPriority? = null,
    val originalPriority: PushPriority? = null,
) {
    companion object {
        /** A push without anything to report about. */
        val NONE = PushReceipt(attempt = null, receivedAt = null, startedAt = null)
    }
}
