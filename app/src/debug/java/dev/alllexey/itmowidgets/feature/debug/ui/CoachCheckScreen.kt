package dev.alllexey.itmowidgets.feature.debug.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.kit.IconTile
import dev.alllexey.itmowidgets.designsystem.kit.ItmoCard
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.debug.domain.BookingVerdict
import dev.alllexey.itmowidgets.feature.debug.presentation.CoachCheckState
import dev.alllexey.itmowidgets.feature.debug.presentation.CoachCheckViewModel
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_calendar_month
import dev.alllexey.itmowidgets.shared.designsystem.ic_chevron_right
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_event_available
import dev.alllexey.itmowidgets.shared.designsystem.ic_info
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun CoachCheckScreen(viewModel: CoachCheckViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val close = {
        viewModel.reset()
        onBack()
    }
    BackHandler(onBack = close)
    LifecycleStartEffect(viewModel) {
        onStopOrDispose {
            if (viewModel.uiState.value.checking) viewModel.reset()
        }
    }
    CoachCheckContent(state, viewModel::day, viewModel::coach, viewModel::confirm, viewModel::reset, close)
}

@Composable
private fun CoachCheckContent(
    state: CoachCheckState,
    onDay: (LocalDate) -> Unit,
    onCoach: (String) -> Unit,
    onConfirm: () -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
) {
    val date = state.day.format(DateTexts.LOCALIZED_LONG_DATE)
    ItmoDetailScreen(
        title = stringResource(R.string.coach_check_title),
        onBack = onBack,
        backLabel = stringResource(R.string.settings_back),
    ) { padding ->
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(padding)
                .padding(horizontal = ItmoTheme.spacing.screenMargin, vertical = ItmoTheme.spacing.group),
            verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.group),
        ) {
            if (state.editable) {
                CoachCheckForm(state, date, onDay, onCoach, onConfirm)
            } else {
                CoachCheckResult(state, date, onReset)
            }
        }
    }
}

@Composable
private fun CoachCheckForm(
    state: CoachCheckState,
    date: String,
    onDay: (LocalDate) -> Unit,
    onCoach: (String) -> Unit,
    onConfirm: () -> Unit,
) {
    var picker by remember { mutableStateOf(false) }
    Text(stringResource(R.string.coach_check_intro), style = ItmoTheme.typography.bodyLarge)
    ItmoCard(onClick = { picker = true }, onClickLabel = stringResource(R.string.coach_check_change)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
        ) {
            IconTile(painterResource(Res.drawable.ic_calendar_month), Tone.Primary)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.coach_check_day),
                    style = ItmoTheme.typography.bodyMedium,
                    color = ItmoTheme.colorScheme.onSurfaceVariant,
                )
                Text(date, style = ItmoTheme.typography.titleMedium)
            }
            Icon(painterResource(Res.drawable.ic_chevron_right), contentDescription = null)
        }
    }
    OutlinedTextField(
        value = state.coach,
        onValueChange = onCoach,
        label = { Text(stringResource(R.string.coach_check_coach)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Column(
        Modifier.padding(top = ItmoTheme.spacing.content),
        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
    ) {
        Text(stringResource(R.string.coach_check_access), style = ItmoTheme.typography.titleMedium)
        Text(stringResource(R.string.coach_check_disclosure), style = ItmoTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.coach_check_limit),
            style = ItmoTheme.typography.bodyMedium,
            color = ItmoTheme.colorScheme.onSurfaceVariant,
        )
    }
    ProgressButton(
        label = stringResource(R.string.coach_check_submit),
        onClick = onConfirm,
        enabled = state.canCheck,
        modifier = Modifier.fillMaxWidth(),
    )
    if (picker) {
        PastDayPicker(state.day, state.today, onDay) { picker = false }
    }
}

@Composable
private fun CoachCheckResult(state: CoachCheckState, date: String, onReset: () -> Unit) {
    val verdict = state.verdict
    val title = when (verdict) {
        BookingVerdict.Confirmed -> R.string.coach_check_confirmed
        BookingVerdict.Unconfirmed -> R.string.coach_check_no_match
        BookingVerdict.TimedOut, BookingVerdict.Failed -> R.string.coach_check_failed
        null -> R.string.coach_check_running
    }
    ItmoCard(hero = true, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        when (verdict) {
            BookingVerdict.Confirmed -> IconTile(painterResource(Res.drawable.ic_event_available), Tone.Success)
            BookingVerdict.Unconfirmed -> IconTile(painterResource(Res.drawable.ic_info), Tone.Neutral)
            BookingVerdict.TimedOut, BookingVerdict.Failed -> IconTile(painterResource(Res.drawable.ic_error), Tone.Warning)
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Text(stringResource(title), style = ItmoTheme.typography.headlineSmall)
        Text(date, style = ItmoTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.coach_check_details, state.coach),
            color = ItmoTheme.colorScheme.onSurfaceVariant,
            style = ItmoTheme.typography.bodyMedium,
        )
    }
    if (verdict != null) {
        val note = when (verdict) {
            BookingVerdict.Confirmed -> R.string.coach_check_confirmed_note
            BookingVerdict.Unconfirmed -> R.string.coach_check_no_match_note
            BookingVerdict.TimedOut -> R.string.coach_check_timeout_note
            BookingVerdict.Failed -> R.string.coach_check_failed_note
        }
        Text(stringResource(note), style = ItmoTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.coach_check_elapsed, state.elapsedMillis),
            color = ItmoTheme.colorScheme.onSurfaceVariant,
            style = ItmoTheme.typography.bodyMedium,
        )
    }
    ProgressButton(
        stringResource(if (state.checking) android.R.string.cancel else R.string.coach_check_reset),
        onClick = onReset,
        style = ProgressButtonStyle.Tonal,
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDayPicker(initial: LocalDate, today: LocalDate, onDay: (LocalDate) -> Unit, close: () -> Unit) {
    val days = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis < today.toEpochDays() * DAY_MILLIS
            override fun isSelectableYear(year: Int) = year <= today.year
        }
    }
    val picker = rememberDatePickerState(initialSelectedDateMillis = initial.toEpochDays() * DAY_MILLIS, selectableDates = days)
    val chosen = picker.selectedDateMillis?.takeIf(days::isSelectableDate)
    DatePickerDialog(
        onDismissRequest = close,
        confirmButton = {
            TextButton(
                enabled = chosen != null,
                onClick = {
                    if (chosen != null) onDay(LocalDate.fromEpochDays(chosen / DAY_MILLIS))
                    close()
                },
            ) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(android.R.string.cancel)) } },
    ) { DatePicker(picker) }
}

private const val DAY_MILLIS = 86_400_000L

@Preview(name = "consent")
@Composable
private fun CoachCheckForm() = ItmoPreview {
    CoachCheckContent(CoachCheckState(LocalDate(2026, 10, 5), coach = "200002"), {}, {}, {}, {}, {})
}

@Preview(name = "booking")
@Composable
private fun CoachCheckResult() = ItmoPreview {
    CoachCheckContent(
        CoachCheckState(LocalDate(2026, 10, 5), coach = "200002", verdict = BookingVerdict.Confirmed, elapsedMillis = 1161),
        {}, {}, {}, {}, {},
    )
}
