package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/**
 * The second pane of a wide window before anything is opened from the list beside it (ADR 0045): a quiet [icon] in a
 * tinted circle over one or two lines of [text], centred in the pane, on the screens' background. It is not a
 * target: TalkBack reads the text once, as plain text.
 */
@Composable
fun EmptyPane(icon: Painter, text: String, modifier: Modifier = Modifier) {
    val colors = ItmoTheme.colorScheme
    Box(modifier.fillMaxSize().background(colors.background), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = EmptyPaneTextWidth)
                .padding(ItmoTheme.spacing.screenMargin)
                .semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.screenMargin),
        ) {
            Box(
                Modifier.size(EmptyPaneCircle).background(colors.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, Modifier.size(EmptyPaneIcon), tint = colors.onSurfaceVariant)
            }
            Text(
                text,
                color = colors.onSurfaceVariant,
                style = ItmoTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val EmptyPaneCircle = 72.dp
private val EmptyPaneIcon = 32.dp

/** About 35 characters of body text a line, so a placeholder breaks into one or two calm lines. */
private val EmptyPaneTextWidth = 320.dp
