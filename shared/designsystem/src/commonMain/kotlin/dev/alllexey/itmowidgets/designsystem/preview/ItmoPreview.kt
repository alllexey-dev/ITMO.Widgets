package dev.alllexey.itmowidgets.designsystem.preview

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.alllexey.itmowidgets.designsystem.host.LocalWindowLayout
import dev.alllexey.itmowidgets.designsystem.host.WindowLayout
import dev.alllexey.itmowidgets.designsystem.theme.ColorSource
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/**
 * The frame of every `@Preview`: [ItmoTheme] in the night mode and colour seed of [LocalPreviewAppearance], over the
 * scheme's background. Without a seed the scheme is the platform one, as in the app: the wallpaper's on Android 12+,
 * which under Robolectric is its fixed system palette, the one the XML references get from
 * `Theme.Material3.DynamicColors` there. Font scale and window width come from the host configuration (the screenshot
 * harness sets both), so a preview reads them as a screen does; an appearance with a window size of its own (the
 * foldable ones) also gets its size classes as [LocalWindowLayout], as the shell would provide them, the others a
 * phone. A [colorSource] replaces the appearance's own, for a preview of an accent colour preset.
 */
@Composable
fun ItmoPreview(colorSource: ColorSource? = null, content: @Composable () -> Unit) {
    val appearance = LocalPreviewAppearance.current
    val source = colorSource ?: appearance.colorSeed?.let(ColorSource::Seed) ?: ColorSource.Platform
    val dark = appearance.dark || isSystemInDarkTheme()
    val window = if (appearance.widthDp != null && appearance.heightDp != null) {
        WindowLayout.of(appearance.widthDp, appearance.heightDp)
    } else {
        WindowLayout.Phone
    }
    CompositionLocalProvider(LocalWindowLayout provides window) {
        ItmoTheme(dark = dark, colorSource = source) {
            Surface(color = MaterialTheme.colorScheme.background, content = content)
        }
    }
}
