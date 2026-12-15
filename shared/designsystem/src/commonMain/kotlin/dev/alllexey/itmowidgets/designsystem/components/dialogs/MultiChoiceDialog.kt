package dev.alllexey.itmowidgets.designsystem.components.dialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/**
 * Picks any number of [options] (`setMultiChoiceItems`): checkbox rows that start at [selected] (indices) and change
 * only inside the dialog; [confirmLabel] reports the checked indices in the options' order through [onConfirm], and
 * the caller stops showing the dialog. [dismissLabel], Back and a tap outside call [onDismiss] and keep nothing.
 */
@Composable
fun MultiChoiceDialog(
    title: String,
    options: List<String>,
    selected: Set<Int>,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DialogWindow(onDismissRequest = onDismiss) {
        MultiChoiceDialogSurface(title, options, selected, confirmLabel, dismissLabel, onConfirm, onDismiss, modifier)
    }
}

/** [MultiChoiceDialog] without its window: for previews and for hosts that own the window. */
@Composable
fun MultiChoiceDialogSurface(
    title: String,
    options: List<String>,
    selected: Set<Int>,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var checked by rememberSaveable(options) { mutableStateOf(selected.toList()) }
    DialogSurface(
        title = title,
        modifier = modifier,
        fullBleedContent = true,
        buttons = {
            TextButton(onClick = onDismiss) { Text(dismissLabel) }
            TextButton(onClick = { onConfirm(checked.sorted()) }) { Text(confirmLabel) }
        },
        content = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEachIndexed { index, option ->
                    val on = index in checked
                    ChoiceRow(
                        option,
                        Modifier.toggleable(on, role = Role.Checkbox) { checked = if (it) checked + index else checked - index },
                    ) {
                        Checkbox(checked = on, onCheckedChange = null)
                    }
                }
            }
        },
    )
}
