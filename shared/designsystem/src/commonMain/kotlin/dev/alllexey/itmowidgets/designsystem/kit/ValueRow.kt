package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/**
 * A row of a [ListGroup] that shows a value to read or copy (a login, a password): the [label] over the [value], with
 * the value's [buttons] ([ValueRowButton]) at the end. A [hidden] value ([HiddenValue] instead of a secret) is not
 * read out.
 */
@Composable
fun ValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    hidden: Boolean = false,
    buttons: @Composable () -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = ItmoTheme.spacing.cardPadding, end = ItmoTheme.spacing.compact)
            .padding(vertical = ItmoTheme.spacing.compact),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = ItmoTheme.spacing.compact)) {
            Text(label, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
            Text(
                value,
                if (hidden) Modifier.clearAndSetSemantics { } else Modifier,
                color = ItmoTheme.colorScheme.onSurface,
                style = ItmoTheme.typography.bodyLarge,
                fontFamily = if (monospace) FontFamily.Monospace else null,
            )
        }
        buttons()
    }
}

/** An icon button of a [ValueRow] (show, hide, copy), named by [label] for accessibility services. */
@Composable
fun ValueRowButton(icon: Painter, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(icon, label, tint = ItmoTheme.colorScheme.primary)
    }
}

/** The same eight dots for every hidden value, so the row does not tell its length. */
const val HiddenValue = "••••••••"
