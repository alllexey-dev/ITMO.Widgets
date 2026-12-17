package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.components.controls.ItmoActivityIndicator
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ConfirmDialog
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ConfirmDialogSurface
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetClose
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetScaffold
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateSize
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupNote
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.kit.StatusPill
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCancelQuestion
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCancelUi
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFieldRow
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFileRow
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFileStatus
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestHeader
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetUiState
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_attach_file
import dev.alllexey.itmowidgets.shared.designsystem.ic_download
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_refresh
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import org.jetbrains.compose.resources.painterResource

/** What a request's sheet asks of its route. */
data class RequestSheetActions(
    val onClose: () -> Unit = {},
    val onRetry: () -> Unit = {},
    /** A print file, or the file attached to a field, by its [RequestFileRow.key]. */
    val onFile: (String) -> Unit = {},
    /** `Отменить заявку` under the header: asks first. */
    val onCancel: () -> Unit = {},
    /** `Отменить заявку` in the question. */
    val onConfirmCancel: () -> Unit = {},
    /** `Назад` in the question, back or a tap outside. */
    val onDismissCancel: () -> Unit = {},
    /** `Проверить ещё раз` after a lost answer the list could not tell about. */
    val onCheckCancel: () -> Unit = {},
)

/** Tags for host tests. */
object RequestSheetTestTags {
    const val FILE = "request_sheet_file"
    const val FIELD = "request_sheet_field"
    const val STATE = "request_sheet_state"
    const val CANCEL = "request_sheet_cancel"
    const val CANCEL_NOTE = "request_sheet_cancel_note"
}

/**
 * A request's sheet (docs/features/requests.md#sheet): the name, the dates and my.itmo's status; `Отменить заявку`
 * while my.itmo says the request is open, which asks first, and what the cancel ended with; the office's comment in
 * full; the print files (the application, a ready document) that a tap downloads and opens, with a spinner while
 * one loads and the reason when it failed; the fields as entered. Stateless; [RequestSheetRoute] feeds it.
 */
@Composable
fun RequestSheetContent(state: RequestSheetUiState, actions: RequestSheetActions, modifier: Modifier = Modifier) {
    SheetScaffold(
        title = text(RequestsStrings.requests_sheet_title),
        modifier = modifier,
        close = SheetClose(text(CoreStrings.common_close), actions.onClose),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ItmoTheme.spacing.screenMargin)
                .padding(bottom = ItmoTheme.spacing.section),
            verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
        ) {
            state.header?.let { Header(it) }
            state.cancel?.let { Cancel(it, actions) }
            state.notice?.let { notice ->
                SectionHeader(text(RequestsStrings.requests_sheet_comment))
                ListGroup {
                    item {
                        Text(
                            notice,
                            Modifier.fillMaxWidth().padding(ItmoTheme.spacing.cardPadding),
                            color = ItmoTheme.colorScheme.onSurface,
                            style = ItmoTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            when (val content = state.content) {
                RequestSheetContent.Loading ->
                    ContentStateLoading(Modifier.testTag(RequestSheetTestTags.STATE), ContentStateSize.Compact)
                is RequestSheetContent.Failed -> ContentState(
                    text(CoreStrings.common_load_error_title),
                    Modifier.testTag(RequestSheetTestTags.STATE),
                    ContentStateSize.Compact,
                    painterResource(Res.drawable.ic_error),
                    content.text.asString(),
                    ContentStateAction(text(CoreStrings.common_retry), actions.onRetry),
                )
                is RequestSheetContent.Shown -> {
                    if (content.files.isNotEmpty()) Files(content.files, actions)
                    Fields(content.fields, actions)
                }
            }
        }
    }
    state.cancelQuestion?.let { question ->
        ConfirmDialog(
            title = text(RequestsStrings.requests_cancel_question),
            confirmLabel = text(RequestsStrings.requests_cancel),
            dismissLabel = text(CoreStrings.common_back),
            onConfirm = actions.onConfirmCancel,
            onDismiss = actions.onDismissCancel,
            text = question.text.asString(),
        )
    }
}

/** The question before the cancel without its window, as [RequestSheetContent] asks it: for the previews. */
@Composable
internal fun RequestCancelQuestionSurface(question: RequestCancelQuestion, actions: RequestSheetActions = RequestSheetActions()) {
    ConfirmDialogSurface(
        title = text(RequestsStrings.requests_cancel_question),
        confirmLabel = text(RequestsStrings.requests_cancel),
        dismissLabel = text(CoreStrings.common_back),
        onConfirm = actions.onConfirmCancel,
        onDismiss = actions.onDismissCancel,
        text = question.text.asString(),
    )
}

/**
 * The cancel under the header: `Отменить заявку` (a spinner while it is on its way) with why the last one withdrew
 * nothing; `Заявка отменена`; or a lost answer the list could not tell about, with `Проверить ещё раз`.
 */
@Composable
private fun Cancel(cancel: RequestCancelUi, actions: RequestSheetActions) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ItmoTheme.spacing.related),
        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
    ) {
        when (cancel) {
            is RequestCancelUi.Offered -> {
                ProgressButton(
                    label = text(RequestsStrings.requests_cancel),
                    onClick = actions.onCancel,
                    modifier = Modifier.testTag(RequestSheetTestTags.CANCEL),
                    style = ProgressButtonStyle.Outlined,
                    inProgress = cancel.inProgress,
                )
                cancel.problem?.let { CancelNote(it.asString(), ItmoTheme.colorScheme.error) }
            }
            is RequestCancelUi.Cancelled -> {
                if (cancel.pill) StatusPill(text(RequestsStrings.requests_cancelled), tone = Tone.Neutral)
                cancel.text?.let { CancelNote(it.asString(), ItmoTheme.colorScheme.onSurfaceVariant) }
            }
            is RequestCancelUi.Unknown -> {
                CancelNote(cancel.text.asString(), ItmoTheme.colorScheme.onSurface)
                ProgressButton(
                    label = text(RequestsStrings.requests_check_again),
                    onClick = actions.onCheckCancel,
                    modifier = Modifier.testTag(RequestSheetTestTags.CANCEL),
                    style = ProgressButtonStyle.Outlined,
                    inProgress = cancel.checking,
                )
            }
        }
    }
}

