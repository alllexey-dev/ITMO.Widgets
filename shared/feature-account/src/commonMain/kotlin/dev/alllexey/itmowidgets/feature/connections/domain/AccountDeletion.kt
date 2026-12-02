package dev.alllexey.itmowidgets.feature.connections.domain

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult

/**
 * Deletes the ITMO.Widgets account from the app (Backend `DELETE /api/users/me`). Backend takes only a recent
 * ITMO.ID sign-in, so the deletion is confirmed by a fresh one: the user signs in again on the official page
 * ([begin], [finish]), and the call goes with that sign-in's access token ([delete]).
 */
interface AccountDeletion {

    /** A new page for the confirming sign-in; [AppError.DemoUnavailable] in the demo session. */
    suspend fun begin(): AppResult<DeletionSignIn>

    /** The callback the page caught: the code is exchanged, and the tokens must name the phone's own ISU. */
    suspend fun finish(page: DeletionSignIn, callbackUrl: String): DeletionSignInResult

    /**
     * Deletes the account with [signIn]'s token and ends that sign-in's session whatever the answer. After
     * [DeletionResult.Deleted] and [DeletionResult.NoAccount] the custom-services opt-in is off; signing the phone
     * out is the caller's next step. Runs to the end even when the caller is cancelled.
     */
    suspend fun delete(signIn: FreshSignIn): DeletionResult

    /** Ends [signIn]'s session without deleting anything (the user cancelled the last confirmation). */
    suspend fun discard(signIn: FreshSignIn)
}

/** The official ITMO.ID page that confirms a deletion. Holds PKCE secrets, so [toString] is redacted. */
interface DeletionSignIn {
    val url: String

    fun isCallback(url: String): Boolean
}

/** A fresh ITMO.ID sign-in of the phone's own account, kept in memory only; [toString] is redacted. */
interface FreshSignIn

sealed interface DeletionSignInResult {
    class Confirmed(val signIn: FreshSignIn) : DeletionSignInResult

    /** The tokens name another ISU; that session is already ended and nothing was sent to Backend. */
    data object OtherAccount : DeletionSignInResult

    data class Failed(val error: AppError) : DeletionSignInResult
}

sealed interface DeletionResult {
    /** Backend deleted the account. */
    data object Deleted : DeletionResult

    /** Backend has no account of this ISU (403 `not_enrolled`): there was nothing to delete. */
    data object NoAccount : DeletionResult

    /** Backend found the sign-in too old (403 `recent_sign_in_required`) or the token no longer valid (401). */
    data object SignInExpired : DeletionResult

    /**
     * Nothing was deleted as far as the app knows. [uncertain] when no clear answer came (no connection, a server
     * error, a broken success body): the account may be gone, and the next attempt tells.
     */
    data class Failed(val error: AppError, val uncertain: Boolean) : DeletionResult
}
