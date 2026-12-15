package dev.alllexey.itmowidgets.feature.booking.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsViewModel

/** The room bookings screen over its view model. */
@Composable
fun RoomBookingsRoute(viewModel: RoomBookingsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RoomBookingsScreen(
        state = state,
        actions = RoomBookingsActions(
            onBack = onBack,
            onRefresh = { viewModel.refresh() },
            onRetry = { viewModel.refresh(RefreshMode.Force) },
            onTogglePast = viewModel::togglePast,
        ),
        modifier = modifier,
    )
}
