package dev.alllexey.itmowidgets.feature.seaccount.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeCredentials
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeServices

/** The sheet `Учётная запись ВТ`: where reading se.ifmo.ru stands and its credentials (the password hidden until shown). */
data class SeAccountUiState(
    val passwordShown: Boolean = false,
    val status: SeAccountStatus = SeAccountStatus.Loading,
) {
    val site: String get() = SeServices.SITE
    val sshPort: Int get() = SeServices.HELIOS_PORT

    /** The credentials of this read of se.ifmo.ru; none while it is in progress or after it failed. */
    val credentials: SeCredentials? get() = (status as? SeAccountStatus.Ready)?.credentials
}

sealed interface SeAccountStatus {
    /** se.ifmo.ru is being read. */
    data object Loading : SeAccountStatus

    /** se.ifmo.ru answered with the credentials. */
    data class Ready(val credentials: SeCredentials) : SeAccountStatus

    /** The user has no account: it is issued to students of the VT department. */
    data object NoAccount : SeAccountStatus

    /** The phone has no ITMO.ID session for the page; `Войти через ITMO.ID` signs in and the sheet starts again. */
    data object SignInRequired : SeAccountStatus

    /** Reading se.ifmo.ru failed; a retry reads it again. */
    data class Failed(val error: AppError) : SeAccountStatus
}
