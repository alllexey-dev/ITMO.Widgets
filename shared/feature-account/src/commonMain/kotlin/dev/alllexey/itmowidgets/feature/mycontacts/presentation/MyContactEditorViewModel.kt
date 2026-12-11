package dev.alllexey.itmowidgets.feature.mycontacts.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactCheck
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactInput
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRepository
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsWrite
import dev.alllexey.itmowidgets.core.presentation.EventQueue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The sheet that adds a contact or changes one of `Мои контакты`. [start] takes the contact's id from the route (none
 * for a new one) and the list the screen read. The value is checked as ISU's page checks it before anything is sent;
 * ISU's own refusal is shown under the field as ISU wrote it. A saved change closes the sheet; a replace whose old
 * value stayed says so and waits for `Готово`.
 */
class MyContactEditorViewModel(private val repository: MyContactsRepository) : ViewModel() {
    private val state = MutableStateFlow(MyContactEditorUiState())
    val uiState: StateFlow<MyContactEditorUiState> = state.asStateFlow()
    private val eventQueue = EventQueue<MyContactEditorEvent>()
    val events: Flow<MyContactEditorEvent> = eventQueue.events
    private var started = false

    /** Opens the editor of the contact [id], or of a new one when null; only the first call counts. */
    fun start(id: String?) {
        if (started) return
        started = true
        val contacts = repository.contacts.value
        if (id == null) {
            val kinds = contacts?.addable ?: emptyList()
            if (kinds.isEmpty()) return emit(MyContactEditorEvent.Closed)
            state.value = MyContactEditorUiState(kinds = kinds)
            return
        }
        val contact = contacts?.find(id) ?: return emit(MyContactEditorEvent.Closed)
        state.value = MyContactEditorUiState(
            editedId = id,
            kind = contact.kind,
            original = contact.value,
            text = contact.value,
        )
    }

    fun selectKind(kind: MyContactKind) {
        state.update { current ->
            if (current.editing || kind !in current.kinds) current else current.copy(kind = kind, problem = null, refusal = null)
        }
    }

    fun showMoreKinds() = state.update { it.copy(moreKinds = true) }

    fun onTextChanged(text: String) = state.update { it.copy(text = text, problem = null, refusal = null) }

    fun save() {
        val current = state.value
        if (current.busy || !current.canSave) return
        val kind = current.kind ?: return
        val id = current.editedId
        // A social network left empty is cleared: the same as `Удалить`, so it asks the same question.
        if (id != null && kind.social && current.text.isBlank()) return askDelete()
        val value = when (val checked = MyContactInput.check(kind, current.text)) {
            is MyContactCheck.Valid -> checked.value
            is MyContactCheck.Invalid -> return state.update { it.copy(problem = checked.problem) }
        }
        if (id != null && value == current.original) return emit(MyContactEditorEvent.Closed)
        state.update { it.copy(saving = true, refusal = null) }
        viewModelScope.launch {
            finish(if (id == null) repository.add(kind, value) else repository.replace(id, value))
        }
    }

    fun askDelete() = state.update { if (it.editing && !it.busy) it.copy(confirmingDelete = true) else it }

    fun dismissDelete() = state.update { it.copy(confirmingDelete = false) }

    fun confirmDelete() {
        val id = state.value.editedId ?: return
        if (state.value.busy) return
        state.update { it.copy(confirmingDelete = false, deleting = true, refusal = null) }
        viewModelScope.launch { finish(repository.delete(id)) }
    }

    private fun emit(event: MyContactEditorEvent) {
        viewModelScope.launch { eventQueue.send(event) }
    }

    private fun finish(result: AppResult<MyContactsWrite>) {
        state.update { it.copy(saving = false, deleting = false) }
        when (result) {
            is AppResult.Failure -> emit(MyContactEditorEvent.Failed(result.error))
            is AppResult.Success -> when (val write = result.value) {
                is MyContactsWrite.Saved -> emit(MyContactEditorEvent.Closed)
                is MyContactsWrite.Rejected -> state.update { it.copy(refusal = write.text) }
                is MyContactsWrite.OldKept -> state.update { it.copy(oldKept = true) }
                MyContactsWrite.SignInRequired -> emit(MyContactEditorEvent.Failed(AppError.Unauthorized))
                MyContactsWrite.Unreadable -> state.update { it.copy(unreadable = true) }
            }
        }
    }
}
