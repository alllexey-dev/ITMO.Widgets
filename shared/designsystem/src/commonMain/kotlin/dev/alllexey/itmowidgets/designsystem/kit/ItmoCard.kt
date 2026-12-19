package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_history
import dev.alllexey.itmowidgets.shared.designsystem.ic_lock
import org.jetbrains.compose.resources.painterResource
import dev.alllexey.itmowidgets.designsystem.components.buttons.TonalButton

/**
 * A card with one topic (`Card.Content`, 20 dp, no stroke): [cardSurface] by default, a [tone]'s container to stand
 * out. With [wash] the tone is a 12 % wash over the card's own surface and the content keeps the surface's colours: a
 * card marked among its neighbours without outweighing them. [hero] is the one hero of a screen (`Card.Hero`, 28 dp,
 * 20 dp padding); at most one per screen. [onClickLabel] names what a tap does for TalkBack.
 */
@Composable
fun ItmoCard(
    modifier: Modifier = Modifier,
    tone: Tone? = null,
    wash: Boolean = false,
    hero: Boolean = false,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = if (hero) ItmoTheme.shapes.cardHero else ItmoTheme.shapes.cardContent
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier),
        shape = shape,
        color = when {
            tone == null -> cardSurface()
            wash -> tone.ink().copy(alpha = WASH_ALPHA).compositeOver(cardSurface())
            else -> tone.container()
        },
        contentColor = if (tone == null || tone == Tone.Neutral || wash) ItmoTheme.colorScheme.onSurface else tone.onContainer(),
    ) {
        Column(
            Modifier.padding(if (hero) ItmoTheme.spacing.summaryPadding else ItmoTheme.spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(CardContentGap),
            content = content,
        )
    }
}

/** A rounded square with an icon in a tone, for rows and notices. */
@Composable
fun IconTile(icon: Painter, tone: Tone, modifier: Modifier = Modifier, size: Dp = IconTileSize) {
    Box(
        modifier.size(size).clip(ItmoTheme.shapes.medium).background(tone.container()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(size * ICON_SHARE), tint = tone.onContainer())
    }
}

/** A rounded square with a short text in a tone (a mark's `+9`), the same size as an [IconTile]. */
@Composable
fun TextTile(text: String, tone: Tone, modifier: Modifier = Modifier, size: Dp = IconTileSize) {
    Box(
        modifier.size(size).clip(ItmoTheme.shapes.medium).background(tone.container()),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = tone.onContainer(),
            style = ItmoTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Something here is locked for the viewer, with a fix they can do: an icon tile, what is unavailable, why, and one
 * tonal [fix] (`Подключить`). It stands where the missing content would be; never a silent hide.
 */
@Composable
fun GateCard(
    title: String,
    reason: String,
    fix: String,
    onFix: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter = painterResource(Res.drawable.ic_lock),
) = NoticeCard(title, reason, icon, Tone.Warning, NoticeAction(fix, onFix), modifier)

/**
 * Not a lock but something worth doing (`Добавить ссылку`, `Посчитать с ИИ`): the same layout as [GateCard] with its
 * [action]; while [inProgress] the button shows its own progress and ignores taps.
 */
@Composable
fun ActionCard(
    title: String,
    reason: String,
    action: String,
    onAction: () -> Unit,
    icon: Painter,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Primary,
    inProgress: Boolean = false,
) = NoticeCard(title, reason, icon, tone, NoticeAction(action, onAction, inProgress), modifier)

/**
 * Locked with no fix for the viewer: what is closed and why, no button. Not for someone else's privacy, where hidden
 * data is simply absent.
 */
@Composable
fun LockNote(
    title: String,
    reason: String,
    modifier: Modifier = Modifier,
    icon: Painter = painterResource(Res.drawable.ic_lock),
) = NoticeCard(title, reason, icon, Tone.Neutral, null, modifier)

private class NoticeAction(val label: String, val onClick: () -> Unit, val inProgress: Boolean = false)

@Composable
private fun NoticeCard(title: String, reason: String, icon: Painter, tone: Tone, action: NoticeAction?, modifier: Modifier) {
    ItmoCard(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(RowGap), verticalAlignment = Alignment.Top) {
            IconTile(icon, tone)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related)) {
                Text(title, style = ItmoTheme.typography.titleMedium)
                Text(reason, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
                if (action != null) {
                    TonalButton(onClick = { if (!action.inProgress) action.onClick() }, Modifier.padding(top = ItmoTheme.spacing.compact)) {
                        // The label stays measured and read; only its pixels give way to the indicator.
                        Box(contentAlignment = Alignment.Center) {
                            Text(action.label, Modifier.alpha(if (action.inProgress) 0f else 1f))
                            if (action.inProgress) {
                                CircularProgressIndicator(
                                    Modifier.size(ButtonIndicator),
                                    color = LocalContentColor.current,
                                    strokeWidth = ButtonIndicatorStroke,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Mark cached data with its age, not a disabled appearance: links and disclosures still work offline.
 */
@Composable
fun StaleContent(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CardContentGap)) {
        Row(
            Modifier.padding(start = ItmoTheme.spacing.related),
            horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = ItmoTheme.colorScheme.onSurfaceVariant
            Icon(painterResource(Res.drawable.ic_history), null, Modifier.size(18.dp), tint = color)
            Text(label, color = color, style = ItmoTheme.typography.labelLarge)
        }
        content()
    }
}

/** The progress inside a notice card's button, as `ProgressButton` draws it. */
private val ButtonIndicator = 14.dp
private val ButtonIndicatorStroke = 2.dp

/** A washed card's tone over its surface, as a status pill's wash. */
private const val WASH_ALPHA = 31f / 255f

/** Between the lines of a card. */
private val CardContentGap = 6.dp

/** Between a tile and its text. */
internal val RowGap = 14.dp

internal val IconTileSize = 40.dp
private const val ICON_SHARE = 0.55f
