package dev.alllexey.itmowidgets.feature.finances.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.presentation.RefreshTracker
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * The `Стипендия` screen: the stored answer at once, a refresh from my.itmo on creation, and the stored answer with
 * its age when that refresh fails; [time] gives the Moscow day that picks the shown academic year. Read-only.
 */
class ScholarshipViewModel(
    private val repository: ScholarshipRepository,
    private val time: AcademicTimeProvider,
) : ViewModel() {

    private val refreshes = RefreshTracker(viewModelScope)

    /** The last refresh's failure; null while none failed or after one succeeded. */
    private val failure = MutableStateFlow<AppError?>(null)

    private val expanded = MutableStateFlow(emptySet<String>())

    private val pastYearsExpanded = MutableStateFlow(false)

    val uiState: StateFlow<ScholarshipUiState> = combine(
        repository.observe().onStart { emit(null) },
        failure,
        refreshes.refreshing,
        expanded,
        pastYearsExpanded,
    ) { answer, error, refreshing, open, pastYears ->
        ScholarshipPresenter.present(answer, error, refreshing, time, open, pastYears)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ScholarshipUiState())

    init {
        refresh(RefreshMode.Silent)
    }

    /** Unfolds or folds the Начисления of the Выплата [id] (`PayoutRow.id`). */
    fun togglePayout(id: String) {
        expanded.update { if (id in it) it - id else it + id }
    }

    /** Folds or unfolds `Прошлые годы`. */
    fun togglePastYears() {
        pastYearsExpanded.update { !it }
    }

    /** A pull, or `Повторить` with [RefreshMode.Force]. */
    fun refresh(mode: RefreshMode = RefreshMode.Pull) {
        refreshes.launch(mode) {
            failure.value = (repository.refresh() as? AppResult.Failure)?.error
        }
    }
}
