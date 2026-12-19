package dev.alllexey.itmowidgets.designsystem.components.controls

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_check
import org.jetbrains.compose.resources.painterResource

/**
 * A switch with a check in the thumb when on. With [onCheckedChange] null the switch
 * only shows [checked] and the caller's row carries the toggle (and its semantics), as a toggleable row does.
 */
@Composable
fun ItmoSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        // The checked thumb uses onPrimary, so the mark needs its contrasting pair.
        colors = SwitchDefaults.colors(checkedIconColor = ItmoTheme.colorScheme.primary),
        thumbContent = if (checked) {
            { Icon(painterResource(Res.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
        } else {
            null
        },
    )
}
