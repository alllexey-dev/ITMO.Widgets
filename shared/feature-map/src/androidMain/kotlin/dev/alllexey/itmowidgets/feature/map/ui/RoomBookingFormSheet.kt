package dev.alllexey.itmowidgets.feature.map.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ConfirmDialog
import dev.alllexey.itmowidgets.designsystem.components.dialogs.SearchChoiceContent
import dev.alllexey.itmowidgets.designsystem.components.dialogs.SearchChoiceDialog
import dev.alllexey.itmowidgets.designsystem.components.dialogs.SearchChoiceItem
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenu
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuGroup
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuItem
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetClose
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetScaffold
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.kit.ChipSpec
import dev.alllexey.itmowidgets.designsystem.kit.FilterChips
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.map.presentation.BookingCoBookers
import dev.alllexey.itmowidgets.feature.map.presentation.FormOutcome
import dev.alllexey.itmowidgets.feature.map.presentation.RoomBookingFormContent
import dev.alllexey.itmowidgets.feature.map.presentation.RoomBookingFormUiState
import dev.alllexey.itmowidgets.feature.map.presentation.TimeChoice
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.common_back
import dev.alllexey.itmowidgets.shared.compose.strings.common_cancel
import dev.alllexey.itmowidgets.shared.compose.strings.common_close
import dev.alllexey.itmowidgets.shared.compose.strings.common_retry
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_back
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_check
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_co_bookers
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_co_bookers_choose
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_co_bookers_clear
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_co_bookers_empty
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_co_bookers_failed
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_co_bookers_search
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_confirm_title
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_day
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_discard
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_discard_title
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_end
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_finish
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_name
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_next
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_participants
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_phone
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_phone_hint
import dev.alllexey.itmowidgets.shared.compose.strings.map_book_start
import dev.alllexey.itmowidgets.shared.compose.strings.map_booking_book
import dev.alllexey.itmowidgets.shared.compose.strings.map_search_empty
import dev.alllexey.itmowidgets.shared.designsystem.ic_expand_more
import dev.alllexey.itmowidgets.shared.designsystem.ic_search
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import dev.alllexey.itmowidgets.shared.designsystem.Res as KitRes

/** What the booking form asks of its host: the edits and steps go to `RoomBookingFormViewModel`. */
@Immutable
class RoomBookingFormActions(
    val onRetry: () -> Unit = {},
    val onRetryDay: () -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onStart: (LocalTime) -> Unit = {},
    val onEnd: (LocalTime) -> Unit = {},
    val onName: (String) -> Unit = {},
    val onParticipants: (String) -> Unit = {},
    val onLoadCoBookers: () -> Unit = {},
    val onCoBookers: (List<String>) -> Unit = {},
    val onPhone: (String) -> Unit = {},
    val onNext: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onSend: () -> Unit = {},
    val onCheck: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onKeepEditing: () -> Unit = {},
)

/** Tags of the form's parts for host tests. */
object RoomBookingFormTestTags {
    const val NAME = "map.book.name"
    const val PARTICIPANTS = "map.book.participants"
    const val CO_BOOKERS = "map.book.coBookers"
    const val PHONE = "map.book.phone"
    const val NEXT = "map.book.next"
    const val SEND = "map.book.send"
}

/**
 * The booking form of a room (docs/features/map.md "Booking") in the shell's form sheet: the title `Бронь 1419` over
 * the floor and building with the close button; then the step: the form (the bookable days, the picked day's strip,
 * the start and the end from half-hour menus, the name, the participants and the phone, each with its error) with
 * `Далее`; the check of what will be sent with `Забронировать`; how it ended. While [discarding], `Не отправлять
 * бронь?` stands over the sheet. The host owns the container (no handle, no drag, no tap outside).
 */
@Composable
fun RoomBookingFormSheet(
    state: RoomBookingFormUiState,
    actions: RoomBookingFormActions,
    modifier: Modifier = Modifier,
    discarding: Boolean = false,
) {
    val content = state.content
    SheetScaffold(
        title = if (content is RoomBookingFormContent.Confirm) stringResource(Res.string.map_book_confirm_title) else state.title.asString(),
        modifier = modifier,
        subtitle = state.place.asString(),
        handle = false,
        close = SheetClose(stringResource(Res.string.common_close), actions.onClose),
        footer = { Footer(content, actions) },
    ) {
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = ItmoTheme.spacing.related),
            verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
        ) {
            when (content) {
                RoomBookingFormContent.Loading -> ContentStateLoading(Modifier.fillMaxWidth().heightIn(min = 160.dp))
                is RoomBookingFormContent.Failed -> Message(content.text.asString())
                is RoomBookingFormContent.Unavailable -> Message(content.text.asString())
                is RoomBookingFormContent.Edit -> Edit(content, actions)
                is RoomBookingFormContent.Confirm -> Confirm(content)
                is RoomBookingFormContent.Result -> Result(content)
            }
        }
    }
    if (discarding) {
        ConfirmDialog(
            title = stringResource(Res.string.map_book_discard_title),
            confirmLabel = stringResource(Res.string.map_book_discard),
            dismissLabel = stringResource(Res.string.common_cancel),
            onConfirm = actions.onDiscard,
            onDismiss = actions.onKeepEditing,
            danger = true,
        )
    }
}

