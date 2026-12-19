package dev.alllexey.itmowidgets.ios.background

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.notification.AppNotification
import dev.alllexey.itmowidgets.core.notification.AppNotificationChannels
import dev.alllexey.itmowidgets.core.notification.IosAppNotifier
import dev.alllexey.itmowidgets.core.notification.LocalNotificationCenter
import dev.alllexey.itmowidgets.core.notification.LocalNotificationRequest
import dev.alllexey.itmowidgets.core.notification.NotificationDestination
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.UiTextResolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class RequestedNotificationTest {
    private val session = MutableStateFlow<SessionState>(signedIn(123456))
    private val delivered = mutableListOf<LocalNotificationRequest>()
    private val notification = AppNotification(
        AppNotificationChannels.MARKS, 1, UiText.Dynamic("Synthetic"), UiText.Dynamic("New mark"),
        NotificationDestination.Recordbook,
    )

    @Test
    fun queuedAndResolvingNotificationsCannotCrossAnAccountChange() = runTest {
        val notifier = notifier()
        notifier.show(notification)
        session.value = signedIn(222222)
        notifier.awaitPosts()
        assertTrue(delivered.isEmpty())

        notifier.show(notification)
        runCurrent() // First title resolution suspended.
        session.value = signedIn(333333)
        notifier.awaitPosts()
        assertTrue(delivered.isEmpty())

        notifier.show(notification)
        notifier.awaitPosts()
        assertEquals(1, delivered.size)
    }

    @Test
    fun delayedPostsCheckCancellationAndSessionAgainAfterResolvingText() = runTest {
        val notifier = notifier()
        val morning = Instant.parse("2026-10-08T03:00:00Z")
        val pending = launch { notifier.post(notification, morning) }
        runCurrent()
        session.value = SessionState.SigningOut
        pending.join()
        assertTrue(delivered.isEmpty())

        session.value = signedIn(123456)
        val cancelled = launch { notifier.post(notification, morning) }
        runCurrent()
        cancelled.cancel()
        cancelled.join()
        assertTrue(delivered.isEmpty())

        notifier.post(notification, morning)
        assertEquals(morning, delivered.single().deliverAt)
    }

    @Test
    fun sessionCleanupCancelsQueuedWorkButDoesNotDisableFutureNotifications() = runTest {
        val notifier = notifier()
        notifier.show(notification)
        notifier.clearSessionData()
        notifier.awaitPosts()
        assertTrue(delivered.isEmpty())

        session.value = signedIn(222222)
        notifier.show(notification)
        notifier.awaitPosts()
        assertEquals(1, delivered.size)
    }

    private fun signedIn(isu: Int) = SessionState.SignedIn(CurrentUser(isu, null, null))

    private fun TestScope.notifier(): IosAppNotifier {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val center = object : LocalNotificationCenter {
            override fun add(request: LocalNotificationRequest) { delivered += request }
            override fun remove(identifier: String) = Unit
            override fun removeAll() = delivered.clear()
        }
        val log = object : AppLog {
            override fun info(tag: String, message: String) = Unit
            override fun warn(tag: String, message: String, error: Throwable?) = Unit
            override fun error(tag: String, message: String, error: Throwable?) = Unit
        }
        return IosAppNotifier(
            center, AppDispatchers(dispatcher, dispatcher, dispatcher), log,
            UiTextResolver { delay(10); (it as UiText.Dynamic).value }, session,
        )
    }
}
