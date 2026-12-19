package dev.alllexey.itmowidgets.feature.sport.data.push

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.push.FcmDecoder
import dev.alllexey.itmowidgets.client.push.SportAgentRejectedPayload
import dev.alllexey.itmowidgets.core.notification.AppNotificationChannels
import dev.alllexey.itmowidgets.core.notification.AppNotifier
import dev.alllexey.itmowidgets.core.notification.FcmPayloadHandler
import dev.alllexey.itmowidgets.core.services.BackendGate
import kotlin.time.Clock
import kotlinx.serialization.json.JsonElement

/** A final result, not a free place: no booking, queue write or attempt report on this phone. */
class SportAgentRejectedPushHandler(
    private val gate: BackendGate,
    private val clock: Clock,
) : FcmPayloadHandler {
    override val type: String = SportAgentRejectedPayload.TYPE
    override val channel: String = AppNotificationChannels.SPORT

    override suspend fun handle(payload: JsonElement, notifier: AppNotifier) {
        val lesson = try {
            FcmDecoder.sportAgentRejected(payload).sportLessons.single()
        } catch (_: BackendException.Contract) {
            return
        }
        if (lesson.id <= 0 || lesson.start >= lesson.end || !gate.mayCallBackend() || clock.now() >= lesson.end) return
        notifier.show(SportSignNotice(lesson.id, lesson.sectionName.trim(), lesson.start, booked = false).toAppNotification())
    }
}
