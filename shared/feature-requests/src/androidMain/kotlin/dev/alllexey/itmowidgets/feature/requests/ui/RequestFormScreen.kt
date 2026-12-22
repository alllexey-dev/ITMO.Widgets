package dev.alllexey.itmowidgets.feature.requests.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.buttons.ButtonRow
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.components.controls.ItmoActivityIndicator
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ChoiceDialog
import dev.alllexey.itmowidgets.designsystem.components.dialogs.MultiChoiceDialog
import dev.alllexey.itmowidgets.designsystem.components.dialogs.SearchChoiceContent
import dev.alllexey.itmowidgets.designsystem.components.dialogs.SearchChoiceDialog
import dev.alllexey.itmowidgets.designsystem.components.dialogs.SearchChoiceDialogSurface
import dev.alllexey.itmowidgets.designsystem.components.dialogs.SearchChoiceItem
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenu
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuGroup
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuItem
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateActionStyle
import dev.alllexey.itmowidgets.designsystem.components.state.Skeleton
import dev.alllexey.itmowidgets.designsystem.components.state.SkeletonStyle
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.RowIconButton
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestConfirmRow
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFieldKey
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormBanner
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormBlocks
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormEvent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormFieldRow
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormFileState
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormHeader
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormInput
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormMoment
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormOptions
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormResult
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormSearch
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormUiState
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormViewModel
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_add
import dev.alllexey.itmowidgets.shared.designsystem.ic_arrow_drop_down
import dev.alllexey.itmowidgets.shared.designsystem.ic_attach_file
import dev.alllexey.itmowidgets.shared.designsystem.ic_calendar_month
import dev.alllexey.itmowidgets.shared.designsystem.ic_check_circle
import dev.alllexey.itmowidgets.shared.designsystem.ic_close
import dev.alllexey.itmowidgets.shared.designsystem.ic_delete
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_info
import dev.alllexey.itmowidgets.shared.designsystem.ic_open_in_new
import dev.alllexey.itmowidgets.shared.designsystem.ic_schedule
import dev.alllexey.itmowidgets.shared.designsystem.ic_search
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource

/** Where a file comes from: the system's document picker, or the photo picker. */
enum class RequestFilePick { DOCUMENT, PHOTO }

/** What the form asks of its route. */
data class RequestFormActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onText: (RequestFieldKey, String) -> Unit = { _, _ -> },
    val onDate: (RequestFieldKey, RequestFormMoment) -> Unit = { _, _ -> },
    val onDateTime: (RequestFieldKey, RequestFormMoment) -> Unit = { _, _ -> },
    val onChoices: (RequestFieldKey, List<String>) -> Unit = { _, _ -> },
    val onRetryOptions: (RequestFieldKey) -> Unit = {},
    /** The query of a searchable dictionary's picker; "" when it opens. */
    val onSearch: (RequestFieldKey, String) -> Unit = { _, _ -> },
    val onEndSearch: () -> Unit = {},
    /** Opens the platform picker for the file field [RequestFieldKey]. */
    val onAttach: (RequestFieldKey, RequestFilePick) -> Unit = { _, _ -> },
    val onRetryUpload: (RequestFieldKey) -> Unit = {},
    val onRemoveFile: (RequestFieldKey) -> Unit = {},
    val onAddBlock: (Long) -> Unit = {},
    val onRemoveBlock: (Long, Long) -> Unit = { _, _ -> },
    /** A template attachment's row, by its key. */
    val onAttachment: (String) -> Unit = {},
    val onRetrySync: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onSend: () -> Unit = {},
    val onRecheck: () -> Unit = {},
    val onReturnToRequest: () -> Unit = {},
    /** `К заявкам`: the list, past the catalog. */
    val onDone: () -> Unit = {},
    /** The website of a form the app does not fill. */
    val onOpen: (AppRoute) -> Unit = {},
)

/** Tags for host tests. */
object RequestFormTestTags {
    const val FIELD = "request_form_field"
    const val FILE = "request_form_file"
    const val ATTACH = "request_form_attach"
    const val BLOCK = "request_form_block"
    const val ADD_BLOCK = "request_form_add_block"
    const val NEXT = "request_form_next"
    const val EDIT = "request_form_edit"
    const val SEND = "request_form_send"
    const val BANNER = "request_form_banner"
    const val CONFIRM_ROW = "request_form_confirm_row"
}

