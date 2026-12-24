package dev.alllexey.itmowidgets.testing

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import dev.alllexey.itmowidgets.app.MainActivity
import dev.alllexey.itmowidgets.app.shell.ShellHost
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.ShellSurface
import org.junit.Assert.assertTrue

/**
 * What `MainActivity` shows, in the shell's own values: the [surface], the selected [tab] (null off the
 * tabs), the [overlays] bottom to top and the top sheet or dialog ([floating]).
 */
data class ShellView(
    val surface: ShellSurface,
    val tab: AppTab?,
    val overlays: List<AppRoute>,
    val floating: AppRoute?,
) {
    /** The key class name of [floating]. */
    val floatingName: String?
        get() = floating?.let { it::class.simpleName }
}

/** Reads [ShellView] from `MainActivity` through `ShellHost`'s read-only snapshot. */
object ShellProbe {

    /**
     * Starts `MainActivity` with [intent] in a fresh task and waits until it is resumed and the main thread is idle.
     * Not `startActivitySync`: it gives the same wait 5 s, and a slow emulator draws the first frames of Сегодня, with
     * the animations of its cards, for longer than that.
     */
    fun launch(intent: Intent) {
        val context = TestUi.instrumentation.targetContext
        val before = resumed()
        context.startActivity(
            intent.setClass(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        TestUi.eventually(attempts = 200, delayMillis = 100, message = "MainActivity did not start") {
            assertTrue("a new MainActivity is resumed", (resumed() - before.toSet()).isNotEmpty())
        }
        TestUi.idle()
    }

    private fun resumed(): List<MainActivity> {
        var activities = emptyList<MainActivity>()
        TestUi.instrumentation.runOnMainSync {
            activities = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>()
        }
        return activities
    }

    /** The view of the one resumed `MainActivity`, read on the main thread. */
    fun current(): ShellView {
        var view: ShellView? = null
        var failure: Throwable? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            try {
                val activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<MainActivity>().single()
                view = read(activity)
            } catch (error: Throwable) {
                failure = error
            }
        }
        failure?.let { throw it }
        return checkNotNull(view)
    }

    /** Call on the main thread. */
    fun read(activity: MainActivity): ShellView {
        val (surface, stack) = checkNotNull(ShellHost.of(activity)) { "MainActivity has no shell yet" }.snapshot
        val tabs = surface is ShellSurface.Tabs
        return ShellView(
            surface = surface,
            tab = stack.tab.takeIf { tabs },
            overlays = if (tabs) stack.overlays else emptyList(),
            floating = if (tabs) stack.floating.lastOrNull() else null,
        )
    }
}
