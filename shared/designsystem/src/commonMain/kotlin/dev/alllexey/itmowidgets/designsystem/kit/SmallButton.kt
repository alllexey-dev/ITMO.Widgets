package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import dev.alllexey.itmowidgets.designsystem.components.buttons.tonalButtonColors

/**
 * An extra-small M3E button with a short [text] on one line and an optional [icon]. Filled, it is the one action
 * of an area (`Подключиться` on the online lesson that runs on Сегодня). [tonal], it is a quiet quick action that may
 * stand in a row of its kind (`My ITMO` and `ИСУ` on the person card, the way to the room on Сегодня), in
 * [tonalButtonColors]. A longer text ends in an ellipsis.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    tonal: Boolean = false,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = ButtonDefaults.ExtraSmallContainerHeight),
        colors = if (tonal) tonalButtonColors() else ButtonDefaults.buttonColors(),
        contentPadding = ButtonDefaults.ExtraSmallContentPadding,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, Modifier.size(ButtonDefaults.ExtraSmallIconSize))
        }
        Text(
            text,
            if (icon != null) Modifier.padding(start = ButtonDefaults.ExtraSmallIconSpacing) else Modifier,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
