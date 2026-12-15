package dev.alllexey.itmowidgets.feature.requests.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * `Новая заявка`: My ITMO's catalog read on creation, only the native templates shown, in its names and order.
 * Nothing is kept: the catalog is asked again each time the screen opens.
 */
class RequestCatalogViewModel(private val repository: RequestFormRepository) : ViewModel() {

    private val state = MutableStateFlow(RequestCatalogUiState())
    val uiState: StateFlow<RequestCatalogUiState> = state.asStateFlow()

    private var loading: Job? = null

    init {
        load()
    }

    /** `Повторить` after the catalog failed. */
    fun retry() = load()

    private fun load() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            state.value = RequestCatalogUiState(RequestCatalogContent.Loading)
            state.value = RequestCatalogUiState(
                when (val result = repository.catalog()) {
                    is AppResult.Success -> RequestFormPresenter.catalog(result.value)
                    is AppResult.Failure -> RequestCatalogContent.Failed(result.error.toUiText())
                },
            )
        }
    }
}
