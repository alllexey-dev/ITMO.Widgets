package dev.alllexey.itmowidgets.feature.booking.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.booking.RoomBookingTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ConfirmDialog
import dev.alllexey.itmowidgets.designsystem.components.state.AppRefreshBox
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.Skeleton
import dev.alllexey.itmowidgets.designsystem.components.state.SkeletonStyle
import dev.alllexey.itmowidgets.designsystem.kit.ExpandableGroup
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupNote
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.kit.StaleContent
import dev.alllexey.itmowidgets.designsystem.kit.StatusPill
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.booking.presentation.BookingTone
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingCard
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsContent
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsUiState
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_event_available
import dev.alllexey.itmowidgets.shared.feature.booking.BookingStrings
import org.jetbrains.compose.resources.painterResource

/** What the room bookings screen asks of its route. */
data class RoomBookingsActions(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onTogglePast: () -> Unit = {},
    val onCancel: (Long) -> Unit = {},
    val onConfirmCancel: () -> Unit = {},
    val onDismissCancel: () -> Unit = {},
)

/** Tags for host tests. */
object RoomBookingsTestTags {
    const val PAST = "booking_past"
    const val CANCEL = "booking_cancel"
}

/**
 * `Брони аудиторий` (docs/features/booking.md): the upcoming bookings, the nearest first, then `Прошедшие и
 * отменённые` folded; each booking with its room, day and hours, event, organizer or co-bookers and status. The stored
 * answer appears under `Обновлено 2 ч назад` when my.itmo did not answer. An own booking my.itmo still lets the
 * student cancel has `Отменить бронь`, which asks first. Stateless; [RoomBookingsRoute] feeds it.
 */
@Composable
fun RoomBookingsScreen(
    state: RoomBookingsUiState,
    actions: RoomBookingsActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    ItmoDetailScreen(
        title = text(BookingStrings.booking_title),
        onBack = actions.onBack,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AppRefreshBox(refreshing = state.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                        start = ItmoTheme.spacing.screenMargin,
                        end = ItmoTheme.spacing.screenMargin,
                        top = ItmoTheme.spacing.related,
                        bottom = ItmoTheme.spacing.section,
                    ),
                ) {
                    when (val content = state.content) {
                        RoomBookingsContent.Loading -> Skeleton(SkeletonStyle.Cards, padding = 0.dp)
                        is RoomBookingsContent.Failed -> ContentState(
                            text(CoreStrings.common_load_error_title),
                            icon = painterResource(Res.drawable.ic_error),
                            description = content.text.asString(),
                            action = ContentStateAction(text(CoreStrings.common_retry), actions.onRetry),
                        )
                        RoomBookingsContent.NoBookings -> ContentState(
                            text(BookingStrings.booking_none_title),
                            icon = painterResource(Res.drawable.ic_event_available),
                            description = text(BookingStrings.booking_none_text),
                        )
                        is RoomBookingsContent.Shown -> {
                            val stale = state.stale
                            if (stale != null) StaleContent(stale.asString()) { Shown(content, actions) } else Shown(content, actions)
                        }
                    }
                }
            }
            ItmoSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
        }
    }
    state.cancelQuestion?.let { question ->
        ConfirmDialog(
            title = RoomBookingTexts.cancelQuestion.asString(),
            confirmLabel = RoomBookingTexts.cancelAction.asString(),
            dismissLabel = text(CoreStrings.common_back),
            onConfirm = actions.onConfirmCancel,
            onDismiss = actions.onDismissCancel,
            text = question.text.asString(),
            danger = true,
        )
    }
}

@Composable
private fun Shown(content: RoomBookingsContent.Shown, actions: RoomBookingsActions) {
    Column {
        SectionHeader(
            text(BookingStrings.booking_upcoming_section),
            count = content.upcoming.size.takeIf { it > 0 }?.toString(),
        )
        if (content.upcoming.isEmpty()) {
            ListGroupNote(text(BookingStrings.booking_upcoming_none))
        } else {
            ListGroup(Modifier.padding(top = ItmoTheme.spacing.content)) {
                content.upcoming.forEach { booking -> item { Booking(booking, actions) } }
            }
        }
        if (content.past.isNotEmpty()) Past(content, actions)
    }
}

/** `Прошедшие и отменённые` with their number, a tap lists or folds them; a screen reader hears which. */
@Composable
private fun Past(content: RoomBookingsContent.Shown, actions: RoomBookingsActions) {
    val state = text(if (content.pastExpanded) CoreStrings.contract_past_years_expanded else CoreStrings.contract_past_years_collapsed)
    ExpandableGroup(
        title = text(BookingStrings.booking_past_section),
        expanded = content.pastExpanded,
        stateDescription = state,
        onToggle = actions.onTogglePast,
        modifier = Modifier.padding(top = ItmoTheme.spacing.group),
        headerModifier = Modifier.testTag(RoomBookingsTestTags.PAST),
        trailing = content.past.size.toString(),
    ) {
        content.past.forEach { booking -> item { Booking(booking, actions) } }
    }
}

/** Time and room lead; the secondary action shares a line with the status when both fit. */
@Composable
private fun Booking(booking: RoomBookingCard, actions: RoomBookingsActions) {
    val type = ItmoTheme.typography
    val colors = ItmoTheme.colorScheme
    val spacing = ItmoTheme.spacing
    Column(
        Modifier.fillMaxWidth().padding(horizontal = spacing.cardPadding, vertical = spacing.content),
        verticalArrangement = Arrangement.spacedBy(spacing.compact),
    ) {
        Column {
            Text(booking.time.asString(), color = colors.primary, style = type.titleSmall)
            Text(booking.room.asString(), color = colors.onSurface, style = ItmoTheme.emphasizedTypography.titleMedium)
            booking.place?.let { Text(it.asString(), color = colors.onSurfaceVariant, style = type.bodyMedium) }
        }
        if (booking.event != null || booking.people.isNotEmpty()) {
            Column {
                booking.event?.let { Text(it.asString(), color = colors.onSurface, style = type.bodyMedium) }
                booking.people.forEach { Text(it.asString(), color = colors.onSurfaceVariant, style = type.bodySmall) }
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            StatusPill(booking.status.asString(), tone = booking.tone.pillTone())
            if (booking.cancellable) {
                ProgressButton(
                    label = RoomBookingTexts.cancelAction.asString(),
                    onClick = { actions.onCancel(booking.id) },
                    modifier = Modifier.testTag(RoomBookingsTestTags.CANCEL),
                    inProgress = booking.cancelling,
                    style = ProgressButtonStyle.Text,
                )
            }
        }
    }
}

private fun BookingTone.pillTone(): Tone = when (this) {
    BookingTone.NEUTRAL -> Tone.Neutral
    BookingTone.DONE -> Tone.Success
    BookingTone.ATTENTION -> Tone.Warning
    BookingTone.FAILED -> Tone.Error
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
