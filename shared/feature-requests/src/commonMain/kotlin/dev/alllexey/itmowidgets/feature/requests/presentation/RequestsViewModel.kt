package dev.alllexey.itmowidgets.feature.requests.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.presentation.RefreshTracker
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/**
 * The `Заявки и справки` screen: the stored answer at once, a refresh from my.itmo on creation, and the stored answer
 * with its age when that refresh fails; [time] gives the Moscow calendar of the dates. Read-only for now: the request
 * sheet, filing and cancelling come later (docs/features/requests.md).
 */
class RequestsViewModel(
    private val repository: RequestsRepository,
    private val time: AcademicTimeProvider,
) : ViewModel() {

    private val refreshes = RefreshTracker(viewModelScope)

    /** The last refresh's failure; null while none failed or after one succeeded. */
    private val failure = MutableStateFlow<AppError?>(null)

    val uiState: StateFlow<RequestsUiState> = combine(
        repository.observe().onStart { emit(null) },
        failure,
        refreshes.refreshing,
    ) { answer, error, refreshing ->
        RequestsPresenter.present(answer, error, refreshing, time)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RequestsUiState())

    init {
        refresh(RefreshMode.Silent)
    }

    /** A pull, or `Повторить` with [RefreshMode.Force]. */
    fun refresh(mode: RefreshMode = RefreshMode.Pull) {
        refreshes.launch(mode) {
            failure.value = (repository.refresh() as? AppResult.Failure)?.error
        }
    }
}