/**
 * The form of the route's [templateId] over its view model. Back on the confirmation returns to the form, and does
 * nothing while the request is on its way; elsewhere it leaves. A file comes from the system's document picker or
 * the photo picker and is read through the `ContentResolver` only for its upload; a downloaded attachment opens in
 * any app that views its type.
 */
@Composable
fun RequestFormRoute(
    templateId: Long,
    viewModel: RequestFormViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onOpen: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel, templateId) {
        viewModel.start(templateId)
        viewModel.events.collect { event ->
            when (event) {
                is RequestFormEvent.OpenFile -> {
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(Uri.parse(event.uri), event.mimeType)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        viewModel.onOpenFailed(event.key)
                    }
                }
            }
        }
    }
    BackHandler(enabled = state.content is RequestFormContent.Confirming) { viewModel.back() }
    // The field a picker was opened for; kept across the picker's activity.
    var attaching by rememberSaveable { mutableStateOf<String?>(null) }
    val picked: (Uri?) -> Unit = { uri ->
        val key = attaching?.let(::decodeKey)
        attaching = null
        if (uri != null && key != null) viewModel.pickFile(key, ContentPickedFile(context.contentResolver, uri))
    }
    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), picked)
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), picked)
    val actions = remember(viewModel, document, photo) {
        RequestFormActions(
            onBack = { if (!viewModel.back()) onBack() },
            onRetry = viewModel::retry,
            onText = viewModel::setText,
            onDate = { key, at -> viewModel.setDate(key, at.year, at.month, at.day) },
            onDateTime = { key, at -> viewModel.setDateTime(key, at.year, at.month, at.day, at.hour, at.minute) },
            onChoices = viewModel::setChoices,
            onRetryOptions = viewModel::retryOptions,
            onSearch = viewModel::search,
            onEndSearch = viewModel::endSearch,
            onAttach = { key, pick ->
                attaching = encodeKey(key)
                when (pick) {
                    RequestFilePick.DOCUMENT -> document.launch(arrayOf(ANY_TYPE))
                    RequestFilePick.PHOTO ->
                        photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            },
            onRetryUpload = viewModel::retryUpload,
            onRemoveFile = viewModel::removeFile,
            onAddBlock = viewModel::addBlock,
            onRemoveBlock = viewModel::removeBlock,
            onAttachment = viewModel::openAttachment,
            onRetrySync = viewModel::retrySync,
            onNext = viewModel::next,
            onEdit = viewModel::edit,
            onSend = viewModel::send,
            onRecheck = viewModel::recheck,
            onReturnToRequest = viewModel::returnToRequest,
            onDone = onDone,
            onOpen = onOpen,
        )
    }
    RequestFormScreen(state, actions, modifier)
}

/**
 * `Новая заявка` for one template (docs/features/requests.md#form): the form, the confirmation that repeats the
 * values, the result. Pickers open as dialogs over it. Stateless but for which picker is open; [RequestFormRoute]
 * feeds it.
 */
@Composable
fun RequestFormScreen(state: RequestFormUiState, actions: RequestFormActions, modifier: Modifier = Modifier) {
    ItmoDetailScreen(
        title = text(RequestsStrings.requests_new),
        onBack = actions.onBack,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                    start = ItmoTheme.spacing.screenMargin,
                    end = ItmoTheme.spacing.screenMargin,
                    top = ItmoTheme.spacing.related,
                    bottom = ItmoTheme.spacing.section,
                ),
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
            ) {
                when (val content = state.content) {
                    RequestFormContent.Loading -> Skeleton(SkeletonStyle.Cards, padding = 0.dp)
                    is RequestFormContent.Failed -> ContentState(
                        text(CoreStrings.common_load_error_title),
                        icon = painterResource(Res.drawable.ic_error),
                        description = content.text.asString(),
                        action = ContentStateAction(text(CoreStrings.common_retry), actions.onRetry),
                    )
                    is RequestFormContent.Closed -> ContentState(
                        text(RequestsStrings.requests_form_closed_title),
                        icon = painterResource(Res.drawable.ic_info),
                        description = listOf(content.name, content.reason.asString()).filter { it.isNotEmpty() }.joinToString("\n\n"),
                    )
                    is RequestFormContent.OnWebsite -> ContentState(
                        text(RequestsStrings.requests_form_website_title),
                        icon = painterResource(Res.drawable.ic_open_in_new),
                        description = listOf(content.name, text(RequestsStrings.requests_form_website_text))
                            .filter { it.isNotEmpty() }.joinToString("\n\n"),
                        action = ContentStateAction(text(RequestsStrings.requests_form_website_open), { actions.onOpen(content.route) }),
                    )
                    is RequestFormContent.Editing -> Editing(content, actions)
                    is RequestFormContent.Confirming -> Confirming(content, actions)
                    is RequestFormContent.Done -> Done(content, actions)
                }
            }
        }
    }
}

