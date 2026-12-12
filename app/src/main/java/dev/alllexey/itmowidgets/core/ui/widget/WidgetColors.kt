package dev.alllexey.itmowidgets.core.ui.widget

import android.content.Context
import android.content.res.Configuration
import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Color
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.settings.ThemeMode
import dev.alllexey.itmowidgets.core.settings.WidgetColorRoles
import dev.alllexey.itmowidgets.core.settings.WidgetPalette
import dev.alllexey.itmowidgets.core.settings.WidgetTheme

/**
 * The base context for a widget preview, before applying its mode. AppCompat activities can have an overridden
 * night mode. Locale, font scale and density stay [this]'s.
 */
fun Context.inSystemNightMode(): Context = inNightMode(Resources.getSystem().configuration.nightMode)

fun Context.inWidgetNightMode(mode: ThemeMode): Context = when (mode) {
    ThemeMode.SYSTEM -> this
    ThemeMode.LIGHT -> inNightMode(Configuration.UI_MODE_NIGHT_NO)
    ThemeMode.DARK -> inNightMode(Configuration.UI_MODE_NIGHT_YES)
}

private val Configuration.nightMode: Int get() = uiMode and Configuration.UI_MODE_NIGHT_MASK

private fun Context.inNightMode(night: Int): Context {
    if (resources.configuration.nightMode == night) return this
    return ContextThemeWrapper(this, R.style.AppTheme).apply {
        // A delta: only the night bits are set, every other field stays undefined and keeps this context's value.
        applyOverrideConfiguration(Configuration().apply { uiMode = night })
    }
}

/** The roles of the mode [context] renders in. */
fun WidgetPalette.rolesFor(context: Context): WidgetColorRoles = roles(
    dark = context.resources.configuration.nightMode == Configuration.UI_MODE_NIGHT_YES
)

/**
 * The colours of one widget render, using the optional app palette over the layout's own colours. In System mode
 * the launcher resolves resources and day/night pairs from API 31. Forced Light or Dark is resolved before sending
 * the views, so the launcher's mode cannot override it.
 */
class WidgetColors(base: Context, theme: WidgetTheme) {
    private val context = base.inWidgetNightMode(theme.mode)
    private val palette = theme.palette
    private val mode = theme.mode
    private val fixedMode = mode != ThemeMode.SYSTEM

    /** [res] in the render's mode: the palette's role, or the resource. */
    @ColorInt
    fun resolve(@ColorRes res: Int): Int =
        palette?.rolesFor(context)?.role(res)?.let(::opaque) ?: ContextCompat.getColor(context, res)

    /** Calls [method] of [viewId] (an `int` colour setter such as `setTextColor`) with [res]. */
    fun apply(views: RemoteViews, viewId: Int, method: String, @ColorRes res: Int) {
        val light = palette?.light?.role(res)
        val dark = palette?.dark?.role(res)
        when {
            light == null || dark == null -> applyResource(views, viewId, method, res)
            !fixedMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                views.setColorInt(viewId, method, opaque(light), opaque(dark))
            else -> views.setInt(viewId, method, resolve(res))
        }
    }

    private fun applyResource(views: RemoteViews, viewId: Int, method: String, @ColorRes res: Int) {
        if (!fixedMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) views.setColor(viewId, method, res)
        else views.setInt(viewId, method, ContextCompat.getColor(context, res))
    }

    /** The layout's own background in the selected mode. A null tint restores it in System mode. */
    @RequiresApi(Build.VERSION_CODES.S)
    fun tintBackground(views: RemoteViews, viewId: Int, @ColorRes res: Int) {
        val tint = if (fixedMode) ColorStateList.valueOf(ContextCompat.getColor(context, res)) else null
        views.setColorStateList(viewId, "setBackgroundTintList", tint)
    }

