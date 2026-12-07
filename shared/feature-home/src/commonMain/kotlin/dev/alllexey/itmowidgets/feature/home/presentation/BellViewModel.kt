package dev.alllexey.itmowidgets.feature.home.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.bell.BellItem
import dev.alllexey.itmowidgets.core.presentation.BusyKeys
import dev.alllexey.itmowidgets.core.presentation.EventQueue
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.eventMoment
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.home.domain.BellRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The bell's sheet; one instance per opening. Opening reads everything: the events the user had not seen are marked
 * seen at once (the badge goes) and every source reads its own (dots, notifications), while this opening keeps them
 * highlighted. There is no `Прочитать все`. Events that arrive while the sheet is open are new as well; an event the
 * user already read at its home ([BellItem.read]) is not.
 */
class BellViewModel(private val bell: BellRepository, private val time: AcademicTimeProvider) : ViewModel() {

    private val highlighted = MutableStateFlow<Set<String>?>(null)
    private val busy = BusyKeys<Int>(viewModelScope)
    private val queue = EventQueue<BellEvent>()

    val events: Flow<BellEvent> = queue.events

    val uiState: StateFlow<BellUiState> = combine(bell.observeItems(), highlighted, busy.busy) { items, fresh, answering ->
        if (fresh == null) return@combine BellUiState()
        val today = time.today()
        val rows = items.map { item ->
            BellRow(item, new = item.id in fresh, time = item.at?.let { eventMoment(it, today, time.timeZone) }, busy = item.request?.let(answering::contains) == true)
        }
        BellUiState(loading = false, fresh = rows.filter { it.new }, earlier = rows.filterNot { it.new })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), BellUiState())

    init {
        viewModelScope.launch {
            val known = bell.observeSeen().first().toMutableSet()
            var first = true
            bell.observeItems().collect { items ->
                // An event read at its home is not new, and is seen from now on whatever its source says later.
                val (read, unread) = items.filter { it.id !in known }.partition { it.read }
                val unseen = unread.mapTo(mutableSetOf()) { it.id }
                val added = unseen + read.map { it.id }
                known += added
                highlighted.update { it.orEmpty() + unseen }
                bell.markSeen(added)
                if (first) {
                    first = false
                    bell.readAll()
                }
            }
        }
        viewModelScope.launch { bell.refresh() }
    }

    fun open(item: BellItem) {
        val route = item.target ?: return
        viewModelScope.launch { queue.send(BellEvent.Open(route)) }
    }

    /** `Принять` or `Отклонить`; the row stays busy until Backend answers, a failure says why. */
    fun answer(item: BellItem, accept: Boolean) {
        val isu = item.request ?: return
        busy.launch(isu) {
            val result = bell.answer(isu, accept)
            if (result is AppResult.Failure) queue.send(BellEvent.AnswerFailed(result.error))
        }
    }

    /** `12:05` today, `вчера`, or `7 окт.`. */
    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
