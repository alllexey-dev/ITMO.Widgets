package dev.alllexey.itmowidgets.core.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationState

/** [AppForeground] from UIKit: a return is the app becoming active, as SwiftUI's `scenePhase` turning `.active`. */
object IosAppForeground : AppForeground {
    override suspend fun awaitActive() = withContext(Dispatchers.Main.immediate) {
        activations(includeCurrent = true).first()
    }

    override fun returns(): Flow<Unit> = activations(includeCurrent = false)

    private fun activations(includeCurrent: Boolean): Flow<Unit> = callbackFlow {
        val center = NSNotificationCenter.defaultCenter
        // No queue: delivered on the posting thread, UIKit's main one.
        val observer = center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, null) {
            trySend(Unit)
        }
        // Register first, then sample UIKit on main. A launch that became active before collection is not missed.
        if (includeCurrent && UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive) {
            trySend(Unit)
        }
        awaitClose { center.removeObserver(observer) }
    }
}
