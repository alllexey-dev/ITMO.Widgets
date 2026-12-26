package dev.alllexey.itmowidgets.feature.recap.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.presentation.EventQueue
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.AppLanguage
import dev.alllexey.itmowidgets.feature.recap.domain.RecapFiles
import dev.alllexey.itmowidgets.feature.recap.domain.RecapPage
import dev.alllexey.itmowidgets.feature.recap.domain.RecapRepository
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The recap screen: gives the page its year when it asks for it, covers the page until it is drawn, starts it again
 * when the system kills its process, and takes the files it hands over. The screen owns the web view and tells this
 * class what happens to it; the page's messages come through [onMessage] in their order.
 */
class RecapViewModel(
    private val repository: RecapRepository,
    private val files: RecapFiles,
    private val dispatchers: AppDispatchers,
) : ViewModel() {

    private val state = MutableStateFlow(RecapUiState())
    val uiState: StateFlow<RecapUiState> = state.asStateFlow()

    private val queue = EventQueue<RecapEvent>()
    val events: Flow<RecapEvent> = queue.events

    private val inbox = Channel<String>(Channel.UNLIMITED)
    private var page: RecapPage? = null

    /** The page the student is on: the end of its address (`#sport`) or nothing. */
    private var place = ""
    private var attempts = 0
    private var top = 0
    private var bottom = 0
    private var mime = ""
    private var loading: Job? = null
    private var patience: Job? = null

    /** How many times the page may still be started again without asking; `Повторить` gives them back. */
    private var restarts = RESTARTS

    init {
        viewModelScope.launch {
            for (text in inbox) withContext(dispatchers.default) { RecapMessages.parse(text) }?.let { hear(it) }
        }
        viewModelScope.launch { files.clear() }
        open()
    }

    /** `Повторить`. */
    fun retry() {
        restarts = RESTARTS
        open()
    }

    /** The height of the system bars over the page, in CSS pixels. */
    fun onBars(top: Int, bottom: Int) {
        this.top = top
        this.bottom = bottom
    }

    fun onMessage(text: String) {
        inbox.trySend(text)
    }

    /** The student turned to another page: [url] is its address. */
    fun onAddress(url: String) {
        place = url.substringAfter('#', "").let { if (it.isEmpty()) "" else "#$it" }
        state.update { if (it.load == null) it else it.copy(load = it.load.copy(url = url)) }
    }

    /** The page itself did not come. */
    fun onLoadFailed(error: RecapLoadError) = fail(error)

    /** The system killed the page's process, as it does with a page left in the background. */
    fun onPageGone() {
        if (restarts == 0) return fail(RecapLoadError.BROKEN)
        restarts--
        open()
    }

    /** The share sheet is on the screen; the app cannot know how it ends, so the file stays for a while. */
    fun onShareOpened() {
        files.clearLater()
        viewModelScope.launch { queue.send(RecapEvent.Send(RecapMessages.shared(done = false))) }
    }

    /** The share sheet is over; [done] when the file was taken. */
    fun onShareClosed(done: Boolean) {
        viewModelScope.launch {
            files.clear()
            queue.send(RecapEvent.Send(RecapMessages.shared(done)))
        }
    }

    override fun onCleared() = files.clearLater()

    private fun open() {
        state.value = RecapUiState()
        beginPatience()
        loading?.cancel()
        loading = viewModelScope.launch {
            when (val answer = page?.let { AppResult.Success(it) } ?: repository.page()) {
                is AppResult.Success -> {
                    page = answer.value
                    state.update { it.copy(load = RecapLoad(++attempts, answer.value.url + place)) }
                }
                is AppResult.Failure ->
                    fail(if (answer.error == AppError.Network) RecapLoadError.OFFLINE else RecapLoadError.BROKEN)
            }
        }
    }

    private suspend fun hear(message: RecapMessage) {
        when (message) {
            RecapMessage.Ready -> {
                val year = page?.data ?: return
                // Again after the page was shown: it has started itself anew.
                if (state.value.phase == RecapPhase.SHOWN) {
                    state.update { it.copy(phase = RecapPhase.OPENING) }
                    beginPatience()
                }
                queue.send(RecapEvent.Send(RecapMessages.start(year, top, bottom, AppLanguage.current.backendTag)))
            }
            RecapMessage.Drawn -> {
                patience?.cancel()
                // Nothing to show when the web view has gone since.
                state.update { if (it.load == null) it else it.copy(phase = RecapPhase.SHOWN) }
            }
            RecapMessage.Ahead -> Unit
            // Only the first one names the reason; what follows comes from a page that has already stopped.
            is RecapMessage.Failed -> if (state.value.load != null) fail(message.error)
            is RecapMessage.File -> {
                mime = message.mime
                answer(files.begin(message.name, message.size))
            }
            is RecapMessage.Piece -> answer(files.append(message.data))
            RecapMessage.Share -> {
                val path = files.finish()
                if (path == null) answer(false) else queue.send(RecapEvent.Share(path, mime))
            }
        }
    }

    private suspend fun answer(written: Boolean) {
        queue.send(RecapEvent.Send(if (written) RecapMessages.NEXT else RecapMessages.REFUSED))
    }

    private fun beginPatience() {
        patience?.cancel()
        patience = viewModelScope.launch {
            delay(SOON)
            state.update { if (it.phase == RecapPhase.OPENING) it.copy(phase = RecapPhase.LOADING) else it }
            delay(PATIENCE)
            state.update { if (it.phase == RecapPhase.LOADING) it.copy(phase = RecapPhase.SLOW) else it }
        }
    }

    /** The web view goes with the failure: a page that does not work keeps no memory. */
    private fun fail(error: RecapLoadError) {
        patience?.cancel()
        loading?.cancel()
        state.value = RecapUiState(
            when (error) {
                RecapLoadError.OFFLINE -> RecapPhase.OFFLINE
                RecapLoadError.BROKEN -> RecapPhase.FAILED
                RecapLoadError.OUTDATED -> RecapPhase.OUTDATED
            },
        )
    }

    private companion object {
        val SOON = 700.milliseconds
        val PATIENCE = 15.seconds
        const val RESTARTS = 3
    }
}
