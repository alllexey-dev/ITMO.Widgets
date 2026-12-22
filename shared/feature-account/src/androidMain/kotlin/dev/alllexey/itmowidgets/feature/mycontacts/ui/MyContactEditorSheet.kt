package dev.alllexey.itmowidgets.feature.mycontacts.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ConfirmDialog
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetClose
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetScaffold
import dev.alllexey.itmowidgets.designsystem.kit.ItmoFilterChip
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactEditorEvent
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactEditorUiState
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactEditorViewModel
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactKeyboard
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.label
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.hint
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings

/** What the editor asks of its view model and host. */
@Immutable
data class MyContactEditorActions(
    val onClose: () -> Unit = {},
    val onOpenRoute: (AppRoute) -> Unit = {},
    val onSelectKind: (MyContactKind) -> Unit = {},
    val onMoreKinds: () -> Unit = {},
    val onTextChanged: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onDismissDelete: () -> Unit = {},
)

/** Tags for host tests. */
object MyContactEditorTestTags {
    const val SHEET = "my_contact_editor"
    const val FIELD = "my_contact_editor_field"
    const val MORE = "my_contact_editor_more"
    const val SAVE = "my_contact_editor_save"
    const val DELETE = "my_contact_editor_delete"
    const val MESSAGE = "my_contact_editor_message"

    fun kind(kind: MyContactKind) = "my_contact_editor_kind_${kind.name}"
}

/**
 * The editor of the route's contact [id] (a new one when null) over its view model. A saved change closes the sheet
 * ([onClose]); a failure before ISU answered reaches [onFailure] (the host's snackbar) and the form stays.
 */
@Composable
fun MyContactEditorRoute(
    id: String?,
    viewModel: MyContactEditorViewModel,
    onClose: () -> Unit,
    onOpenRoute: (AppRoute) -> Unit,
    onFailure: (AppError) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    val failure by rememberUpdatedState(onFailure)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel) { viewModel.start(id) }
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    MyContactEditorEvent.Closed -> close()
                    is MyContactEditorEvent.Failed -> failure(event.error)
                }
            }
        }
    }
    val actions = remember(viewModel) {
        MyContactEditorActions(
            onClose = { close() },
            onOpenRoute = onOpenRoute,
            onSelectKind = viewModel::selectKind,
            onMoreKinds = viewModel::showMoreKinds,
            onTextChanged = viewModel::onTextChanged,
            onSave = viewModel::save,
            onDelete = viewModel::askDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onDismissDelete = viewModel::dismissDelete,
        )
    }
    MyContactEditorSheetContent(state, actions)
}

/**
 * A new contact (`Новый контакт`): its kind as chips (e-mail, phone, site, Telegram, VK, the rarer networks after
 * `Ещё`), then one field with the kind's keyboard. A contact of the list: its kind as the title, the field with its
 * value, `Удалить` next to `Сохранить`. The app's check of the value and ISU's own refusal show under the field;
 * the buttons show their progress while ISU is asked. A row ISU lists under no known type shows its value and can
 * only be deleted.
 */
@Composable
fun MyContactEditorSheetContent(state: MyContactEditorUiState, actions: MyContactEditorActions, modifier: Modifier = Modifier) {
    SheetScaffold(
        title = state.title.asString(),
        modifier = modifier.testTag(MyContactEditorTestTags.SHEET),
        close = SheetClose(text(CoreStrings.common_close), actions.onClose),
        footer = { Footer(state, actions) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ItmoTheme.spacing.screenMargin)
                .padding(bottom = ItmoTheme.spacing.compact),
            verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
        ) {
            when {
                state.oldKept -> Message(text(AccountStrings.my_contacts_old_kept))
                state.unreadable -> Message(text(AccountStrings.my_contacts_unreadable_change))
                else -> Form(state, actions)
            }
        }
    }
    if (state.confirmingDelete) {
        ConfirmDialog(
            title = text(AccountStrings.my_contacts_delete_title),
            confirmLabel = text(AccountStrings.my_contacts_delete),
            dismissLabel = text(CoreStrings.common_cancel),
            onConfirm = actions.onConfirmDelete,
            onDismiss = actions.onDismissDelete,
            text = text(AccountStrings.my_contacts_delete_text, state.original),
            danger = true,
        )
    }
}

