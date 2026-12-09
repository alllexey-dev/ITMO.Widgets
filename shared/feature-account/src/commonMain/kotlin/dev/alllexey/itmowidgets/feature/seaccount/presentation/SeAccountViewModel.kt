package dev.alllexey.itmowidgets.feature.seaccount.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountAccess
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The sheet `Учётная запись ВТ`: the login and the password of the VT department's services (hidden until the user
 * shows it). Every [start] reads se.ifmo.ru afresh and shows loading until it answers; no earlier answer stays on
 * screen, so a failed read is an error, never an old password. The password lives only in this state.
 */
class SeAccountViewModel(private val repository: SeAccountRepository) : ViewModel() {
    private val state = MutableStateFlow(SeAccountUiState())
    val uiState: StateFlow<SeAccountUiState> = state.asStateFlow()
    private var request: Job? = null

    /** Reads se.ifmo.ru again; a read in progress is joined. */
    fun start() {
        if (request?.isActive == true) return
        state.update { it.copy(status = SeAccountStatus.Loading) }
        request = viewModelScope.launch {
            val status = repository.load().toStatus()
            state.update { it.copy(status = status) }
        }
    }

    fun togglePassword() = state.update { it.copy(passwordShown = !it.passwordShown) }

    private fun AppResult<SeAccountAccess>.toStatus(): SeAccountStatus = when (this) {
        is AppResult.Success -> when (val access = value) {
            is SeAccountAccess.Ready -> SeAccountStatus.Ready(access.credentials)
            SeAccountAccess.NoAccount -> SeAccountStatus.NoAccount
            SeAccountAccess.SignInRequired -> SeAccountStatus.SignInRequired
        }
        is AppResult.Failure -> SeAccountStatus.Failed(error)
    }
}