@Composable
private fun Header(header: RequestFormHeader) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ItmoTheme.spacing.related),
        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
    ) {
        Text(
            header.name,
            Modifier.semantics { heading() },
            color = ItmoTheme.colorScheme.onSurface,
            style = ItmoTheme.typography.titleLarge,
        )
        header.description?.let {
            Text(it, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
        }
        header.units?.let {
            Text(it.asString(), color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Banner(text: String, retry: (() -> Unit)? = null) {
    ListGroup(Modifier.testTag(RequestFormTestTags.BANNER)) {
        item {
            Column(Modifier.fillMaxWidth().padding(ItmoTheme.spacing.cardPadding)) {
                Text(text, color = ItmoTheme.colorScheme.error, style = ItmoTheme.typography.bodyMedium)
                if (retry != null) TextButton(onClick = retry) { Text(text(CoreStrings.common_retry)) }
            }
        }
    }
}

@Composable
private fun Editing(content: RequestFormContent.Editing, actions: RequestFormActions) {
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var pickingTime by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedDay by remember { mutableStateOf<RequestFormMoment?>(null) }
    val open: (RequestFormFieldRow) -> Unit = { field ->
        when {
            field.options is RequestFormOptions.Failed -> actions.onRetryOptions(field.key)
            field.searchable -> actions.onSearch(field.key, "")
            else -> picking = encodeKey(field.key)
        }
    }
    Header(content.header)
    content.banner?.let { banner: RequestFormBanner ->
        Banner(banner.text.asString(), if (banner.retry) actions.onRetrySync else null)
    }
    if (content.attachments.isNotEmpty()) {
        SectionHeader(text(RequestsStrings.requests_form_attachments))
        ListGroup {
            content.attachments.forEach { file -> item { RequestFileListRow(file, actions.onAttachment) } }
        }
    }
    content.fields.forEach { field ->
        key(field.key) {
            val blocks = field.blocks
            if (blocks != null) BlocksField(field, blocks, actions, open) else Field(field, actions, open)
        }
    }
    ProgressButton(
        text(RequestsStrings.requests_form_next),
        actions.onNext,
        Modifier.fillMaxWidth().testTag(RequestFormTestTags.NEXT),
        inProgress = content.busy,
    )
    val field = picking?.let(::decodeKey)?.let(content::row)
    if (field != null) {
        Picker(
            field,
            content.today,
            onDismiss = { picking = null },
            onDay = { day ->
                picking = null
                if (field.input == RequestFormInput.DATE_TIME) {
                    pickedDay = day
                    pickingTime = encodeKey(field.key)
                } else {
                    actions.onDate(field.key, day)
                }
            },
            actions = actions,
        )
    }
    val timed = pickingTime?.let(::decodeKey)?.let(content::row)
    val day = pickedDay
    if (timed != null && day != null) {
        TimeDialog(
            initial = timed.moment ?: day,
            onDismiss = { pickingTime = null },
            onPick = { hour, minute ->
                pickingTime = null
                actions.onDateTime(timed.key, day.copy(hour = hour, minute = minute))
            },
        )
    }
    val search = content.search
    val searched = search?.let { content.row(it.key) }
    if (search != null && searched != null) SearchPicker(searched, search, actions)
}

/** The field [key] among the form's fields and its blocks' sub-fields. */
private fun RequestFormContent.Editing.row(key: RequestFieldKey): RequestFormFieldRow? = fields.asSequence()
    .flatMap { field -> sequenceOf(field) + field.blocks?.blocks.orEmpty().asSequence().flatMap { it.fields } }
    .firstOrNull { it.key == key }

private fun label(field: RequestFormFieldRow): String = if (field.required) "${field.label} *" else field.label

/** A field: a text field for text and numbers, a file field, a read-only one that opens its picker for the rest. */
@Composable
private fun Field(field: RequestFormFieldRow, actions: RequestFormActions, onPick: (RequestFormFieldRow) -> Unit) {
    val label = label(field)
    val errorText = field.error?.asString()
    val support = errorText ?: when (field.options) {
        RequestFormOptions.Loading -> text(RequestsStrings.requests_form_options_loading)
        RequestFormOptions.Failed -> text(RequestsStrings.requests_form_options_failed)
        is RequestFormOptions.Ready ->
            if (field.options.options.isEmpty() && !field.searchable) text(RequestsStrings.requests_form_options_empty) else null
        null -> null
    } ?: field.note
    val modifier = Modifier.fillMaxWidth().testTag(RequestFormTestTags.FIELD)
    when (field.input) {
        RequestFormInput.TEXT, RequestFormInput.NUMBER -> TextInput(field, label, support, modifier, actions.onText)
        RequestFormInput.FILE -> FileField(field, label, errorText ?: field.note, modifier, actions)
        else -> Box(modifier) {
            val pickable = field.pickable
            val spoken = listOfNotNull(label, field.shown ?: text(RequestsStrings.requests_form_pick), support)
                .joinToString(", ")
            OutlinedTextField(
                value = field.shown.orEmpty(),
                onValueChange = {},
                // The overlay below speaks for the field when it opens a picker.
                modifier = Modifier.fillMaxWidth().then(if (pickable) Modifier.clearAndSetSemantics {} else Modifier),
                readOnly = true,
                label = { Text(label) },
                placeholder = { Text(text(RequestsStrings.requests_form_pick)) },
                trailingIcon = if (field.readOnly) null else ({
                    Icon(
                        painterResource(
                            when {
                                field.input == RequestFormInput.DATE -> Res.drawable.ic_calendar_month
                                field.input == RequestFormInput.DATE_TIME -> Res.drawable.ic_schedule
                                field.searchable -> Res.drawable.ic_search
                                else -> Res.drawable.ic_arrow_drop_down
                            },
                        ),
                        contentDescription = null,
                    )
                }),
                supportingText = support?.let { { Text(it) } },
                isError = field.error != null,
                singleLine = false,
            )
            if (pickable) {
                Box(
                    Modifier.matchParentSize()
                        .clickable(role = Role.Button, onClickLabel = label, onClick = { onPick(field) })
                        .semantics {
                            contentDescription = spoken
                            if (errorText != null) error(errorText)
                        },
                )
            }
        }
    }
}

/**
 * A file field, outlined as the text fields are: its label, then the attach action, or the file's name with its size,
 * the upload's progress or why it failed, and the actions on it. [support] (an error or My ITMO's hint) stands under it.
 */
@Composable
private fun FileField(
    field: RequestFormFieldRow,
    label: String,
    support: String?,
    modifier: Modifier,
    actions: RequestFormActions,
) {
    val state = field.file ?: RequestFormFileState.Empty
    val error = field.error != null
    val attach: (RequestFilePick) -> Unit = { actions.onAttach(field.key, it) }
    Column(modifier.testTag(RequestFormTestTags.FILE)) {
        Surface(
            shape = OutlinedTextFieldDefaults.shape,
            color = Color.Transparent,
            border = BorderStroke(
                if (error) FIELD_ERROR_BORDER else FIELD_BORDER,
                if (error) ItmoTheme.colorScheme.error else ItmoTheme.colorScheme.outline,
            ),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = FIELD_PADDING, top = ItmoTheme.spacing.content, bottom = ItmoTheme.spacing.compact),
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
            ) {
                Text(
                    label,
                    Modifier.padding(end = FIELD_PADDING),
                    color = if (error) ItmoTheme.colorScheme.error else ItmoTheme.colorScheme.onSurfaceVariant,
                    style = ItmoTheme.typography.bodySmall,
                )
                when (state) {
                    RequestFormFileState.Empty -> AttachButton(text(RequestsStrings.requests_form_file_pick), field.readOnly, attach)
                    is RequestFormFileState.Uploading -> {
                        FileLine(state.name, listOfNotNull(state.size?.asString(), text(RequestsStrings.requests_form_file_uploading))) {
                            ItmoActivityIndicator(Modifier.padding(ItmoTheme.spacing.content))
                        }
                    }
                    is RequestFormFileState.Uploaded -> {
                        FileLine(state.name, listOf(state.size.asString())) {
                            if (!field.readOnly) {
                                RowIconButton(
                                    painterResource(Res.drawable.ic_close),
                                    text(RequestsStrings.requests_form_file_remove),
                                    { actions.onRemoveFile(field.key) },
                                )
                            }
                        }
                        AttachButton(text(RequestsStrings.requests_form_file_replace), field.readOnly, attach)
                    }
                    is RequestFormFileState.Failed -> {
                        FileLine(state.name, listOfNotNull(state.size?.asString()), problem = state.reason.asString()) {
                            RowIconButton(
                                painterResource(Res.drawable.ic_close),
                                text(RequestsStrings.requests_form_file_remove),
                                { actions.onRemoveFile(field.key) },
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.retry) {
                                TextButton(onClick = { actions.onRetryUpload(field.key) }) { Text(text(CoreStrings.common_retry)) }
                            }
                            AttachButton(text(RequestsStrings.requests_form_file_replace), field.readOnly, attach)
                        }
                    }
                }
            }
        }
        support?.let {
            Text(
                it,
                Modifier.padding(start = FIELD_PADDING, end = FIELD_PADDING, top = ItmoTheme.spacing.compact),
                color = if (error) ItmoTheme.colorScheme.error else ItmoTheme.colorScheme.onSurfaceVariant,
                style = ItmoTheme.typography.bodySmall,
            )
        }
    }
}

/** A picked file: its icon, its [name] (up to two lines) over [details], or over the [problem] of its upload. */
@Composable
private fun FileLine(
    name: String,
    details: List<String>,
    problem: String? = null,
    trailing: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
        ) {
            Icon(
                painterResource(Res.drawable.ic_attach_file),
                contentDescription = null,
                tint = if (problem != null) ItmoTheme.colorScheme.error else ItmoTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    color = ItmoTheme.colorScheme.onSurface,
                    style = ItmoTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (details.isNotEmpty()) {
                    Text(
                        details.joinToString(" · "),
                        color = ItmoTheme.colorScheme.onSurfaceVariant,
                        style = ItmoTheme.typography.bodyMedium,
                    )
                }
                problem?.let {
                    Text(
                        it,
                        Modifier.semantics { error(it) },
                        color = ItmoTheme.colorScheme.error,
                        style = ItmoTheme.typography.bodyMedium,
                    )
                }
            }
        }
        trailing()
    }
}

