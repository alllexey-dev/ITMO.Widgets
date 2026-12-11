package dev.alllexey.itmowidgets.feature.seaccount.domain

import dev.alllexey.itmowidgets.core.result.AppResult

/**
 * The services of the VT department one account opens (docs/features/se-account.md): the site `se.ifmo.ru`, where
 * labs are handed in, and the server `helios` over SSH.
 */
object SeServices {
    const val SITE = "se.ifmo.ru"
    const val HELIOS_HOST = "helios.cs.ifmo.ru"
    const val HELIOS_PORT = 2222
}

/** The login and the password of [SeServices]; never part of [toString]. */
data class SeCredentials(val login: String, val password: String) {
    /** The command that opens a shell on helios; it holds the login, never the password. */
    val sshCommand: String get() = "ssh $login@${SeServices.HELIOS_HOST} -p ${SeServices.HELIOS_PORT}"

    override fun toString(): String = "SeCredentials(redacted)"
}

/** What se.ifmo.ru says about the user's account. */
sealed interface SeAccountAccess {
    data class Ready(val credentials: SeCredentials) : SeAccountAccess

    /** The page shows no login and password: the account is issued to students of the VT department. */
    data object NoAccount : SeAccountAccess

    /** The page cannot be signed in without the user: the phone holds no ITMO.ID session (a refresh-token sign-in). */
    data object SignInRequired : SeAccountAccess
}

interface SeAccountRepository {
    /** Reads the account from se.ifmo.ru on every call; nothing is kept, so an old password is never an answer. */
    suspend fun load(): AppResult<SeAccountAccess>
}
