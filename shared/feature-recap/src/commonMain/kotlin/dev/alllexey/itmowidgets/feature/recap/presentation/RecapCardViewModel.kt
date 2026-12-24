package dev.alllexey.itmowidgets.feature.recap.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.recap.domain.RecapCardStore
import dev.alllexey.itmowidgets.feature.recap.domain.RecapRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The card on Сегодня: shown while the recap is offered and until it is closed, which hides it for good. While it is on
 * the screen the year is collected and the page's files are fetched, so the recap opens fast. The offer is watched only
 * while Сегодня is: a return to it asks Backend again when its answer is old.
 */
class RecapCardViewModel(
    private val repository: RecapRepository,
    private val store: RecapCardStore,
) : ViewModel() {

    private val played = MutableStateFlow(false)
    private val ahead = MutableStateFlow<String?>(null)
    private var prepared = false

    val uiState: StateFlow<RecapCardUiState> =
        combine(repository.observeOffered(), store.observeHidden(), played, ahead) { offered, hidden, played, ahead ->
            // The fetch waits for the end of the animation: a web view starts on the main thread.
            RecapCardUiState(shown = offered && !hidden, played = played, ahead = ahead.takeIf { played })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecapCardUiState())

    /** The card is on the screen. */
    fun onShown() {
        if (prepared) return
        prepared = true
        viewModelScope.launch {
            repository.prepare()
            ahead.value = (repository.page() as? AppResult.Success)?.value?.url?.plus(RecapMessages.AHEAD)
        }
    }

    /** The digits have gathered: they stand still from now on. */
    fun onPlayed() {
        played.value = true
    }

    /** The files are fetched, or it did not work: either way once is enough. */
    fun onAheadDone() {
        ahead.value = null
    }

    fun hide() {
        viewModelScope.launch { store.hide() }
    }
}
