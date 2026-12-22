package dev.alllexey.itmowidgets.app.shell.entries

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.bundleOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.alllexey.itmowidgets.app.shell.EntryRegistry
import dev.alllexey.itmowidgets.app.shell.shellInsets
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.di.KoinStarter
import dev.alllexey.itmowidgets.feature.map.presentation.CampusMapViewModel
import dev.alllexey.itmowidgets.feature.map.presentation.RoomBookingFormViewModel
import dev.alllexey.itmowidgets.feature.map.ui.CampusMapRoute
import dev.alllexey.itmowidgets.feature.map.ui.RoomBookingFormActions
import dev.alllexey.itmowidgets.feature.map.ui.RoomBookingFormSheet
import org.koin.core.parameter.parametersOf

/**
 * The campus map, full screen over the bar, and the booking form of a room, a form sheet over it; their route
 * arguments travel as the view models' saved state.
 */
internal fun EntryRegistry.Builder.mapEntries() {
    entry<AppRoutes.CampusMap>(
        args = { bundleOf(*CampusMapViewModel.argsOf(it.args).toList().toTypedArray()) },
    ) { key, navigator ->
        CampusMapRoute(
            entryViewModel(),
            onBack = { navigator.close(key) },
            onBook = { navigator.open(AppRoutes.RoomBookingForm(it)) },
            statusBar = shellInsets.asPaddingValues().calculateTopPadding(),
        )
    }
    entry<AppRoutes.RoomBookingForm>(
        args = { bundleOf(*RoomBookingFormViewModel.argsOf(it.args).toList().toTypedArray()) },
    ) { key, navigator ->
        RoomBookingFormEntry(onClose = { navigator.close(key) })
    }
}

/**
 * The booking form. The shell's form sheet ignores drag, a tap outside and its own Back, so Back and the close button
 * come here: typed details ask `Не отправлять бронь?` first, nothing closes while a booking or its check is on its
 * way, and anything else closes.
 */
@Composable
private fun RoomBookingFormEntry(onClose: () -> Unit) {
    val viewModel: RoomBookingFormViewModel = entryViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var discarding by remember { mutableStateOf(false) }
    val requestClose = {
        when {
            !state.canClose -> Unit
            viewModel.hasChanges() -> discarding = true
            else -> onClose()
        }
    }
    BackHandler(onBack = requestClose)
    RoomBookingFormSheet(
        state = state,
        discarding = discarding,
        actions = RoomBookingFormActions(
            onRetry = viewModel::retry,
            onRetryDay = viewModel::retryDay,
            onDate = viewModel::pickDate,
            onStart = viewModel::pickStart,
            onEnd = viewModel::pickEnd,
            onName = viewModel::setName,
            onParticipants = viewModel::setParticipants,
            onLoadCoBookers = viewModel::loadCoBookers,
            onCoBookers = viewModel::setCoBookers,
            onPhone = viewModel::setPhone,
            onNext = viewModel::next,
            onBack = viewModel::back,
            onSend = viewModel::send,
            onCheck = viewModel::check,
            onClose = requestClose,
            onDiscard = onClose,
            onKeepEditing = { discarding = false },
        ),
    )
}

/** Koin's definition of [VM] in this entry's own store, with the entry's `SavedStateHandle` (its arguments). */
@Composable
private inline fun <reified VM : ViewModel> entryViewModel(): VM {
    val context = LocalContext.current
    return viewModel { KoinStarter.ensureStarted(context).get<VM> { parametersOf(createSavedStateHandle()) } }
}
