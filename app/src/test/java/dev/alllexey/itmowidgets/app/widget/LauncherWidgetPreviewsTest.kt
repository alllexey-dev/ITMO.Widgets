package dev.alllexey.itmowidgets.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Process
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import dev.alllexey.itmowidgets.core.ui.widget.WidgetTheme
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.app.AndroidWidgetThemeSource
import dev.alllexey.itmowidgets.app.WidgetPickerPreviews
import dev.alllexey.itmowidgets.core.navigation.WidgetProviders
import dev.alllexey.itmowidgets.core.settings.ThemeMode
import dev.alllexey.itmowidgets.core.storage.AppearancePreferences
import dev.alllexey.itmowidgets.core.storage.DeviceHintPreferences
import dev.alllexey.itmowidgets.core.storage.WidgetSettingsPreferences
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.ui.widget.WidgetColors
import dev.alllexey.itmowidgets.core.ui.widget.inSystemNightMode
import dev.alllexey.itmowidgets.core.ui.widget.inWidgetNightMode
import dev.alllexey.itmowidgets.feature.debug.ui.PreviewHostApplication
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.SchedulePreviewMoment
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.SchedulePreviewScenario
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSelector
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSnapshot
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.NextLessonWidgetRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The launcher uses the selected mode and receives new previews only when their inputs change. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = PreviewHostApplication::class)
class LauncherWidgetPreviewsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun aPreviewInsideADarkAppOnALightSystemDrawsLight() {
        val darkApp = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        })

        val preview = darkApp.inSystemNightMode()

        assertEquals(Configuration.UI_MODE_NIGHT_NO, preview.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
        assertEquals(ContextCompat.getColor(context, R.color.widget_surface), WidgetColors(preview, WidgetTheme()).resolve(R.color.widget_surface))
        assertSame(context, context.inSystemNightMode())
    }

    @Test
    @Config(sdk = [29, 35])
    fun appThemeOverridesHostOnlyWhileWidgetsFollowIt() = runTest {
        val appearance = AppearancePreferences(InMemoryPreferencesDataStore())
        val themes = AndroidWidgetThemeSource(context, appearance)
        val scenario = SchedulePreviewScenario(ScheduleWidgetSelector())

        for ((selected, hostMode) in listOf(ThemeMode.DARK to ThemeMode.LIGHT, ThemeMode.LIGHT to ThemeMode.DARK)) {
            appearance.updateTheme { it.copy(mode = selected) }
            val host = context.inWidgetNightMode(hostMode)
            fun render(theme: WidgetTheme) = NextLessonWidgetRenderer.layout(
                host, ScheduleWidgetSnapshot.signedOut(), theme, scenario.instant(SchedulePreviewMoment.LESSON),
                widgetId = null, medium = false,
            ).apply(host, FrameLayout(host))

            appearance.setWidgetsFollowTheme(true)
            val theme = themes.current()
            val palette = requireNotNull(theme.palette)
            assertEquals(selected, theme.mode)
            val themed = render(theme)
            assertEquals(View.VISIBLE, themed.findViewById<ImageView>(R.id.widget_theme_surface).visibility)
            assertEquals(
                Color.BLACK or palette.roles(dark = selected == ThemeMode.DARK).onSurfaceVariant,
                themed.findViewById<TextView>(R.id.widget_message).currentTextColor,
            )

            appearance.setWidgetsFollowTheme(false)
            val systemTheme = themes.current()
            assertEquals(WidgetTheme(), systemTheme)
            val system = render(systemTheme)
            assertEquals(View.GONE, system.findViewById<ImageView>(R.id.widget_theme_surface).visibility)
            assertEquals(
                ContextCompat.getColor(host, R.color.widget_on_surface_variant),
                system.findViewById<TextView>(R.id.widget_message).currentTextColor,
            )
        }
    }

    @Test
    fun thePickerGetsItsPreviewsOnceUntilAnInputChanges() = runTest {
        val settings = WidgetSettingsPreferences(InMemoryPreferencesDataStore())
        var theme = WidgetTheme()
        val previews = WidgetPickerPreviews(
            context, SchedulePreviewScenario(ScheduleWidgetSelector()), { theme }, settings,
            DeviceHintPreferences(InMemoryPreferencesDataStore()), CoroutineScope(coroutineContext),
        )
        val manager = AppWidgetManager.getInstance(context)
        val next = ComponentName(context, WidgetProviders.SINGLE_LESSON)
        fun shown() = manager.getWidgetPreview(next, Process.myUserHandle(), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)

        previews.publishNow()
        assertNotNull(shown())
        assertNotNull(
            manager.getWidgetPreview(
                ComponentName(context, WidgetProviders.CARDS), Process.myUserHandle(), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
            )
        )

        manager.removeWidgetPreview(next, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
        previews.publishNow()
        assertNull(shown())

        settings.setCompactWidgetTeacherHidden(true)
        previews.publishNow()
        assertNotNull(shown())

        manager.removeWidgetPreview(next, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
        theme = WidgetTheme(mode = ThemeMode.DARK)
        previews.publishNow()
        assertNotNull(shown())
    }
}