/** The attach action: a menu of the document picker and the photo picker. */
@Composable
private fun AttachButton(label: String, readOnly: Boolean, onPick: (RequestFilePick) -> Unit) {
    if (readOnly) return
    var menu by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { menu = true }, Modifier.testTag(RequestFormTestTags.ATTACH)) {
            Icon(painterResource(Res.drawable.ic_attach_file), contentDescription = null)
            Text(label, Modifier.padding(start = ItmoTheme.spacing.content))
        }
        ItmoMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            groups = listOf(
                ItmoMenuGroup(
                    listOf(
                        ItmoMenuItem(text(RequestsStrings.requests_form_file_document), { onPick(RequestFilePick.DOCUMENT) }),
                        ItmoMenuItem(text(RequestsStrings.requests_form_file_photo), { onPick(RequestFilePick.PHOTO) }),
                    ),
                ),
            ),
        )
    }
}

/**
 * A `multiple_field`: its label and hint, then its numbered blocks, each a card of its sub-fields with its own error
 * and remove action, then the add action. A field-level error that names no sub-field stands under the label.
 */
@Composable
private fun BlocksField(
    field: RequestFormFieldRow,
    blocks: RequestFormBlocks,
    actions: RequestFormActions,
    onPick: (RequestFormFieldRow) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = ItmoTheme.spacing.related).padding(top = ItmoTheme.spacing.content)) {
            Text(
                label(field),
                Modifier.semantics { heading() },
                color = ItmoTheme.colorScheme.onSurface,
                style = ItmoTheme.typography.titleMedium,
            )
            field.note?.let {
                Text(it, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodySmall)
            }
            field.error?.asString()?.let {
                Text(it, Modifier.semantics { error(it) }, color = ItmoTheme.colorScheme.error, style = ItmoTheme.typography.bodySmall)
            }
        }
        blocks.blocks.forEach { block ->
            key(block.id) {
                Surface(
                    Modifier.fillMaxWidth().testTag(RequestFormTestTags.BLOCK),
                    shape = ItmoTheme.shapes.medium,
                    color = ItmoTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(FIELD_BORDER, ItmoTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(
                            start = ItmoTheme.spacing.cardPadding,
                            end = ItmoTheme.spacing.cardPadding,
                            bottom = ItmoTheme.spacing.cardPadding,
                            top = ItmoTheme.spacing.compact,
                        ),
                        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = ItmoTheme.spacing.touchTarget), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                block.title,
                                Modifier.weight(1f).semantics { heading() },
                                color = ItmoTheme.colorScheme.onSurface,
                                style = ItmoTheme.typography.titleSmall,
                            )
                            block.remove?.let { remove ->
                                RowIconButton(
                                    painterResource(Res.drawable.ic_delete),
                                    remove.asString(),
                                    { actions.onRemoveBlock(field.id, block.id) },
                                )
                            }
                        }
                        block.error?.asString()?.let {
                            Text(it, Modifier.semantics { error(it) }, color = ItmoTheme.colorScheme.error, style = ItmoTheme.typography.bodyMedium)
                        }
                        block.fields.forEach { sub -> key(sub.key) { Field(sub, actions, onPick) } }
                    }
                }
            }
        }
        blocks.add?.let { add ->
            ProgressButton(
                add.asString(),
                { actions.onAddBlock(field.id) },
                Modifier.fillMaxWidth().testTag(RequestFormTestTags.ADD_BLOCK),
                style = ProgressButtonStyle.Outlined,
                icon = painterResource(Res.drawable.ic_add),
            )
        }
    }
}

