package dev.alllexey.itmowidgets.feature.booking.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.text.resolve
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsEvent
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsViewModel

/** The room bookings screen over its view model; how a cancellation ended shows as a snackbar. */
@Composable
fun RoomBookingsRoute(viewModel: RoomBookingsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    is RoomBookingsEvent.Message -> snackbars.showSnackbar(event.text.resolve(), duration = SnackbarDuration.Long)
                }
            }
        }
    }
    RoomBookingsScreen(
        state = state,
        actions = RoomBookingsActions(
            onBack = onBack,
            onRefresh = { viewModel.refresh() },
            onRetry = { viewModel.refresh(RefreshMode.Force) },
            onTogglePast = viewModel::togglePast,
            onCancel = viewModel::askCancel,
            onConfirmCancel = viewModel::confirmCancel,
            onDismissCancel = viewModel::dismissCancel,
        ),
        modifier = modifier,
        snackbarHostState = snackbars,
    )
}
