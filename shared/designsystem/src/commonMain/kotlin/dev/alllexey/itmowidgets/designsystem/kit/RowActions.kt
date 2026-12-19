package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_chevron_right
import org.jetbrains.compose.resources.painterResource

/**
 * A round icon button for the end of a list row ([AdaptiveListRow]): a 36 dp circle to the eye inside a 48 dp
 * target, so three of them stand 12 dp apart and never share a target. [label] names it for a screen reader; it is
 * an element of its own inside the row. [accent] tints the icon with the primary colour (a service's mark), else it
 * is as quiet as the row's other glyphs.
 */
@Composable
fun RowIconButton(
    icon: Painter,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(ItmoTheme.spacing.touchTarget)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(RowIconButtonSize)
                .clip(ItmoTheme.shapes.full)
                .background(ItmoTheme.colorScheme.surfaceContainerHighest)
                .indication(interactions, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                Modifier.size(RowIconButtonIconSize),
                tint = if (accent) ItmoTheme.colorScheme.primary else ItmoTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * A list row whose end adapts to the width: an icon (tiled unless [iconTone] is null), the [title] over an optional [subtitle], then a [badge]
 * count, a short [status] (`Заселён`, a count), the row's own [actions] ([RowIconButton]s or one [SmallButton]) and
 * a chevron when [chevron]. With [onClick] the row is a target and the actions stay targets of their own inside it.
 * Where the end is short it looks as a [ListRow] does.
 *
 * The status and the actions stand beside the title while its longest word fits there. Otherwise (a narrow screen,
 * a large font) the status becomes a line under the title and the actions a line under that, so neither the title
 * breaks inside a word nor an action is cut. [actionsInset] is how far the actions' targets reach beyond what they
 * draw ([RowIconButtonInset] for icon buttons): the drawn edge, not the target's, lines up with the row's text and
 * its end.
 */
@Composable
fun AdaptiveListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: Painter? = null,
    iconTone: Tone? = Tone.Neutral,
    badge: Int? = null,
    status: String? = null,
    chevron: Boolean = false,
    actionsInset: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val spacing = ItmoTheme.spacing
    Layout(
        content = {
            if (icon != null) {
                val slot = Modifier.layoutId(Slot.Icon)
                if (iconTone != null) IconTile(icon, iconTone, slot)
                else Icon(icon, contentDescription = null, modifier = slot, tint = ItmoTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.layoutId(Slot.Text)) {
                Text(title, color = ItmoTheme.colorScheme.onSurface, style = ItmoTheme.typography.bodyLarge)
                if (subtitle != null) {
                    Text(subtitle, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
                }
            }
            if (badge != null && badge > 0) Badge(Modifier.layoutId(Slot.Badge)) { Text("$badge") }
            if (status != null) {
                Text(
                    status,
                    Modifier.layoutId(Slot.Status),
                    color = ItmoTheme.colorScheme.onSurfaceVariant,
                    style = ItmoTheme.typography.bodyMedium,
                )
            }
            if (actions != null) {
                Row(Modifier.layoutId(Slot.Actions), verticalAlignment = Alignment.CenterVertically, content = actions)
            }
            if (chevron) {
                Icon(
                    painterResource(Res.drawable.ic_chevron_right),
                    contentDescription = null,
                    Modifier.layoutId(Slot.Chevron),
                    tint = ItmoTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        modifier = modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) { measurables, constraints ->
        fun slot(slot: Slot) = measurables.firstOrNull { it.layoutId == slot }
        val loose = Constraints()
        val side = spacing.cardPadding.roundToPx()
        val gap = RowGap.roundToPx()
        val inset = actionsInset.roundToPx()
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        val tile = slot(Slot.Icon)?.measure(loose)
        val arrow = slot(Slot.Chevron)?.measure(loose)
        val count = slot(Slot.Badge)?.measure(loose)
        val buttons = slot(Slot.Actions)?.measure(loose)
        val text = measurables.first { it.layoutId == Slot.Text }
        val state = slot(Slot.Status)

        val textStart = side + (tile?.let { it.width + gap } ?: 0)
        // Where the row's content ends before the chevron. Buttons stand closer to it than a text does, and their
        // drawn edge, not their target's, stops there.
        val arrowGap = if (buttons != null) spacing.related.roundToPx() else gap
        val contentEnd = width - side - (arrow?.let { it.width + arrowGap } ?: 0)
        val buttonsX = contentEnd + inset - (buttons?.width ?: 0)
        // The end of what precedes the buttons: their drawn edge and the gap before it.
        val beforeButtons = if (buttons != null) buttonsX + inset - spacing.compact.roundToPx() else contentEnd
        val stateWidth = state?.maxIntrinsicWidth(Constraints.Infinity)?.coerceAtMost(StatusMaxWidth.roundToPx()) ?: 0
        val stateX = beforeButtons - stateWidth
        val countX = (if (state != null) stateX - gap else beforeButtons) - (count?.width ?: 0)
        val besideEnd = (if (count != null) countX else if (state != null) stateX else beforeButtons) -
            if (count != null || state != null) gap else 0
        val beside = text.minIntrinsicWidth(Constraints.Infinity) <= besideEnd - textStart

        val textPadding = spacing.content.roundToPx()
        val buttonsPadding = spacing.related.roundToPx()
        val floor = maxOf(ActionsRowMinHeight.roundToPx(), (tile?.height ?: 0) + 2 * spacing.compact.roundToPx())
        if (beside) {
            val words = text.measure(Constraints(maxWidth = besideEnd - textStart))
            val shown = state?.measure(Constraints(maxWidth = stateWidth))
            val height = maxOf(
                floor,
                maxOf(words.height, shown?.height ?: 0) + 2 * textPadding,
                (buttons?.height ?: 0) + 2 * buttonsPadding,
            )
            layout(width, height) {
                tile?.placeRelative(side, (height - tile.height) / 2)
                arrow?.placeRelative(width - side - arrow.width, (height - arrow.height) / 2)
                words.placeRelative(textStart, (height - words.height) / 2)
                count?.placeRelative(countX, (height - count.height) / 2)
                shown?.placeRelative(beforeButtons - shown.width, (height - shown.height) / 2)
                buttons?.placeRelative(buttonsX, (height - buttons.height) / 2)
            }
        } else {
            // Under the title: the status as its second line, the buttons as a line of their own. The badge stays
            // at the end, where a count is looked for.
            val linesEnd = (if (count != null) contentEnd - count.width - gap else contentEnd)
            val linesWidth = (linesEnd - textStart).coerceAtLeast(0)
            val words = text.measure(Constraints(maxWidth = linesWidth))
            val shown = state?.measure(Constraints(maxWidth = linesWidth))
            val lines = words.height + (shown?.height ?: 0)
            val content = textPadding + lines + (buttons?.let { it.height + buttonsPadding } ?: textPadding)
            val height = maxOf(floor, content)
            layout(width, height) {
                val top = (height - content) / 2 + textPadding
                tile?.placeRelative(side, (height - tile.height) / 2)
                arrow?.placeRelative(width - side - arrow.width, (height - arrow.height) / 2)
                count?.placeRelative(contentEnd - count.width, (height - count.height) / 2)
                words.placeRelative(textStart, top)
                shown?.placeRelative(textStart, top + words.height)
                buttons?.placeRelative(textStart - inset, top + lines)
            }
        }
    }
}

private enum class Slot { Icon, Text, Badge, Status, Actions, Chevron }

/** The circle of a [RowIconButton]; its target is `ItmoTheme.spacing.touchTarget`. */
private val RowIconButtonSize = 36.dp
private val RowIconButtonIconSize = 18.dp

/** How far a [RowIconButton]'s target reaches beyond its circle on each side. */
val RowIconButtonInset = 6.dp

/** A group row is at least this tall (design.md "Connected groups"), as [ListRow] is. */
private val ActionsRowMinHeight = 56.dp

/** A status beside the title wraps past this width, as a [ListRow]'s trailing value does. */
private val StatusMaxWidth = 160.dp
