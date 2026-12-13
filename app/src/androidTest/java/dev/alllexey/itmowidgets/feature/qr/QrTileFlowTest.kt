package dev.alllexey.itmowidgets.feature.qr

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.app.MainActivity
import dev.alllexey.itmowidgets.app.shell.ShellModeRule
import dev.alllexey.itmowidgets.core.navigation.AppEntryIntents
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.storage.DeviceHintPreferences
import dev.alllexey.itmowidgets.core.text.AppLanguage
import dev.alllexey.itmowidgets.feature.qr.ui.QrTileService
import dev.alllexey.itmowidgets.testing.ShellProbe
import dev.alllexey.itmowidgets.testing.TestGraph
import dev.alllexey.itmowidgets.testing.TestSession
import dev.alllexey.itmowidgets.testing.TestUi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/** The QR pass tile in the emulator's real SystemUI, driven by `cmd statusbar`. */
@RunWith(AndroidJUnit4::class)
class QrTileFlowTest {
    @get:Rule
    val shells = ShellModeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val deviceHints = TestGraph.get<DeviceHintPreferences>()

    @After
    fun removeTheTileAndSignOut() {
        shell("cmd statusbar remove-tile $TILE")
        eventually { assertEquals(false, runBlocking { deviceHints.observeQrTileAdded().first() }) }
        shell("cmd statusbar collapse")
        runCatching { onActivity { it.finish() } }
        TestSession.signOut()
        TestSession.resetOnboarding()
    }

    @Test
    fun tileClickOpensThePassThroughTheSharedRoute() {
        TestSession.seedActiveSession()
        TestSession.completeOnboarding()

        shell("cmd statusbar add-tile $TILE")
        eventually { assertEquals(true, runBlocking { deviceHints.observeQrTileAdded().first() }) }

        // A click reaches the service only while SystemUI listens to the tile, as in the open shade. With the shade
        // closed, a click that finds the service unbound (onTileAdded unbinds it) is queued and dropped on the rebind
        // ("Managed to get click on non-listening state" in TileLifecycleManager).
        shell("cmd statusbar expand-settings")
        eventually { assertTrue("The shade does not show the tile", tileShown()) }
        shell("cmd statusbar click-tile $TILE")
        eventually {
            val shown = ShellProbe.current()
            assertEquals(AppTab.HOME, shown.tab)
            assertEquals(AppRoutes.QrPass, shown.floating)
        }
    }

    @Test
    fun passIntentMatchesTheWidgetFlags() {
        val intent = QrTileService.passIntent(context)

        assertEquals(ComponentName(context, MainActivity::class.java), intent.component)
        assertEquals(AppEntryIntents.ACTION_OPEN_QR_PASS, intent.action)
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        assertEquals(flags, intent.flags)
    }

    /**
     * The open shade shows the tile, so SystemUI listens to it. Its label is the manifest's, resolved in the system's
     * language, until the service sets its own in the app's language.
     */
    private fun tileShown(): Boolean {
        val shade = instrumentation.uiAutomation.rootInActiveWindow ?: return false
        return AppLanguage.entries.any { language ->
            val configuration = Configuration().apply { setLocale(Locale.forLanguageTag(language.tag)) }
            val label = context.createConfigurationContext(configuration).getString(R.string.qr_tile_label)
            shade.findAccessibilityNodeInfosByText(label).any { it.isClickable && it.isVisibleToUser }
        }
    }

    private fun onActivity(block: (MainActivity) -> Unit) {
        var failure: Throwable? = null
        instrumentation.runOnMainSync {
            try {
                val activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<MainActivity>().single()
                block(activity)
            } catch (error: Throwable) {
                failure = error
            }
        }
        failure?.let { throw it }
    }

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        }
    }

    private fun eventually(assertion: () -> Unit) =
        TestUi.eventually(attempts = 100, delayMillis = 100, message = "The tile did not settle", assertion = assertion)

    private companion object {
        const val TILE = "dev.alllexey.itmowidgets/.feature.qr.ui.QrTileService"
    }
}
