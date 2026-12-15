package dev.alllexey.itmowidgets.app.shell

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import dev.alllexey.itmowidgets.designsystem.host.WindowLayout

/**
 * The window's size classes from `currentWindowAdaptiveInfo`, as the plain [WindowLayout] shared code reads
 * (`LocalWindowLayout`, ADR 0045). A fold or an unfold recreates the activity, so this changes with a new composition;
 * a resize in multi-window without a recreation recomposes with the new classes.
 */
@Composable
internal fun currentWindowLayout(): WindowLayout {
    val size = currentWindowAdaptiveInfo().windowSizeClass
    return WindowLayout.of(size.minWidthDp, size.minHeightDp)
}