/** A text or number field that takes no line breaks; text set from outside puts the cursor at its end. */
@Composable
private fun TextInput(
    field: RequestFormFieldRow,
    label: String,
    support: String?,
    modifier: Modifier,
    onText: (RequestFieldKey, String) -> Unit,
) {
    val text = field.text
    var edited by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    val shown = if (edited.text == text) edited else TextFieldValue(text, TextRange(text.length))
    OutlinedTextField(
        value = shown,
        onValueChange = { next ->
            val single = next.copy(text = next.text.replace(LINE_BREAK, " "))
            edited = single
            if (single.text != text) onText(field.key, single.text)
        },
        modifier = modifier,
        readOnly = field.readOnly,
        label = { Text(label) },
        supportingText = support?.let { { Text(it) } },
        isError = field.error != null,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (field.input == RequestFormInput.NUMBER) KeyboardType.Decimal else KeyboardType.Text,
        ),
        singleLine = false,
        maxLines = MAX_LINES,
    )
}

/** The dialog of [field]: options for a choice, a calendar for a date (then a clock for a date with a time). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Picker(
    field: RequestFormFieldRow,
    today: RequestFormMoment,
    onDismiss: () -> Unit,
    onDay: (RequestFormMoment) -> Unit,
    actions: RequestFormActions,
) {
    when (field.input) {
        RequestFormInput.CHOICE -> {
            val options = (field.options as? RequestFormOptions.Ready)?.options ?: return onDismiss()
            if (field.multiple) {
                MultiChoiceDialog(
                    title = field.label,
                    options = options.map { it.text },
                    selected = options.indices.filter { options[it].selected }.toSet(),
                    confirmLabel = text(RequestsStrings.requests_form_done),
                    dismissLabel = text(CoreStrings.common_cancel),
                    onConfirm = { picked ->
                        onDismiss()
                        actions.onChoices(field.key, picked.map { options[it].id })
                    },
                    onDismiss = onDismiss,
                )
            } else {
                ChoiceDialog(
                    title = field.label,
                    options = options.map { it.text },
                    selectedIndex = options.indexOfFirst { it.selected }.takeIf { it >= 0 } ?: -1,
                    onSelect = { index ->
                        onDismiss()
                        actions.onChoices(field.key, listOf(options[index].id))
                    },
                    onDismiss = onDismiss,
                    dismissLabel = text(CoreStrings.common_cancel),
                )
            }
        }
        RequestFormInput.DATE, RequestFormInput.DATE_TIME -> {
            val start = field.moment ?: today
            // The picker counts UTC midnights in milliseconds.
            val picker = rememberDatePickerState(
                initialSelectedDateMillis = LocalDate(start.year, start.month, start.day).toEpochDays() * MILLIS_PER_DAY,
            )
            DatePickerDialog(
                onDismissRequest = onDismiss,
                confirmButton = {
                    TextButton(
                        onClick = {
                            val millis = picker.selectedDateMillis
                            if (millis == null) {
                                onDismiss()
                            } else {
                                val day = LocalDate.fromEpochDays(millis / MILLIS_PER_DAY)
                                onDay(RequestFormMoment(day.year, day.month.ordinal + 1, day.day))
                            }
                        },
                    ) { Text(text(RequestsStrings.requests_form_done)) }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text(text(CoreStrings.common_cancel)) } },
            ) {
                DatePicker(picker)
            }
        }
        RequestFormInput.TEXT, RequestFormInput.NUMBER, RequestFormInput.FILE, RequestFormInput.BLOCKS -> onDismiss()
    }
}

/**
 * The picker of a searchable dictionary: My ITMO is searched as one types, the results replacing the list; a blank
 * query shows the first answer, or asks to start typing when that is empty.
 */
