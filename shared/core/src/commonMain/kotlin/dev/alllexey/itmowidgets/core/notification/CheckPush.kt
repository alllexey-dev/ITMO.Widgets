package dev.alllexey.itmowidgets.core.notification

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.push.CheckKind
import dev.alllexey.itmowidgets.client.push.CheckRequestPayload
import dev.alllexey.itmowidgets.client.push.FcmDecoder
import dev.alllexey.itmowidgets.client.push.FcmEnvelope
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Transport metadata and a set of local checks, never the message or an agent's result. */
class CheckPush private constructor(
    val recipientIsu: Int,
    val receivedAt: Instant,
    val expiresAt: Instant,
    private val kinds: Set<CheckKind>,
) {
    val schedule: Boolean get() = CheckKind.SCHEDULE in kinds
    val qr: Boolean get() = CheckKind.QR in kinds

    /** The feature owns its source type. In particular "marks" is not a wildcard for all sources. */
    fun <T> markSources(myItmo: T, bars: T, sheets: T): Set<T> = buildSet {
        if (CheckKind.MARKS in kinds) add(myItmo)
        if (CheckKind.BARS in kinds) add(bars)
        if (CheckKind.SHEETS in kinds) add(sheets)
    }

    companion object {
        const val MAX_TTL_SECONDS = 300

        /** The queue gets only what is left of the original TTL, not another five minutes. */
        fun decode(
            envelope: FcmEnvelope,
            recipientIsu: Int,
            receivedAt: Instant,
            sentAtMillis: Long,
            ttlSeconds: Int,
        ): CheckPush? {
            if (envelope.type != CheckRequestPayload.TYPE || recipientIsu <= 0 ||
                sentAtMillis <= 0 || ttlSeconds <= 0
            ) return null
            val sent = Instant.fromEpochMilliseconds(sentAtMillis)
            val expires = sent + ttlSeconds.coerceAtMost(MAX_TTL_SECONDS).seconds
            if (receivedAt < sent || receivedAt >= expires) return null
            val kinds = try {
                FcmDecoder.checkRequest(envelope.payload).kinds.toSet()
            } catch (_: BackendException.Contract) {
                return null
            }
            return CheckPush(recipientIsu, receivedAt, expires, kinds)
        }
    }
}
