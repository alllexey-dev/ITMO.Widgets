package dev.alllexey.itmowidgets.core.settings

/** The appearance of one Android widget render. The defaults use the launcher's appearance. */
data class WidgetTheme(
    val palette: WidgetPalette? = null,
    val mode: ThemeMode = ThemeMode.SYSTEM,
)

fun interface WidgetThemeSource {
    suspend fun current(): WidgetTheme
}