@Composable
private fun ColumnScope.Edit(form: RoomBookingFormContent.Edit, actions: RoomBookingFormActions) {
    val spacing = ItmoTheme.spacing
    val colors = ItmoTheme.colorScheme
    val margin = Modifier.padding(horizontal = spacing.group)
    Text(stringResource(Res.string.map_book_day), margin, color = colors.primary, style = ItmoTheme.typography.labelLarge)
    FilterChips(
        chips = form.days.map { ChipSpec(it.label.asString(), it.selected) },
        onClick = { index -> actions.onDate(form.days[index].date) },
        modifier = margin,
    )
    BookingDay(form.day, actions.onRetryDay)
    Row(margin, horizontalArrangement = Arrangement.spacedBy(spacing.compact)) {
        TimeField(stringResource(Res.string.map_book_start), form.start, form.starts, actions.onStart, Modifier.weight(1f))
        TimeField(stringResource(Res.string.map_book_end), form.end, form.ends, actions.onEnd, Modifier.weight(1f))
    }
    form.timeError?.let { Text(it.asString(), margin, color = colors.error, style = ItmoTheme.typography.bodyMedium) }
    OutlinedTextField(
        value = form.name,
        onValueChange = actions.onName,
        modifier = margin.fillMaxWidth().testTag(RoomBookingFormTestTags.NAME),
        label = { Text(stringResource(Res.string.map_book_name)) },
        isError = form.nameError != null,
        supportingText = form.nameError?.let { { Text(it.asString()) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
    )
    OutlinedTextField(
        value = form.participants,
        onValueChange = actions.onParticipants,
        modifier = margin.fillMaxWidth().testTag(RoomBookingFormTestTags.PARTICIPANTS),
        label = { Text(stringResource(Res.string.map_book_participants)) },
        isError = form.participantsError != null,
        supportingText = { Text((form.participantsError ?: form.participantsHint).asString()) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
    )
    form.coBookers?.let { CoBookersField(it, actions, margin) }
    form.coBookersNotice?.let {
        Text(it.asString(), margin, color = colors.error, style = ItmoTheme.typography.bodyMedium)
    }
    OutlinedTextField(
        value = form.phone,
        onValueChange = actions.onPhone,
        modifier = margin.fillMaxWidth().testTag(RoomBookingFormTestTags.PHONE),
        label = { Text(stringResource(Res.string.map_book_phone)) },
        placeholder = { Text(stringResource(Res.string.map_book_phone_hint)) },
        isError = form.phoneError != null,
        supportingText = form.phoneError?.let { { Text(it.asString()) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
    )
    Text(form.approval.asString(), margin, color = colors.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
}

@Composable
private fun CoBookersField(field: BookingCoBookers, actions: RoomBookingFormActions, modifier: Modifier) {
    val title = stringResource(Res.string.map_book_co_bookers)
    val shown = field.summary?.asString() ?: stringResource(Res.string.map_book_co_bookers_choose)
    val focus = LocalFocusManager.current
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = shown,
            onValueChange = {},
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            readOnly = true,
            label = { Text(title) },
            trailingIcon = { Icon(painterResource(KitRes.drawable.ic_search), null) },
            textStyle = ItmoTheme.typography.bodyLarge.copy(
                color = if (field.selected.isEmpty()) ItmoTheme.colorScheme.primary else ItmoTheme.colorScheme.onSurface,
            ),
        )
        Box(
            Modifier.matchParentSize().clip(ItmoTheme.shapes.extraSmall)
                .testTag(RoomBookingFormTestTags.CO_BOOKERS)
                .semantics { contentDescription = "$title: $shown" }
                .clickable(role = Role.Button) {
                    focus.clearFocus()
                    open = true
                    actions.onLoadCoBookers()
                },
        )
    }
    if (!open) return
    var query by remember { mutableStateOf("") }
    val selected = field.selectedKeys.toSet()
    val content = when {
        field.loading -> SearchChoiceContent.Loading
        field.failed -> SearchChoiceContent.Message(stringResource(Res.string.map_book_co_bookers_failed), actions.onLoadCoBookers)
        else -> SearchChoiceContent.Items(
            field.search(query).map { SearchChoiceItem(it.key, it.label.asString(), it.key in selected) },
            stringResource(if (field.choices.isEmpty()) Res.string.map_book_co_bookers_empty else Res.string.map_search_empty),
        )
    }
    SearchChoiceDialog(
        title = title,
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(Res.string.map_book_co_bookers_search),
        clearLabel = stringResource(Res.string.map_book_co_bookers_clear),
        content = content,
        multiple = true,
        initialSelected = selected,
        confirmLabel = stringResource(Res.string.map_book_finish),
        dismissLabel = stringResource(Res.string.common_cancel),
        onSelect = {},
        onConfirm = { actions.onCoBookers(it); open = false },
        onDismiss = { open = false },
        saveSelection = false,
    )
}

/** A time picked from the day's half hours; a busy or past one, or an end before the start, cannot be picked. */
@Composable
private fun TimeField(label: String, value: LocalTime?, choices: List<TimeChoice>, onPick: (LocalTime) -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val shown = choices.firstOrNull { it.time == value }?.label.orEmpty()
    Box(modifier) {
        OutlinedTextField(
            value = shown,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(painterResource(KitRes.drawable.ic_expand_more), null) },
            singleLine = true,
            // The layer over it is what TalkBack reads and taps.
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
        )
        // The read-only field takes no taps of its own: a transparent layer over it opens the menu.
        Box(
            Modifier.matchParentSize().clip(ItmoTheme.shapes.extraSmall)
                .semantics { contentDescription = if (shown.isEmpty()) label else "$label: $shown" }
                .clickable(role = Role.DropdownList) { open = true },
        )
        ItmoMenu(
            expanded = open,
            onDismissRequest = { open = false },
            groups = listOf(
                ItmoMenuGroup(choices.map { ItmoMenuItem(it.label, { onPick(it.time) }, enabled = it.enabled, selected = it.time == value) }),
            ),
            modifier = Modifier.heightIn(max = 320.dp),
        )
    }
}

@Composable
private fun ColumnScope.Confirm(confirm: RoomBookingFormContent.Confirm) {
    val spacing = ItmoTheme.spacing
    val colors = ItmoTheme.colorScheme
    confirm.rows.forEach { row ->
        Column(Modifier.padding(horizontal = spacing.group).semantics(mergeDescendants = true) {}) {
            Text(row.label.asString(), color = colors.onSurfaceVariant, style = ItmoTheme.typography.labelLarge)
            Text(row.value.asString(), style = ItmoTheme.typography.bodyLarge)
        }
    }
    Text(confirm.approval.asString(), Modifier.padding(horizontal = spacing.group), color = colors.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
}

@Composable
private fun ColumnScope.Result(result: RoomBookingFormContent.Result) {
    val margin = Modifier.padding(horizontal = ItmoTheme.spacing.group)
    Text(
        result.title.asString(),
        margin,
        color = if (result.outcome == FormOutcome.BOOKED) ItmoTheme.colorScheme.primary else ItmoTheme.colorScheme.error,
        style = ItmoTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Text(result.text.asString(), margin, style = ItmoTheme.typography.bodyLarge)
}

@Composable
private fun Message(text: String) {
    Text(text, Modifier.padding(horizontal = ItmoTheme.spacing.group), style = ItmoTheme.typography.bodyLarge)
}

/** The step's buttons under the scrolling form, so the keyboard never hides them. */
@Composable
private fun ColumnScope.Footer(content: RoomBookingFormContent, actions: RoomBookingFormActions) {
    val spacing = ItmoTheme.spacing
    val wide = Modifier.padding(horizontal = spacing.screenMargin).fillMaxWidth()
    Column(Modifier.padding(top = spacing.group), verticalArrangement = Arrangement.spacedBy(spacing.compact)) {
        when (content) {
            RoomBookingFormContent.Loading, is RoomBookingFormContent.Unavailable -> Unit
            is RoomBookingFormContent.Failed ->
                ProgressButton(stringResource(Res.string.common_retry), actions.onRetry, wide, style = ProgressButtonStyle.Tonal)
            is RoomBookingFormContent.Edit ->
                ProgressButton(stringResource(Res.string.map_book_next), actions.onNext, wide.testTag(RoomBookingFormTestTags.NEXT), enabled = content.canContinue)
            is RoomBookingFormContent.Confirm -> {
                ProgressButton(stringResource(Res.string.map_booking_book), actions.onSend, wide.testTag(RoomBookingFormTestTags.SEND), inProgress = content.sending)
                TextButton(actions.onBack, wide, enabled = !content.sending) { Text(stringResource(Res.string.common_back)) }
            }
            is RoomBookingFormContent.Result -> when (content.outcome) {
                FormOutcome.BOOKED -> ProgressButton(stringResource(Res.string.map_book_finish), actions.onClose, wide)
                FormOutcome.REFUSED, FormOutcome.FAILED -> {
                    ProgressButton(stringResource(Res.string.map_book_back), actions.onBack, wide, style = ProgressButtonStyle.Tonal)
                    TextButton(actions.onClose, wide) { Text(stringResource(Res.string.common_close)) }
                }
                FormOutcome.UNCONFIRMED -> {
                    ProgressButton(stringResource(Res.string.map_book_check), actions.onCheck, wide, inProgress = content.checking)
                    TextButton(actions.onClose, wide, enabled = !content.checking) { Text(stringResource(Res.string.common_close)) }
                }
            }
        }
    }
}