    /**
     * The status pill's colour. From Android 12 the layout's rounded pill is tinted: Android 17 no longer lets
     * RemoteViews call `setBackgroundResource`. Earlier versions, without RemoteViews tinting, swap the drawable.
     */
    fun applyStatusPill(views: RemoteViews, viewId: Int, positive: Boolean = false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val light = ColorStateList.valueOf(
                context.getColor(if (positive) R.color.widget_ok_container_light else R.color.widget_warn_container_light),
            )
            val dark = ColorStateList.valueOf(
                context.getColor(if (positive) R.color.widget_ok_container_dark else R.color.widget_warn_container_dark),
            )
            when (mode) {
                ThemeMode.SYSTEM -> views.setColorStateList(viewId, "setBackgroundTintList", light, dark)
                ThemeMode.LIGHT -> views.setColorStateList(viewId, "setBackgroundTintList", light)
                ThemeMode.DARK -> views.setColorStateList(viewId, "setBackgroundTintList", dark)
            }
        } else {
            val background = when (mode) {
                ThemeMode.SYSTEM -> if (positive) R.drawable.widget_pill_ok else R.drawable.widget_pill_warn
                ThemeMode.LIGHT -> if (positive) R.drawable.widget_pill_ok_light else R.drawable.widget_pill_warn_light
                ThemeMode.DARK -> if (positive) R.drawable.widget_pill_ok_dark else R.drawable.widget_pill_warn_dark
            }
            views.setInt(viewId, "setBackgroundResource", background)
        }
        apply(views, viewId, "setTextColor", if (positive) R.color.widget_on_ok_container else R.color.widget_on_warn_container)
    }

    /** Calls [method] of [viewId] with [light] or [dark] using the same mode as the other colours. */
    fun applyPair(views: RemoteViews, viewId: Int, method: String, @ColorInt light: Int, @ColorInt dark: Int) {
        if (!fixedMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorInt(viewId, method, light, dark)
        } else {
            views.setInt(viewId, method, if (context.resources.configuration.nightMode == Configuration.UI_MODE_NIGHT_YES) dark else light)
        }
    }

    /** [apply] `setColorFilter` of an image, the tint of a shape drawn as a view's image. */
    fun tint(views: RemoteViews, viewId: Int, @ColorRes res: Int) = apply(views, viewId, "setColorFilter", res)

    /** [apply] `setTextColor` with each label's layout colour of [textColors] (view id to colour resource). */
    fun applyText(views: RemoteViews, textColors: Map<Int, Int>) {
        textColors.forEach { (id, res) -> apply(views, id, "setTextColor", res) }
    }

    /**
     * The overlay keeps the surface and outline independent of the launcher's mode when a mode is forced.
     */
    fun applyBackground(views: RemoteViews) {
        val visibility = if (palette != null || fixedMode) View.VISIBLE else View.GONE
        views.setViewVisibility(R.id.widget_theme_outline, visibility)
        views.setViewVisibility(R.id.widget_theme_surface, visibility)
        if (visibility == View.GONE) return
        apply(views, R.id.widget_theme_outline, "setColorFilter", R.color.widget_outline_variant)
        apply(views, R.id.widget_theme_surface, "setColorFilter", R.color.widget_surface)
    }

    /** The palette's role of a layout colour; null for the colours that stay the same in every theme (status tones). */
    private fun WidgetColorRoles.role(@ColorRes res: Int): Int? = when (res) {
        R.color.widget_surface -> surface
        R.color.widget_on_surface -> onSurface
        R.color.widget_on_surface_variant -> onSurfaceVariant
        R.color.widget_outline_variant -> outlineVariant
        R.color.widget_primary -> primary
        R.color.widget_primary_container -> primaryContainer
        R.color.widget_on_primary_container -> onPrimaryContainer
        R.color.widget_surface_container_high -> surfaceContainerHigh
        R.color.widget_tertiary -> tertiary
        else -> null
    }

    private fun opaque(rgb: Int): Int = Color.BLACK or rgb
}
