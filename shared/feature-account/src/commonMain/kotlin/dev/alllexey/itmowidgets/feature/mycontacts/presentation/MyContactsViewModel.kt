package dev.alllexey.itmowidgets.feature.mycontacts.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContacts
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRead
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The screen `Мои контакты` (docs/features/my-contacts.md): the user's contacts as ISU holds them. [start] reads ISU
 * afresh each time the screen starts; a list already read stays on screen while it does. A change made in the editor
 * reaches the list through the repository's last read, so the list is always ISU's own state after the change.
 */
class MyContactsViewModel(private val repository: MyContactsRepository) : ViewModel() {
    private val state = MutableStateFlow(MyContactsUiState())
    val uiState: StateFlow<MyContactsUiState> = state.asStateFlow()
    private var request: Job? = null

    init {
        viewModelScope.launch {
            repository.contacts.filterNotNull().collect { contacts ->
                state.update { current ->
                    // A read that failed or found no session keeps saying so; a list replaces a list or the loading.
                    if (current.status is MyContactsStatus.Ready || current.status is MyContactsStatus.Loading && request?.isActive != true) {
                        current.copy(status = contacts.toStatus())
                    } else {
                        current
                    }
                }
            }
        }
    }

    /** Reads ISU again; a read in progress is joined. */
    fun start() {
        if (request?.isActive == true) return
        val known = repository.contacts.value
        state.update { it.copy(status = known?.toStatus() ?: MyContactsStatus.Loading) }
        request = viewModelScope.launch {
            val status = when (val read = repository.load()) {
                is AppResult.Success -> when (val value = read.value) {
                    is MyContactsRead.Ready -> value.contacts.toStatus()
                    MyContactsRead.SignInRequired -> MyContactsStatus.SignInRequired
                    MyContactsRead.Unreadable -> MyContactsStatus.Unreadable
                }
                is AppResult.Failure -> MyContactsStatus.Failed(read.error)
            }
            state.update { it.copy(status = status) }
        }
    }

    private fun MyContacts.toStatus(): MyContactsStatus.Ready =
        MyContactsStatus.Ready(contacts.map(MyContactRow::of), socialEditable)
}
