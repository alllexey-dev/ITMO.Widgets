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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.controls.ItmoActivityIndicator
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
    /** A print file by its [RequestFileRow.key]. */
    val onFile: (String) -> Unit = {},
)

/** Tags for host tests. */
object RequestSheetTestTags {
    const val FILE = "request_sheet_file"
    const val FIELD = "request_sheet_field"
    const val STATE = "request_sheet_state"
}

/**
 * A request's sheet (docs/features/requests.md#sheet): the name, the dates and my.itmo's status; the office's comment
 * in full; the print files (the application, a ready document) that a tap downloads and opens, with a spinner while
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
                    Fields(content.fields)
                }
            }
        }
    }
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
        files.forEach { file -> item { File(file, actions) } }
    }
}

/** A print file: a spinner while it loads, the reason in a pill when it failed or cannot open here. */
@Composable
private fun File(file: RequestFileRow, actions: RequestSheetActions) {
    val failed = file.status == RequestFileStatus.FAILED
    ListRow(
        file.name.asString(),
        Modifier.testTag(RequestSheetTestTags.FILE),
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
        onClick = if (file.status == RequestFileStatus.READY || failed) ({ actions.onFile(file.key) }) else null,
    )
}

/** The fields as entered, the label over the value; an empty or file value in the secondary colour. */
@Composable
private fun Fields(fields: List<RequestFieldRow>) {
    SectionHeader(text(RequestsStrings.requests_sheet_fields))
    if (fields.isEmpty()) {
        ListGroupNote(text(RequestsStrings.requests_sheet_no_fields))
        return
    }
    ListGroup {
        fields.forEach { field ->
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .testTag(RequestSheetTestTags.FIELD)
                        .semantics(mergeDescendants = true) {}
                        .padding(horizontal = ItmoTheme.spacing.cardPadding, vertical = ItmoTheme.spacing.content),
                ) {
                    Text(field.label, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
                    Text(
                        field.value.asString(),
                        color = if (field.quiet) ItmoTheme.colorScheme.onSurfaceVariant else ItmoTheme.colorScheme.onSurface,
                        style = ItmoTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
