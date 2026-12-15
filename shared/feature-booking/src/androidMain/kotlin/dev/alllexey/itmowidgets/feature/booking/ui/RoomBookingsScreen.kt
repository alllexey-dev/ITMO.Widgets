package dev.alllexey.itmowidgets.feature.booking.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.alllexey.itmowidgets.core.booking.RoomBookingTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ConfirmDialog
import dev.alllexey.itmowidgets.designsystem.components.state.AppRefreshBox
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupNote
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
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
import dev.alllexey.itmowidgets.shared.designsystem.ic_expand_more
import dev.alllexey.itmowidgets.shared.designsystem.ic_history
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
 * answer is dimmed under `Обновлено 2 ч назад` when my.itmo did not answer. An own booking my.itmo still lets the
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
                        RoomBookingsContent.Loading -> ContentStateLoading()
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
        )
    }
}

@Composable
private fun Shown(content: RoomBookingsContent.Shown, actions: RoomBookingsActions) {
    Column {
        SectionHeader(text(BookingStrings.booking_upcoming_section))
        if (content.upcoming.isEmpty()) {
            ListGroupNote(text(BookingStrings.booking_upcoming_none), Modifier.padding(top = ItmoTheme.spacing.related))
        } else {
            Bookings(content.upcoming, actions, Modifier.padding(top = ItmoTheme.spacing.related))
        }
        if (content.past.isNotEmpty()) Past(content, actions)
    }
}

/** `Прошедшие и отменённые` with their number, a tap lists or folds them; a screen reader hears which. */
@Composable
private fun Past(content: RoomBookingsContent.Shown, actions: RoomBookingsActions) {
    val state = text(if (content.pastExpanded) CoreStrings.contract_past_years_expanded else CoreStrings.contract_past_years_collapsed)
    ListGroup(Modifier.padding(top = ItmoTheme.spacing.section)) {
        item {
            ListRow(
                text(BookingStrings.booking_past_section),
                Modifier.semantics { stateDescription = state }.testTag(RoomBookingsTestTags.PAST),
                icon = painterResource(Res.drawable.ic_history),
                iconTone = Tone.Neutral,
                trailing = content.past.size.toString(),
                accessory = {
                    Icon(
                        painterResource(Res.drawable.ic_expand_more),
                        null,
                        Modifier.rotate(if (content.pastExpanded) 180f else 0f),
                        tint = ItmoTheme.colorScheme.onSurfaceVariant,
                    )
                },
                onClick = actions.onTogglePast,
            )
        }
    }
    if (content.pastExpanded) Bookings(content.past, actions, Modifier.padding(top = ItmoTheme.spacing.content))
}

@Composable
private fun Bookings(bookings: List<RoomBookingCard>, actions: RoomBookingsActions, modifier: Modifier = Modifier) {
    ListGroup(modifier) {
        bookings.forEach { booking -> item { Booking(booking, actions) } }
    }
}

/**
 * The room, then the day and hours, where it is, the event, the people, and the status pill; `Отменить бронь` under
 * an own booking my.itmo still lets the student cancel, a spinner in its place while that is on its way.
 */
@Composable
private fun Booking(booking: RoomBookingCard, actions: RoomBookingsActions) {
    ListRow(
        booking.room.asString(),
        subtitle = booking.time.asString(),
        below = {
            val lines = listOfNotNull(booking.place, booking.event) + booking.people
            if (lines.isNotEmpty()) {
                Column {
                    lines.forEach {
                        Text(it.asString(), color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
                    }
                }
            }
            StatusPill(booking.status.asString(), tone = booking.tone.pillTone())
            if (booking.cancellable) {
                ProgressButton(
                    label = RoomBookingTexts.cancelAction.asString(),
                    onClick = { actions.onCancel(booking.id) },
                    modifier = Modifier.padding(top = ItmoTheme.spacing.related).testTag(RoomBookingsTestTags.CANCEL),
                    inProgress = booking.cancelling,
                    style = ProgressButtonStyle.Outlined,
                )
            }
        },
    )
}

private fun BookingTone.pillTone(): Tone = when (this) {
    BookingTone.NEUTRAL -> Tone.Neutral
    BookingTone.DONE -> Tone.Success
    BookingTone.ATTENTION -> Tone.Warning
    BookingTone.FAILED -> Tone.Error
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