@Composable
internal fun SearchPicker(
    field: RequestFormFieldRow,
    search: RequestFormSearch,
    actions: RequestFormActions,
    inWindow: Boolean = true,
) {
    val content = when (val results = search.results) {
        RequestFormOptions.Loading -> SearchChoiceContent.Loading
        RequestFormOptions.Failed -> SearchChoiceContent.Message(
            text(RequestsStrings.requests_form_options_failed),
            onClick = { actions.onSearch(search.key, search.query) },
        )
        is RequestFormOptions.Ready -> SearchChoiceContent.Items(
            results.options.map { SearchChoiceItem(it.id, it.text, it.selected) },
            emptyText = text(
                if (search.query.isBlank()) RequestsStrings.requests_form_search_start else RequestsStrings.requests_form_search_empty,
            ),
        )
    }
    val onQuery: (String) -> Unit = { actions.onSearch(search.key, it) }
    val onSelect: (String) -> Unit = { id ->
        actions.onChoices(search.key, listOf(id))
        actions.onEndSearch()
    }
    val onConfirm: (List<String>) -> Unit = { ids ->
        actions.onChoices(search.key, ids)
        actions.onEndSearch()
    }
    val hint = text(RequestsStrings.requests_form_search_hint)
    val clear = text(RequestsStrings.requests_form_search_clear)
    val done = text(RequestsStrings.requests_form_done)
    val cancel = text(CoreStrings.common_cancel)
    val chosen = search.selected.toSet()
    if (inWindow) {
        SearchChoiceDialog(
            field.label, search.query, onQuery, hint, clear, content, field.multiple, chosen, done, cancel,
            onSelect, onConfirm, actions.onEndSearch,
        )
    } else {
        SearchChoiceDialogSurface(
            field.label, search.query, onQuery, hint, clear, content, field.multiple, chosen, done, cancel,
            onSelect, onConfirm, actions.onEndSearch,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: RequestFormMoment, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    val picker = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    TimePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(picker.hour, picker.minute) }) { Text(text(RequestsStrings.requests_form_done)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(text(CoreStrings.common_cancel)) } },
        title = {},
    ) {
        TimePicker(picker)
    }
}

