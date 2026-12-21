package dev.alllexey.itmowidgets.designsystem.components.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.components.controls.ItmoActivityIndicator
import dev.alllexey.itmowidgets.designsystem.kit.SearchField
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/** An option of a [SearchChoiceDialog]: [key] reports it, [label] is shown, [selected] marks the current choice. */
@Immutable
data class SearchChoiceItem(val key: String, val label: String, val selected: Boolean)

/**
 * What the list of a [SearchChoiceDialog] shows: [Items] the options (an empty list shows [Items.emptyText]),
 * [Loading] while they are on their way, [Message] a text in place of them ([Message.onClick] makes it a retry).
 */
sealed interface SearchChoiceContent {
    data class Items(val items: List<SearchChoiceItem>, val emptyText: String) : SearchChoiceContent

    data object Loading : SearchChoiceContent

    data class Message(val text: String, val onClick: (() -> Unit)? = null) : SearchChoiceContent
}

/**
 * Picks from a long list that the caller searches as one types (a server-side dictionary of people): the
 * [SearchField] on top, then the options in one bounded area that loading, results and messages share, so the dialog
 * does not jump. One choice ([multiple] false) reports [onSelect] on a tap and the caller stops showing the dialog;
 * several are checked inside the dialog, starting at [initialSelected] and kept across queries, and [confirmLabel]
 * reports them through [onConfirm]. [dismissLabel], Back and a tap outside call [onDismiss].
 * Set [saveSelection] to false for personal choices that must never enter saved instance state.
 */
@Composable
fun SearchChoiceDialog(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    searchPlaceholder: String,
    clearLabel: String,
    content: SearchChoiceContent,
    multiple: Boolean,
    initialSelected: Set<String>,
    confirmLabel: String,
    dismissLabel: String,
    onSelect: (String) -> Unit,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    saveSelection: Boolean = true,
) {
    DialogWindow(onDismissRequest = onDismiss) {
        SearchChoiceDialogSurface(
            title, query, onQueryChange, searchPlaceholder, clearLabel, content, multiple, initialSelected,
            confirmLabel, dismissLabel, onSelect, onConfirm, onDismiss, modifier, saveSelection,
        )
    }
}

/** [SearchChoiceDialog] without its window: for previews and for hosts that own the window. */
@Composable
fun SearchChoiceDialogSurface(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    searchPlaceholder: String,
    clearLabel: String,
    content: SearchChoiceContent,
    multiple: Boolean,
    initialSelected: Set<String>,
    confirmLabel: String,
    dismissLabel: String,
    onSelect: (String) -> Unit,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    saveSelection: Boolean = true,
) {
    // The keys checked in this dialog, in the order checked; a query that hides one keeps it checked.
    var checked by if (saveSelection) {
        rememberSaveable { mutableStateOf(initialSelected.toList()) }
    } else {
        remember { mutableStateOf(initialSelected.toList()) }
    }
    DialogSurface(
        title = title,
        modifier = modifier,
        fullBleedContent = true,
        buttons = {
            TextButton(onClick = onDismiss) { Text(dismissLabel) }
            if (multiple) TextButton(onClick = { onConfirm(checked) }) { Text(confirmLabel) }
        },
        content = {
            Column {
                SearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = searchPlaceholder,
                    clearLabel = clearLabel,
                    modifier = Modifier.padding(horizontal = ItmoTheme.spacing.section),
                    onDialog = true,
                )
                Box(Modifier.fillMaxWidth().height(ListHeight).padding(top = ItmoTheme.spacing.compact)) {
                    when (content) {
                        SearchChoiceContent.Loading -> ItmoActivityIndicator(Modifier.align(Alignment.Center))
                        is SearchChoiceContent.Message -> Message(content.text, content.onClick)
                        is SearchChoiceContent.Items -> if (content.items.isEmpty()) {
                            Message(content.emptyText, null)
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(content.items, key = { it.key }) { item ->
                                    if (multiple) {
                                        val on = item.key in checked
                                        ChoiceRow(
                                            item.label,
                                            Modifier.toggleable(on, role = Role.Checkbox) {
                                                checked = if (it) checked + item.key else checked - item.key
                                            },
                                        ) {
                                            Checkbox(checked = on, onCheckedChange = null)
                                        }
                                    } else {
                                        ChoiceRow(
                                            item.label,
                                            Modifier.selectable(item.selected, role = Role.RadioButton) { onSelect(item.key) },
                                        ) {
                                            RadioButton(selected = item.selected, onClick = null)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

/** A line in place of the options, read out when it changes; with [onClick] the whole area asks again. */
@Composable
private fun Message(text: String, onClick: (() -> Unit)?) {
    Box(
        Modifier
            .fillMaxSize()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = ItmoTheme.spacing.section),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = ItmoTheme.colorScheme.onSurfaceVariant,
            style = ItmoTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** The options' area: about six rows, the same for every state. */
private val ListHeight = 320.dp
