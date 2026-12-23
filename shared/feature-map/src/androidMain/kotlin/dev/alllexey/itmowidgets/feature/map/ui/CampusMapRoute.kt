package dev.alllexey.itmowidgets.feature.map.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.text.resolve
import dev.alllexey.itmowidgets.designsystem.host.LocalPlatformActions
import dev.alllexey.itmowidgets.feature.map.presentation.CampusMapEvent
import dev.alllexey.itmowidgets.feature.map.presentation.CampusMapUiState
import dev.alllexey.itmowidgets.feature.map.presentation.CampusMapViewModel

/**
 * The campus map over its view model; «Открыть в Картах» (a building without a plan, «По городу») goes to the system
 * map app through the host, `Забронировать` opens the booking form through [onBook], and how a cancellation from the
 * card ended shows as a snackbar. [statusBar] is the height of the status bar the plan runs under.
 */
@Composable
fun CampusMapRoute(
    viewModel: CampusMapViewModel,
    onBack: () -> Unit,
    onBook: (RoomBookingFormArgs) -> Unit,
    modifier: Modifier = Modifier,
    statusBar: Dp = 0.dp,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val platform = LocalPlatformActions.current
    val snackbars = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    is CampusMapEvent.Message -> snackbars.showSnackbar(event.text.resolve(), duration = SnackbarDuration.Long)
                }
            }
        }
    }
    // Back closes the map's layers first (the room, the place's list, ...); with none left the shell pops the map.
    BackHandler(enabled = (state as? CampusMapUiState.Plan)?.canGoBack == true, onBack = viewModel::back)
    WarmIndoorMap()
    CampusMapScreen(
        state = state,
        actions = CampusMapActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onBuilding = viewModel::selectBuilding,
            onLevel = viewModel::selectLevel,
            onSearch = viewModel::search,
            onPlace = viewModel::selectPlace,
            onResult = viewModel::openResult,
            onRoute = viewModel::route,
            onRouteFrom = viewModel::routeFrom,
            onPick = viewModel::pick,
            onSwap = viewModel::swap,
            onFitBuilding = viewModel::fitBuilding,
            onStep = viewModel::step,
            onCloseTrip = viewModel::closeTrip,
            onCloseRoom = viewModel::closeRoom,
            onOpenMaps = { platform.openMap(it) },
            onBookingDate = viewModel::pickBookingDate,
            onBookingRetry = viewModel::retryBooking,
            onBook = onBook,
            onCancelBooking = viewModel::askCancel,
            onConfirmCancel = viewModel::confirmCancel,
            onDismissCancel = viewModel::dismissCancel,
        ),
        modifier = modifier,
        snackbarHostState = snackbars,
        statusBar = statusBar,
        map = { scene, chrome, mapModifier -> IndoorMapView(scene, chrome, viewModel::tap, mapModifier) },
    )
}