@Composable
private fun Confirming(content: RequestFormContent.Confirming, actions: RequestFormActions) {
    Header(content.header)
    SectionHeader(text(RequestsStrings.requests_confirm_title))
    ListGroup {
        content.rows.forEach { row -> item { ConfirmRow(row) } }
    }
    content.banner?.let { Banner(it.asString()) }
    ButtonRow(Modifier.fillMaxWidth()) {
        ProgressButton(
            text(RequestsStrings.requests_confirm_edit),
            actions.onEdit,
            Modifier.testTag(RequestFormTestTags.EDIT),
            style = ProgressButtonStyle.Outlined,
            enabled = !content.sending,
        )
        ProgressButton(
            text(RequestsStrings.requests_confirm_send),
            actions.onSend,
            Modifier.testTag(RequestFormTestTags.SEND),
            inProgress = content.sending,
        )
    }
}

@Composable
private fun ConfirmRow(row: RequestConfirmRow) {
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(RequestFormTestTags.CONFIRM_ROW)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = ItmoTheme.spacing.cardPadding, vertical = ItmoTheme.spacing.content),
    ) {
        Text(row.label, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
        Text(
            row.value.asString(),
            color = if (row.quiet) ItmoTheme.colorScheme.onSurfaceVariant else ItmoTheme.colorScheme.onSurface,
            style = ItmoTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun Done(content: RequestFormContent.Done, actions: RequestFormActions) {
    when (val result = content.result) {
        is RequestFormResult.Filed -> ContentState(
            text(RequestsStrings.requests_done_title),
            icon = painterResource(Res.drawable.ic_check_circle),
            description = listOf(
                content.name,
                text(if (result.afterLostAnswer) RequestsStrings.requests_done_lost_text else RequestsStrings.requests_done_text),
            ).filter { it.isNotEmpty() }.joinToString("\n\n"),
            action = ContentStateAction(text(RequestsStrings.requests_done_to_list), actions.onDone, ContentStateActionStyle.Filled),
        )
        RequestFormResult.NotInList -> {
            ContentState(
                text(RequestsStrings.requests_missing_title),
                icon = painterResource(Res.drawable.ic_info),
                description = text(RequestsStrings.requests_missing_text),
            )
            ButtonRow(Modifier.fillMaxWidth()) {
                ProgressButton(
                    text(RequestsStrings.requests_check_again),
                    actions.onRecheck,
                    style = ProgressButtonStyle.Outlined,
                    inProgress = content.checking,
                )
                ProgressButton(
                    text(RequestsStrings.requests_missing_back),
                    actions.onReturnToRequest,
                    style = ProgressButtonStyle.Tonal,
                    enabled = !content.checking,
                )
            }
        }
        is RequestFormResult.Unknown -> {
            ContentState(
                text(RequestsStrings.requests_unknown_title),
                icon = painterResource(Res.drawable.ic_error),
                description = text(RequestsStrings.requests_unknown_text) + "\n\n" + result.error.asString(),
            )
            ButtonRow(Modifier.fillMaxWidth()) {
                ProgressButton(
                    text(RequestsStrings.requests_done_to_list),
                    actions.onDone,
                    style = ProgressButtonStyle.Outlined,
                    enabled = !content.checking,
                )
                ProgressButton(
                    text(RequestsStrings.requests_check_again),
                    actions.onRecheck,
                    style = ProgressButtonStyle.Tonal,
                    inProgress = content.checking,
                )
            }
        }
    }
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()

private val LINE_BREAK = Regex("[\r\n]")
private const val MAX_LINES = 4
private const val MILLIS_PER_DAY = 86_400_000L
private const val ANY_TYPE = "*/*"
private val FIELD_PADDING = 16.dp
private val FIELD_BORDER = 1.dp
private val FIELD_ERROR_BORDER = 2.dp

/** A field key as one saveable string, for which picker is open across a rotation. */
private fun encodeKey(key: RequestFieldKey): String = "${key.fieldId}:${key.blockId}:${key.sub}"

private fun decodeKey(text: String): RequestFieldKey? {
    val parts = text.split(':').mapNotNull { it.toLongOrNull() }
    return if (parts.size == 3) RequestFieldKey(parts[0], parts[1], parts[2].toInt()) else null
}