@Composable
private fun CancelNote(note: String, color: Color) {
    Text(note, Modifier.testTag(RequestSheetTestTags.CANCEL_NOTE), color = color, style = ItmoTheme.typography.bodyMedium)
}

/** The name, the dates and the status pill, read as one heading. */
@Composable
private fun Header(header: RequestHeader) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ItmoTheme.spacing.related).semantics(mergeDescendants = true) { heading() },
        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
    ) {
        Text(header.name, color = ItmoTheme.colorScheme.onSurface, style = ItmoTheme.typography.titleLarge)
        header.dates?.let {
            Text(it.asString(), color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
        }
        StatusPill(header.status.asString(), tone = if (header.open) Tone.Primary else Tone.Success)
    }
}

@Composable
private fun Files(files: List<RequestFileRow>, actions: RequestSheetActions) {
    SectionHeader(text(RequestsStrings.requests_sheet_files), count = "${files.size}")
    ListGroup {
        files.forEach { file -> item { RequestFileListRow(file, actions.onFile) } }
    }
}

/**
 * A file to download and open (a print file, a file attached to a field, a template's sample): a spinner while it
 * loads, the reason in a pill when it failed or cannot open here.
 */
@Composable
internal fun RequestFileListRow(file: RequestFileRow, onFile: (String) -> Unit, modifier: Modifier = Modifier) {
    val failed = file.status == RequestFileStatus.FAILED
    ListRow(
        file.name.asString(),
        modifier.testTag(RequestSheetTestTags.FILE),
        subtitle = file.kind.asString(),
        icon = painterResource(Res.drawable.ic_attach_file),
        iconTone = Tone.Neutral,
        accessory = {
            when (file.status) {
                RequestFileStatus.DOWNLOADING -> ItmoActivityIndicator()
                RequestFileStatus.READY ->
                    Icon(painterResource(Res.drawable.ic_download), null, tint = ItmoTheme.colorScheme.onSurfaceVariant)
                RequestFileStatus.FAILED ->
                    Icon(painterResource(Res.drawable.ic_refresh), null, tint = ItmoTheme.colorScheme.onSurfaceVariant)
                RequestFileStatus.UNAVAILABLE -> Unit
            }
        },
        below = file.note?.let { note ->
            { StatusPill(note.asString(), tone = if (failed) Tone.Error else Tone.Neutral) }
        },
        onClick = if (file.status == RequestFileStatus.READY || failed) ({ onFile(file.key) }) else null,
    )
}

/**
 * The fields as entered, the label over the value; an empty value, or a file my.itmo gives only by name, in the
 * secondary colour. An attached file is a row that opens it; a `multiple_field` lists its numbered blocks.
 */
@Composable
private fun Fields(fields: List<RequestFieldRow>, actions: RequestSheetActions) {
    SectionHeader(text(RequestsStrings.requests_sheet_fields))
    if (fields.isEmpty()) {
        ListGroupNote(text(RequestsStrings.requests_sheet_no_fields))
        return
    }
    ListGroup {
        fields.forEach { field ->
            item {
                val file = field.file
                when {
                    file != null -> Column(Modifier.fillMaxWidth().testTag(RequestSheetTestTags.FIELD)) {
                        Text(
                            field.label,
                            Modifier.padding(horizontal = ItmoTheme.spacing.cardPadding).padding(top = ItmoTheme.spacing.content),
                            color = ItmoTheme.colorScheme.onSurfaceVariant,
                            style = ItmoTheme.typography.bodyMedium,
                        )
                        RequestFileListRow(file, actions.onFile)
                    }
                    field.blocks.isNotEmpty() -> Column(
                        Modifier
                            .fillMaxWidth()
                            .testTag(RequestSheetTestTags.FIELD)
                            .padding(horizontal = ItmoTheme.spacing.cardPadding, vertical = ItmoTheme.spacing.content),
                        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
                    ) {
                        field.blocks.forEach { block ->
                            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                                Text(
                                    block.title,
                                    Modifier.semantics { heading() },
                                    color = ItmoTheme.colorScheme.onSurface,
                                    style = ItmoTheme.typography.titleSmall,
                                )
                                block.lines.forEach { line -> ValueLine(line) }
                            }
                        }
                    }
                    else -> Column(
                        Modifier
                            .fillMaxWidth()
                            .testTag(RequestSheetTestTags.FIELD)
                            .semantics(mergeDescendants = true) {}
                            .padding(horizontal = ItmoTheme.spacing.cardPadding, vertical = ItmoTheme.spacing.content),
                    ) {
                        ValueLine(field)
                    }
                }
            }
        }
    }
}

/** A label over its value. */
@Composable
private fun ValueLine(field: RequestFieldRow) {
    Text(field.label, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
    Text(
        field.value.asString(),
        color = if (field.quiet) ItmoTheme.colorScheme.onSurfaceVariant else ItmoTheme.colorScheme.onSurface,
        style = ItmoTheme.typography.bodyLarge,
    )
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
