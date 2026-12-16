package dev.alllexey.itmowidgets.designsystem.components.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/**
 * The bottom navigation bar of the root screens: Material 3 Expressive's `ShortNavigationBar` with
 * [ItmoNavigationBarItem]s of equal width on `surfaceContainer`, [NavigationBarTokens.MinHeight] tall, padded by
 * [windowInsets] inside its background. A [compact] bar (a window of a compact height, ADR 0045) is
 * [NavigationBarTokens.CompactHeight] tall, for items without their labels. Android only: iOS has its own tab bar.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ItmoNavigationBar(
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets.navigationBars,
    compact: Boolean = false,
    content: @Composable () -> Unit,
) {
    val container = ItmoTheme.colorScheme.surfaceContainer
    if (compact) {
        Box(modifier.background(container).windowInsetsPadding(windowInsets)) {
            ShortNavigationBar(
                modifier = Modifier.height(NavigationBarTokens.CompactHeight),
                containerColor = container,
                windowInsets = WindowInsets(0),
                content = content,
            )
        }
    } else {
        ShortNavigationBar(
            modifier = modifier,
            containerColor = container,
            windowInsets = windowInsets,
            content = content,
        )
    }
}

/**
 * One tab of [ItmoNavigationBar]: [icon], or [selectedIcon] (the FILL 1 variant) in the active indicator while
 * [selected], over its label on every tab (M3E labels every destination); a long label ellipsizes. The whole cell is
 * the target and TalkBack reads it as a tab with its label. In a compact bar ([showLabel] false) the icon stands alone
 * and carries the label for TalkBack.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ItmoNavigationBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    icon: Painter,
    selectedIcon: Painter,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    ShortNavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(if (selected) selectedIcon else icon, contentDescription = if (showLabel) null else label) },
        label = if (showLabel) {
            { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } else {
            null
        },
        modifier = modifier,
    )
}

/** The bar's values, for hosts that keep room for it. */
object NavigationBarTokens {
    /** `ShortNavigationBar`'s container height. */
    val MinHeight = 64.dp

    /** The compact bar's height: the icons alone in a 48 dp touch target. */
    val CompactHeight = 48.dp
}
