package dev.alllexey.itmowidgets.feature.requests.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * `Новая заявка`: My ITMO's catalog read on creation, in its names and order, its categories folded
 * ([RequestCatalogPresenter]) and searched by the query. The query and the unfolded categories live as long as the
 * view model (a rotation, a fold, a form opened and closed) and are never stored; the catalog is asked again each time
 * the screen opens.
 */
class RequestCatalogViewModel(private val repository: RequestFormRepository) : ViewModel() {

    private val state = MutableStateFlow(RequestCatalogUiState())
    val uiState: StateFlow<RequestCatalogUiState> = state.asStateFlow()

    private var loading: Job? = null
    private var status: Status = Status.Loading
    private var query = ""

    /** Null until the catalog first loads, then the categories that are unfolded. */
    private var expanded: Set<String>? = null

    init {
        load()
    }

    /** `Повторить` after the catalog failed. */
    fun retry() = load()

    /** The search field's text: any word in it shows what it finds in place of the groups. */
    fun onQueryChange(query: String) {
        if (query == this.query) return
        this.query = query
        render()
    }

    /** A tap on the header of the category [key]: unfolds it or folds it. */
    fun onToggleGroup(key: String) {
        val current = expanded ?: return
        expanded = if (key in current) current - key else current + key
        render()
    }

    private fun load() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            status = Status.Loading
            render()
            val loaded = when (val result = repository.catalog()) {
                is AppResult.Success -> Status.Loaded(RequestCatalogPresenter.categories(result.value))
                is AppResult.Failure -> Status.Failed(result.error.toUiText())
            }
            if (loaded is Status.Loaded && expanded == null) {
                expanded = RequestCatalogPresenter.initiallyExpanded(loaded.categories)
            }
            status = loaded
            render()
        }
    }

    private fun render() {
        val content = when (val current = status) {
            Status.Loading -> RequestCatalogContent.Loading
            is Status.Failed -> RequestCatalogContent.Failed(current.text)
            is Status.Loaded -> RequestCatalogPresenter.content(current.categories, query, expanded.orEmpty())
        }
        state.value = RequestCatalogUiState(content, query)
    }

    private sealed interface Status {
        data object Loading : Status
        data class Failed(val text: UiText) : Status
        data class Loaded(val categories: List<RequestCatalogCategory>) : Status
    }
}
