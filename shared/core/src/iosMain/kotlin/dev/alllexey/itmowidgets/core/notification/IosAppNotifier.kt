package dev.alllexey.itmowidgets.core.notification

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.text.UiTextResolver
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * The iOS [AppNotifier]: local notifications through [center]. The channel becomes the thread identifier
 * (the system groups a channel's notifications), `<channel>-<id>` the request identifier, so a newer notification
 * replaces the shown one as Android's tag and id do. [texts] resolves the texts from the catalog by key (Russian
 * through the app locale). A silent notification has no sound. iOS has no lock screen variant to set:
 * whether the lock screen shows the text is the user's "Show Previews" setting, so `publicTitle` is not used.
 *
 * [show] does not wait for the post; [awaitPosts] does, so the background runner finishes only after its
 * notifications reached the system.
 */
class IosAppNotifier(
    private val center: LocalNotificationCenter,
    dispatchers: AppDispatchers,
    private val log: AppLog,
    private val texts: UiTextResolver,
    private val sessions: StateFlow<SessionState>? = null,
) : AppNotifier, SessionDataCleaner {

    private val posts = SupervisorJob()
    private val scope = CoroutineScope(posts + dispatchers.default)

    override fun show(notification: AppNotification) {
        // Capture at enqueue time: this coroutine can start under a different account.
        val owner = sessions?.value
        scope.launch { postIfCurrent(notification, null, owner) }
    }

    /** Posts [notification] now, or at [deliverAt] (a calendar trigger) when given; failures are logged. */
    suspend fun post(notification: AppNotification, deliverAt: Instant? = null) =
        postIfCurrent(notification, deliverAt, sessions?.value)

    private suspend fun postIfCurrent(notification: AppNotification, deliverAt: Instant?, owner: SessionState?) {
        if (owner != null && (owner !is SessionState.SignedIn || owner.demo || sessions?.value !== owner)) return
        val request = try {
            requestOf(notification, deliverAt)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            log.warn(TAG, "Could not resolve the ${notification.channel} notification", error)
            return
        }
        currentCoroutineContext().ensureActive()
        if (sessions?.value === owner) center.add(request)
    }

    /** Waits for every post [show] started so far. */
    suspend fun awaitPosts() {
        posts.children.toList().joinAll()
    }

    override fun cancel(channel: String, id: Int) = center.remove(identifierOf(channel, id))

    override fun clear() = center.removeAll()

    /** Sign-out and every new sign-in drop what the previous session showed or scheduled. */
    override suspend fun clearSessionData() {
        posts.cancelChildren()
        clear()
    }

    private suspend fun requestOf(notification: AppNotification, deliverAt: Instant?) = LocalNotificationRequest(
        identifier = identifierOf(notification.channel, notification.id),
        threadIdentifier = notification.channel,
        title = texts.resolve(notification.title),
        body = texts.resolve(notification.text),
        silent = notification.silent,
        deliverAt = deliverAt,
        userInfo = NotificationTapRoutes.userInfoOf(notification.destination),
    )

    companion object {
        /** The request identifier of a channel's notification, as Android's tag and id. */
        fun identifierOf(channel: String, id: Int): String = "$channel-$id"

        private const val TAG = "AppNotifier"
    }
}
