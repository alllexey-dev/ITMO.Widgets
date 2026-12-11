package dev.alllexey.itmowidgets.app

import android.content.Context
import dev.alllexey.itmowidgets.core.settings.ThemeMode
import dev.alllexey.itmowidgets.core.storage.AppearancePreferences
import dev.alllexey.itmowidgets.core.ui.widget.WidgetTheme
import dev.alllexey.itmowidgets.core.ui.widget.WidgetThemeSource
import dev.alllexey.itmowidgets.designsystem.theme.widgetPalette
import kotlinx.coroutines.flow.first

/** Reads the saved light/dark mode and palette preference together at each render. */
class AndroidWidgetThemeSource(
    private val context: Context,
    private val appearance: AppearancePreferences
) : WidgetThemeSource {

    override suspend fun current(): WidgetTheme {
        val theme = appearance.observeWidgetAppearance().first()
        return WidgetTheme(theme?.widgetPalette(context), theme?.mode ?: ThemeMode.SYSTEM)
    }
}
