package dev.alllexey.itmowidgets.core.storage

import kotlinx.atomicfu.atomic
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskIdentifier
import platform.UIKit.UIBackgroundTaskInvalid

/**
 * [BackgroundTime] of the iOS app: a UIKit background task, which keeps the app running for a short while (about
 * half a minute) after it left the screen or was launched in the background. UIKit calls the expiration handler on
 * the main thread shortly before that time is over; the app is killed if the task is not ended soon after.
 *
 * Only for the app's process: an extension has no `UIApplication`.
 */
class UiBackgroundTime : BackgroundTime {

    override fun begin(reason: String, onExpire: () -> Unit): () -> Unit {
        val application = UIApplication.sharedApplication
        val expired = atomic(false)
        val task: UIBackgroundTaskIdentifier = application.beginBackgroundTaskWithName(reason) {
            if (expired.compareAndSet(expect = false, update = true)) onExpire()
        }
        val ended = atomic(false)
        return {
            // UIBackgroundTaskInvalid: the system refused the task, there is nothing to give back.
            if (task != UIBackgroundTaskInvalid && ended.compareAndSet(expect = false, update = true)) {
                application.endBackgroundTask(task)
            }
        }
    }
}
