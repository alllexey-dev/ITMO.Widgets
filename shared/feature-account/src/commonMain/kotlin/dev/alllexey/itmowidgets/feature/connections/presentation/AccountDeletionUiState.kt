package dev.alllexey.itmowidgets.feature.connections.presentation

import dev.alllexey.itmowidgets.core.text.UiText

/**
 * The account deletion screen (`delete_title`): what goes and what stays, then the confirming ITMO.ID sign-in, one
 * last question and the answer. [step] is where the flow is; [notice] says why the last attempt ended without a
 * deletion; [busy] while a request runs (the button shows progress and nothing else can start).
 */
data class AccountDeletionUiState(
    val step: AccountDeletionStep = AccountDeletionStep.About,
    val notice: DeletionNotice? = null,
    val busy: Boolean = false,
)

sealed interface AccountDeletionStep {
    /** The facts and `delete_continue`. */
    data object About : AccountDeletionStep

    /** The official page over the screen; [busy] while its code is exchanged. */
    data class SigningIn(val url: String, val busy: Boolean = false) : AccountDeletionStep {
        override fun toString(): String = "SigningIn(busy=$busy)"
    }

    /** The last question (`delete_confirm_title`) over the facts. */
    data object Confirm : AccountDeletionStep

    /** Backend deleted the account; `delete_done_action`, like every way out of the screen, signs the phone out. */
    data object Deleted : AccountDeletionStep
}

/** A card above the button: [error] for a failure, neutral for the demo and «nothing to delete». */
data class DeletionNotice(val title: UiText, val text: UiText, val error: Boolean = true)
