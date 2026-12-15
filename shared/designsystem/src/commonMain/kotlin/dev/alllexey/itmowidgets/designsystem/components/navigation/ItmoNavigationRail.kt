package dev.alllexey.itmowidgets.designsystem.components.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/**
 * The navigation rail of the root screens on a wide window (ADR 0045): Material 3 Expressive's collapsed
 * `WideNavigationRail` at the start side on `surface`, the items centred along it, [ItmoNavigationRailItem]s with
 * the same labels and icons as [ItmoNavigationBar]'s. It pads [windowInsets] inside its background; a host that
 * already padded some of them (the shell pads the status bar and the start side) leaves only the rest. Android only.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ItmoNavigationRail(
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = NavigationRailTokens.windowInsets,
    content: @Composable () -> Unit,
) {
    WideNavigationRail(
        modifier = modifier,
        colors = WideNavigationRailDefaults.colors(containerColor = ItmoTheme.colorScheme.surface),
        windowInsets = windowInsets,
        arrangement = Arrangement.Center,
        content = content,
    )
}

/**
 * One tab of [ItmoNavigationRail]: [icon], or [selectedIcon] (the FILL 1 variant) in the active indicator while
 * [selected], over its label, as on the bar; a long label ellipsizes. The whole cell is the target and TalkBack reads
 * it as a tab with its label.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ItmoNavigationRailItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    icon: Painter,
    selectedIcon: Painter,
    modifier: Modifier = Modifier,
) {
    WideNavigationRailItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(if (selected) selectedIcon else icon, contentDescription = null) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        railExpanded = false,
        modifier = modifier,
    )
}

/** The rail's values, for hosts that keep room for it. */
object NavigationRailTokens {
    /** The collapsed `WideNavigationRail`'s width. */
    val Width = 96.dp

    /** The insets the rail pads by default: the system bars and a display cutout above, below and at the start. */
    val windowInsets: WindowInsets
        @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)
}
