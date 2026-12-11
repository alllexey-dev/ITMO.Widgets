package dev.alllexey.itmowidgets.core.ui.widget

import android.content.Context
import dev.alllexey.itmowidgets.core.settings.ThemeMode
import dev.alllexey.itmowidgets.core.settings.WidgetPreviewSettings
import dev.alllexey.itmowidgets.core.settings.WidgetTheme
import dev.alllexey.itmowidgets.designsystem.theme.widgetPalette

fun WidgetPreviewSettings.widgetTheme(context: Context): WidgetTheme =
    WidgetTheme(theme?.widgetPalette(context), theme?.mode ?: ThemeMode.SYSTEM)
