package dev.alllexey.itmowidgets.feature.social.data.push

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.push.FcmDecoder
import dev.alllexey.itmowidgets.client.push.FriendshipEvent
import dev.alllexey.itmowidgets.client.push.FriendshipEventPayload
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.core.model.Gender
import dev.alllexey.itmowidgets.core.model.form
import dev.alllexey.itmowidgets.core.notification.AppNotification
import dev.alllexey.itmowidgets.core.notification.AppNotificationChannels
import dev.alllexey.itmowidgets.core.notification.AppNotifier
import dev.alllexey.itmowidgets.core.notification.FcmPayloadHandler
import dev.alllexey.itmowidgets.core.notification.NotificationDestination
import dev.alllexey.itmowidgets.core.services.CustomServicesRepository
import dev.alllexey.itmowidgets.core.social.SocialRepository
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement

class FriendshipPushHandler(
    private val social: SocialRepository,
    private val services: CustomServicesRepository,
    private val diagnostics: AppDiagnostics
) : FcmPayloadHandler {
    override val type: String = FriendshipEventPayload.TYPE

    override val channel: String = AppNotificationChannels.FRIENDS

    override suspend fun handle(payload: JsonElement, notifier: AppNotifier) {
        if (!services.isEnabled()) return
        val event = try {
            FcmDecoder.friendshipEvent(payload)
        } catch (_: BackendException) {
            // An unknown event fails strictly; the decoder's cause may quote the payload, which names people.
            diagnostics.warn(TAG, "Invalid friendship push")
            return
        }
        val actor = event.user
        if (actor.isu <= 0) return
        val name = actor.name.trim().takeIf(String::isNotEmpty) ?: actor.isu.toString()
        safely {
            notifier.show(AppNotification(
                channel = AppNotificationChannels.FRIENDS,
                id = actor.isu,
                title = UiText.Res(CoreStrings.notification_channel_friends),
                text = UiText.Res(when (event.event) {
                    FriendshipEvent.REQUEST_RECEIVED -> CoreStrings.notification_friend_request
                    FriendshipEvent.REQUEST_ACCEPTED -> Gender.fromWire(actor.gender).form(
                        masculine = CoreStrings.notification_friend_accepted,
                        feminine = CoreStrings.notification_friend_accepted_female,
                    )
                }, listOf(name)),
                destination = NotificationDestination.UserProfile(actor.isu)
            ))
        }
        if (social.currentFriends != null) safely { social.refresh() }
    }

    private suspend fun safely(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            diagnostics.warn(TAG, "Friendship push operation failed", error)
        }
    }

    companion object { private const val TAG = "FriendshipPush" }
}
