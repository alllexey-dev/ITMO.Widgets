package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.components.buttons.tonalButtonColors
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/**
 * A button that is 36 dp to the eye inside a 48 dp target, for the dense row of a contact card: [filled] for the one
 * strong action, else tonal ([tonalButtonColors]). The label is `labelLarge`, one line wherever it fits (the button
 * grows if even the full width is too narrow for it); [content] may put a small icon before it
 * ([CompactButtonIconSize]). [onClickLabel] names what a tap does when the label says a state (`В друзьях` removes
 * the friend). Denser than Material's 40 dp button on purpose (docs/design.md, the person card).
 */
@Composable
fun CompactButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = if (filled) ButtonDefaults.buttonColors() else tonalButtonColors()
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier
            .heightIn(min = ItmoTheme.spacing.touchTarget)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = CompactButtonHeight)
                .clip(ItmoTheme.shapes.full)
                .background(if (enabled) colors.containerColor else colors.disabledContainerColor)
                .indication(interactions, ripple())
                .padding(horizontal = ItmoTheme.spacing.content, vertical = ItmoTheme.spacing.related),
            horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides if (enabled) colors.contentColor else colors.disabledContentColor,
            ) {
                ProvideTextStyle(ItmoTheme.typography.labelLarge) { content() }
            }
        }
    }
}

/**
 * One or two [CompactButton]s across the full width: two share it in equal halves, and stack at full width when a
 * label does not fit its half (a narrow screen, a large font), so no label is cut. The choice depends on the width
 * and the labels alone.
 */
@Composable
fun CompactButtonRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val spacing = ItmoTheme.spacing.compact
    Layout(content, modifier) { measurables, constraints ->
        val gap = spacing.roundToPx()
        val width = constraints.maxWidth
        val count = measurables.size
        val share = if (count == 0) width else (width - gap * (count - 1)) / count
        val stacked = !constraints.hasBoundedWidth ||
            count > 1 && measurables.any { it.maxIntrinsicWidth(Constraints.Infinity) > share }
        val placeables: List<Placeable> = when {
            !constraints.hasBoundedWidth -> measurables.map { it.measure(Constraints()) }
            stacked -> measurables.map { it.measure(Constraints.fixedWidth(width)) }
            else -> measurables.map { it.measure(Constraints.fixedWidth(share)) }
        }
        if (stacked) {
            val boxWidth = if (constraints.hasBoundedWidth) width else placeables.maxOfOrNull(Placeable::width) ?: 0
            layout(boxWidth, placeables.sumOf(Placeable::height)) {
                var y = 0
                placeables.forEach { placeable ->
                    placeable.placeRelative(0, y)
                    y += placeable.height
                }
            }
        } else {
            val height = placeables.maxOfOrNull(Placeable::height) ?: 0
            layout(width, height) {
                var x = 0
                placeables.forEach { placeable ->
                    placeable.placeRelative(x, (height - placeable.height) / 2)
                    x += placeable.width + gap
                }
            }
        }
    }
}

/**
 * An icon in a tone's tile as a button, for a row of links that need no caption: a 40 dp [IconTile] inside a 48 dp
 * target. [label] names it for a screen reader. [onLongClick] is a second action (copying what the link shows),
 * named by [onLongClickLabel].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IconTileButton(
    icon: Painter,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Neutral,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(ItmoTheme.spacing.touchTarget)
            .combinedClickable(
                interactionSource = interactions,
                indication = null,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        IconTile(icon, tone, Modifier.clip(ItmoTheme.shapes.medium).indication(interactions, ripple()))
    }
}

/** The container of a [CompactButton]; its target is `ItmoTheme.spacing.touchTarget`. */
private val CompactButtonHeight = 36.dp

/** An icon before a [CompactButton]'s label. */
val CompactButtonIconSize = 18.dp
