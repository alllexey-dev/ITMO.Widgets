package dev.alllexey.itmowidgets.feature.requests.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.presentation.EventQueue
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCancelOutcome
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFileSource
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetPresenter.CancelState
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsRepository
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The sheet of one own request ([start] names it): the name, dates, status and the office's comment from the stored
 * list at once, then the fields and print files my.itmo answers. An answer of this process is shown at once and asked
 * again; a failure with nothing kept is the sheet's error with `Повторить`, with an answer kept it changes nothing. A
 * tap on a print file, or on a file attached to a field, downloads it and asks the platform to open it ([events]); a
 * failed download says why on the file.
 * `Отменить заявку` asks first ([askCancel]), then withdraws the request once ([confirmCancel]); the repository reads
 * the list again and, after a lost answer, tells from it whether the request is gone.
 */
class RequestSheetViewModel(
    private val repository: RequestsRepository,
    private val time: AcademicTimeProvider,
) : ViewModel() {

    private val queue = EventQueue<RequestSheetEvent>()
    val events: Flow<RequestSheetEvent> = queue.events

    private val model = MutableStateFlow(Model())
    private var loading: Job? = null

    val uiState: StateFlow<RequestSheetUiState> = combine(
        repository.observe().onStart { emit(null) },
        model,
    ) { answer, model ->
        val id = model.id ?: return@combine RequestSheetUiState()
        RequestSheetPresenter.present(
            request = answer?.requests?.firstOrNull { it.id == id },
            details = model.details,
            failure = model.failure,
            downloading = model.downloading,
            failed = model.failed,
            time = time,
            cancel = model.cancel,
            asking = model.asking,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RequestSheetUiState())

    /** Opens the sheet of request [id]; only the first call counts. */
    fun start(id: Long) {
        if (model.value.id != null) return
        model.value = Model(id = id, details = repository.storedDetails(id))
        load()
    }

    /** `Повторить` after the sheet failed. */
    fun retry() = load()

    /** Downloads the print file or the attached file [key] and opens it; one file at a time. */
    fun openFile(key: String) {
        val state = model.value
        val id = state.id ?: return
        if (state.downloading != null) return
        val details = state.details ?: return
        val source = details.files.withIndex()
            .firstOrNull { (index, file) -> RequestSheetPresenter.key(file, index) == key }
            ?.value?.takeIf { it.downloadId != null }?.let { RequestFileSource.Print(id, it) }
            ?: details.fields.withIndex()
                .firstOrNull { (index, field) -> RequestSheetPresenter.enteredKey(index) == key }
                ?.value?.takeIf { it.kind == RequestFieldKind.FILE && it.value.isNotBlank() }
                ?.let { RequestFileSource.Entered(it.value, it.fileName.ifBlank { it.name }) }
            ?: return
        model.update { it.copy(downloading = key, failed = it.failed - key) }
        viewModelScope.launch {
            val result = repository.open(source)
            model.update { it.copy(downloading = null) }
            when (result) {
                is AppResult.Success ->
                    queue.send(RequestSheetEvent.OpenFile(key, result.value.uri, result.value.mimeType))
                is AppResult.Failure ->
                    model.update { it.copy(failed = it.failed + (key to RequestSheetPresenter.fileError(result.error))) }
            }
        }
    }

    /** No app on the device views the downloaded file [key]. */
    fun onOpenFailed(key: String) {
        model.update { it.copy(failed = it.failed + (key to UiText.Res(RequestsStrings.requests_file_no_viewer))) }
    }

    /** `Отменить заявку` under the header: asks first, while the sheet offers it. */
    fun askCancel() {
        if (offered()) model.update { it.copy(asking = true) }
    }

    /** `Назад` in the question. */
    fun dismissCancel() {
        model.update { it.copy(asking = false) }
    }

    /** `Отменить заявку` in the question: withdraws the request once, only while the sheet still offers it. */
    fun confirmCancel() {
        val id = model.value.id ?: return
        val asked = model.value.asking
        model.update { it.copy(asking = false) }
        if (!asked || !offered()) return
        model.update { it.copy(cancel = CancelState.Sending) }
        viewModelScope.launch {
            val outcome = repository.cancel(id)
            model.update { it.copy(cancel = CancelState.Done(outcome)) }
        }
    }

    /** `Проверить ещё раз` after a cancel whose answer was lost and the list could not tell. */
    fun checkCancelAgain() {
        val id = model.value.id ?: return
        val state = model.value.cancel as? CancelState.Done ?: return
        val outcome = state.outcome as? RequestCancelOutcome.Unconfirmed ?: return
        model.update { it.copy(cancel = CancelState.Checking(outcome.check)) }
        viewModelScope.launch {
            val check = repository.checkCancelled(id)
            model.update { it.copy(cancel = CancelState.Done(RequestCancelOutcome.Unconfirmed(check))) }
        }
    }

    /** The button is there and idle: my.itmo's answer says the request is open and no cancel is on its way. */
    private fun offered(): Boolean = model.value.let {
        (RequestSheetPresenter.cancel(it.details, it.cancel) as? RequestCancelUi.Offered)?.inProgress == false
    }

    private fun load() {
        val id = model.value.id ?: return
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            model.update { it.copy(failure = null) }
            when (val result = repository.details(id)) {
                is AppResult.Success -> model.update { it.copy(details = result.value) }
                // With an answer kept, a failed refresh keeps showing it.
                is AppResult.Failure -> model.update { it.copy(failure = result.error) }
            }
        }
    }

    private data class Model(
        val id: Long? = null,
        val details: RequestDetails? = null,
        val failure: AppError? = null,
        val downloading: String? = null,
        val failed: Map<String, UiText> = emptyMap(),
        val cancel: CancelState = CancelState.Idle,
        val asking: Boolean = false,
    )
}