@Composable
private fun Form(state: MyContactEditorUiState, actions: MyContactEditorActions) {
    if (!state.editing) KindChips(state, actions)
    val kind = state.kind ?: return
    if (kind == MyContactKind.OTHER) {
        Text(state.original, style = ItmoTheme.typography.bodyLarge)
        Message(text(AccountStrings.my_contacts_other_note))
        return
    }
    ValueField(state, actions)
}

/** The kinds stay where they are; the chosen one is only marked. `Ещё` adds the rarer ones after them. */
@Composable
private fun KindChips(state: MyContactEditorUiState, actions: MyContactEditorActions) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact)) {
        state.shownKinds.forEach { kind ->
            ItmoFilterChip(
                kind.label.asString(),
                selected = kind == state.kind,
                onClick = { actions.onSelectKind(kind) },
                modifier = Modifier.testTag(MyContactEditorTestTags.kind(kind)),
            )
        }
        if (state.hasMoreKinds) {
            ItmoFilterChip(
                text(AccountStrings.my_contacts_more),
                selected = false,
                onClick = actions.onMoreKinds,
                modifier = Modifier.testTag(MyContactEditorTestTags.MORE),
            )
        }
    }
}

/** One field that takes no line breaks; text set from outside puts the cursor at its end. */
@Composable
private fun ValueField(state: MyContactEditorUiState, actions: MyContactEditorActions) {
    val text = state.text
    var edited by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    val shown = if (edited.text == text) edited else TextFieldValue(text, TextRange(text.length))
    val error = state.problem?.hint?.asString() ?: state.refusal
    OutlinedTextField(
        value = shown,
        onValueChange = { next ->
            val single = next.copy(text = next.text.replace(LINE_BREAK, " "))
            edited = single
            if (single.text != text) actions.onTextChanged(single.text)
        },
        modifier = Modifier.fillMaxWidth().testTag(MyContactEditorTestTags.FIELD),
        label = state.fieldLabel?.let { label -> { Text(label.asString()) } },
        supportingText = error?.let { { Text(it, Modifier.testTag(MyContactEditorTestTags.MESSAGE)) } },
        isError = error != null,
        enabled = !state.busy,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = state.keyboard.type,
            imeAction = ImeAction.Done,
        ),
        singleLine = false,
        maxLines = MAX_LINES,
    )
}

@Composable
private fun Footer(state: MyContactEditorUiState, actions: MyContactEditorActions) {
    val buttons = Modifier.padding(horizontal = ItmoTheme.spacing.screenMargin).padding(top = ItmoTheme.spacing.compact)
    when {
        state.oldKept -> ProgressButton(
            text(AccountStrings.my_contacts_done),
            actions.onClose,
            buttons.fillMaxWidth().testTag(MyContactEditorTestTags.SAVE),
        )
        state.unreadable -> ProgressButton(
            text(AccountStrings.my_contacts_open_isu),
            { actions.onOpenRoute(AppRoutes.ItmoWeb(AppRoutes.MyContacts.ISU_PAGE)) },
            buttons.fillMaxWidth().testTag(MyContactEditorTestTags.SAVE),
            style = ProgressButtonStyle.Tonal,
        )
        else -> Row(buttons, horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact)) {
            if (state.canDelete) {
                ProgressButton(
                    text(AccountStrings.my_contacts_delete),
                    actions.onDelete,
                    Modifier.weight(1f).testTag(MyContactEditorTestTags.DELETE),
                    style = ProgressButtonStyle.Danger,
                    inProgress = state.deleting,
                    enabled = !state.saving,
                )
            }
            if (state.editable) {
                ProgressButton(
                    text(AccountStrings.my_contacts_save),
                    actions.onSave,
                    Modifier.weight(1f).testTag(MyContactEditorTestTags.SAVE),
                    inProgress = state.saving,
                    // While saving the button stays enabled to show its progress; it ignores taps then.
                    enabled = state.saving || state.canSave && !state.deleting,
                )
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        Modifier.testTag(MyContactEditorTestTags.MESSAGE),
        color = ItmoTheme.colorScheme.onSurfaceVariant,
        style = ItmoTheme.typography.bodyMedium,
    )
}

private val MyContactKeyboard.type: KeyboardType
    get() = when (this) {
        MyContactKeyboard.EMAIL -> KeyboardType.Email
        MyContactKeyboard.PHONE -> KeyboardType.Phone
        MyContactKeyboard.URL -> KeyboardType.Uri
        MyContactKeyboard.TEXT -> KeyboardType.Ascii
    }

private val LINE_BREAK = Regex("[\r\n]")
private const val MAX_LINES = 4
