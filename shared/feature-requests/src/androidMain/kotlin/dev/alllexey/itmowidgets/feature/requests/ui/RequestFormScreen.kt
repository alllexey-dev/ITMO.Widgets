package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.buttons.ButtonRow
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ChoiceDialog
import dev.alllexey.itmowidgets.designsystem.components.dialogs.MultiChoiceDialog
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateActionStyle
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestConfirmRow
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormBanner
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormFieldRow
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormHeader
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormInput
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormMoment
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormOptions
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormResult
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormUiState
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormViewModel
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_arrow_drop_down
import dev.alllexey.itmowidgets.shared.designsystem.ic_calendar_month
import dev.alllexey.itmowidgets.shared.designsystem.ic_check_circle
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_info
import dev.alllexey.itmowidgets.shared.designsystem.ic_open_in_new
import dev.alllexey.itmowidgets.shared.designsystem.ic_schedule
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource

/** What the form asks of its route. */
data class RequestFormActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onText: (Long, String) -> Unit = { _, _ -> },
    val onDate: (Long, RequestFormMoment) -> Unit = { _, _ -> },
    val onDateTime: (Long, RequestFormMoment) -> Unit = { _, _ -> },
    val onSelect: (Long, String) -> Unit = { _, _ -> },
    val onChoices: (Long, List<String>) -> Unit = { _, _ -> },
    val onRetryOptions: (Long) -> Unit = {},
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
    const val NEXT = "request_form_next"
    const val EDIT = "request_form_edit"
    const val SEND = "request_form_send"
    const val BANNER = "request_form_banner"
    const val CONFIRM_ROW = "request_form_confirm_row"
}

/**
 * The form of the route's [templateId] over its view model. Back on the confirmation returns to the form, and does
 * nothing while the request is on its way; elsewhere it leaves.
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
    LaunchedEffect(viewModel, templateId) { viewModel.start(templateId) }
    BackHandler(enabled = state.content is RequestFormContent.Confirming) { viewModel.back() }
    val actions = remember(viewModel) {
        RequestFormActions(
            onBack = { if (!viewModel.back()) onBack() },
            onRetry = viewModel::retry,
            onText = viewModel::setText,
            onDate = { id, at -> viewModel.setDate(id, at.year, at.month, at.day) },
            onDateTime = { id, at -> viewModel.setDateTime(id, at.year, at.month, at.day, at.hour, at.minute) },
            onSelect = viewModel::select,
            onChoices = viewModel::setChoices,
            onRetryOptions = viewModel::retryOptions,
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
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
            ) {
                when (val content = state.content) {
                    RequestFormContent.Loading -> ContentStateLoading()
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
    var picking by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickingTime by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickedDay by remember { mutableStateOf<RequestFormMoment?>(null) }
    Header(content.header)
    content.banner?.let { banner: RequestFormBanner ->
        Banner(banner.text.asString(), if (banner.retry) actions.onRetrySync else null)
    }
    content.fields.forEach { field ->
        Field(field, actions.onText) {
            val options = field.options
            if (options is RequestFormOptions.Failed) actions.onRetryOptions(field.id) else picking = field.id
        }
    }
    ProgressButton(
        text(RequestsStrings.requests_form_next),
        actions.onNext,
        Modifier.fillMaxWidth().testTag(RequestFormTestTags.NEXT),
        inProgress = content.busy,
    )
    val field = content.fields.firstOrNull { it.id == picking }
    if (field != null) {
        Picker(
            field,
            content.today,
            onDismiss = { picking = null },
            onDay = { day ->
                picking = null
                if (field.input == RequestFormInput.DATE_TIME) {
                    pickedDay = day
                    pickingTime = field.id
                } else {
                    actions.onDate(field.id, day)
                }
            },
            actions = actions,
        )
    }
    val timed = content.fields.firstOrNull { it.id == pickingTime }
    val day = pickedDay
    if (timed != null && day != null) {
        TimeDialog(
            initial = timed.moment ?: day,
            onDismiss = { pickingTime = null },
            onPick = { hour, minute ->
                pickingTime = null
                actions.onDateTime(timed.id, day.copy(hour = hour, minute = minute))
            },
        )
    }
}

/** A field: a text field for text and numbers, a read-only one that opens its picker for the rest. */
@Composable
private fun Field(field: RequestFormFieldRow, onText: (Long, String) -> Unit, onPick: () -> Unit) {
    val label = if (field.required) "${field.label} *" else field.label
    val errorText = field.error?.asString()
    val support = errorText ?: when (field.options) {
        RequestFormOptions.Loading -> text(RequestsStrings.requests_form_options_loading)
        RequestFormOptions.Failed -> text(RequestsStrings.requests_form_options_failed)
        is RequestFormOptions.Ready -> if (field.options.options.isEmpty()) text(RequestsStrings.requests_form_options_empty) else null
        null -> null
    } ?: field.note
    val modifier = Modifier.fillMaxWidth().testTag(RequestFormTestTags.FIELD)
    when (field.input) {
        RequestFormInput.TEXT, RequestFormInput.NUMBER -> TextInput(field, label, support, modifier, onText)
        else -> Box(modifier) {
            val pickable = !field.readOnly && field.options != RequestFormOptions.Loading &&
                (field.options as? RequestFormOptions.Ready)?.options?.isEmpty() != true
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
                            when (field.input) {
                                RequestFormInput.DATE -> Res.drawable.ic_calendar_month
                                RequestFormInput.DATE_TIME -> Res.drawable.ic_schedule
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
                        .clickable(role = Role.Button, onClickLabel = label, onClick = onPick)
                        .semantics {
                            contentDescription = spoken
                            if (errorText != null) error(errorText)
                        },
                )
            }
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
    onText: (Long, String) -> Unit,
) {
    val text = field.text
    var edited by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    val shown = if (edited.text == text) edited else TextFieldValue(text, TextRange(text.length))
    OutlinedTextField(
        value = shown,
        onValueChange = { next ->
            val single = next.copy(text = next.text.replace(LINE_BREAK, " "))
            edited = single
            if (single.text != text) onText(field.id, single.text)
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
                        actions.onChoices(field.id, picked.map { options[it].id })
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
                        actions.onSelect(field.id, options[index].id)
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
        RequestFormInput.TEXT, RequestFormInput.NUMBER -> onDismiss()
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
