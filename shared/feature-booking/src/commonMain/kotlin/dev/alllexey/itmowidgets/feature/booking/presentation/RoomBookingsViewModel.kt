package dev.alllexey.itmowidgets.feature.booking.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.presentation.RefreshTracker
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * The `Брони аудиторий` screen: the stored answer at once, a refresh from my.itmo on creation, and the stored answer
 * with its age when that refresh fails; [time] gives the moment the bookings are split into upcoming and past and the
 * Moscow dates they are shown in. Read-only: booking and cancelling come with the campus map.
 */
class RoomBookingsViewModel(
    private val repository: RoomBookingRepository,
    private val time: AcademicTimeProvider,
) : ViewModel() {

    private val refreshes = RefreshTracker(viewModelScope)

    /** The last refresh's failure; null while none failed or after one succeeded. */
    private val failure = MutableStateFlow<AppError?>(null)

    private val pastExpanded = MutableStateFlow(false)

    val uiState: StateFlow<RoomBookingsUiState> = combine(
        repository.observe().onStart { emit(null) },
        failure,
        refreshes.refreshing,
        pastExpanded,
    ) { answer, error, refreshing, expanded ->
        RoomBookingsPresenter.present(answer, error, refreshing, time, expanded)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RoomBookingsUiState())

    init {
        refresh(RefreshMode.Silent)
    }

    /** Lists or folds `Прошедшие и отменённые`. */
    fun togglePast() {
        pastExpanded.update { !it }
    }

    /** A pull, or `Повторить` with [RefreshMode.Force]. */
    fun refresh(mode: RefreshMode = RefreshMode.Pull) {
        refreshes.launch(mode) {
            failure.value = (repository.refresh() as? AppResult.Failure)?.error
        }
    }
}
