package dev.alllexey.itmowidgets.core.ui.widget

import android.content.Context
import dev.alllexey.itmowidgets.core.settings.ThemeMode
import dev.alllexey.itmowidgets.core.settings.WidgetPalette
import dev.alllexey.itmowidgets.core.settings.WidgetPreviewSettings
import dev.alllexey.itmowidgets.designsystem.theme.widgetPalette

/** The appearance of one Android widget render. The defaults use the launcher's appearance. */
data class WidgetTheme(
    val palette: WidgetPalette? = null,
    val mode: ThemeMode = ThemeMode.SYSTEM,
)

fun interface WidgetThemeSource {
    suspend fun current(): WidgetTheme
}

fun WidgetPreviewSettings.widgetTheme(context: Context): WidgetTheme =
    WidgetTheme(theme?.widgetPalette(context), theme?.mode ?: ThemeMode.SYSTEM)
