package dev.alllexey.itmowidgets.feature.qr.ui.rendering

import android.graphics.Color
import android.content.Context
import dev.alllexey.itmowidgets.core.ui.color
import dev.alllexey.itmowidgets.core.ui.widget.WidgetTheme
import dev.alllexey.itmowidgets.core.ui.widget.WidgetThemeSource
import dev.alllexey.itmowidgets.core.ui.widget.inSystemNightMode
import dev.alllexey.itmowidgets.core.ui.widget.inWidgetNightMode
import dev.alllexey.itmowidgets.core.ui.widget.rolesFor
import dev.alllexey.itmowidgets.feature.qr.domain.QrAppearancePreferences

/**
 * The QR widget's colours. Precedence: without the QR widget's dynamic colours the code is black on white whatever
 * the theme option says, since that always scans; with them, the app's palette while the widgets follow the theme
 * (`widgets_follow_app_theme`), the widget's default colours otherwise. Both use the selected light/dark mode.
 */
class QrColorResolver(
    private val context: Context,
    private val preferences: QrAppearancePreferences,
    private val themes: WidgetThemeSource
) {

    suspend fun getQrColors(): Pair<Int, Int> {
        if (!preferences.useDynamicColors()) return Color.WHITE to Color.BLACK
        return getQrColors(context.inSystemNightMode(), dynamic = true, theme = themes.current())
    }

    // [background, foreground]
    fun getQrColors(dynamic: Boolean): Pair<Int, Int> = getQrColors(context, dynamic)

    fun getQrColors(context: Context, dynamic: Boolean, theme: WidgetTheme = WidgetTheme()): Pair<Int, Int> {
        if (!dynamic) return Color.WHITE to Color.BLACK

        val themeContext = context.inWidgetNightMode(theme.mode)
        val roles = theme.palette?.rolesFor(themeContext)
        if (roles != null) {
            return resolve(opaque(roles.surface), opaque(roles.onSurfaceVariant), opaque(roles.onSurface))
        }
        val color = themeContext.color
        return resolve(color.surface, color.onSurfaceVariant, color.onSurface)
    }

    private fun resolve(surface: Int, onSurfaceVariant: Int, onSurface: Int): Pair<Int, Int> {
        var lightBg = surface
        var darkModule = onSurfaceVariant

        // swap
        if (lightBg.isDark()) {
            lightBg = darkModule.also { darkModule = lightBg }
        }

        darkModule = maxOf(
            darkModule,
            onSurface,
            Comparator.comparingDouble { value -> value.darkness() }
        )

        // Theme attributes do not resolve outside an activity, and a translucent code
        // is unreadable for a scanner. Plain black on white always works.
        if (!lightBg.isOpaque() || !darkModule.isOpaque()) {
            return Color.WHITE to Color.BLACK
        }

        return lightBg to darkModule
    }

    private fun opaque(rgb: Int): Int = Color.BLACK or rgb

    private fun Int.isOpaque(): Boolean = Color.alpha(this) == OPAQUE_ALPHA

    fun Int.isDark(): Boolean {
        return darkness() >= 0.5
    }

    fun Int.darkness(): Double {
        return 1 - (0.299 * Color.red(this) + 0.587 * Color.green(this) + 0.114 * Color.blue(this)) / 255
    }

    private companion object {
        const val OPAQUE_ALPHA = 255
    }
}
