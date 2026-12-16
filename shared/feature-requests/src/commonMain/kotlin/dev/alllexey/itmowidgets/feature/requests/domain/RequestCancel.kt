package dev.alllexey.itmowidgets.feature.requests.domain

import dev.alllexey.itmowidgets.core.result.AppError

/** The one cancel of an own request and what is known after it (docs/features/requests.md#cancel). */
sealed interface RequestCancelOutcome {
    /** My ITMO answered that it withdrew the request; the list is read again. */
    data object Cancelled : RequestCancelOutcome

    /** My ITMO refused with its own [text] (the office has handled the request, say): nothing changed. */
    data class Refused(val text: String) : RequestCancelOutcome {
        override fun toString(): String = "Refused"
    }

    /** Nothing was sent or nothing changed: the demo, the list not read before, no connection, a rejected session. */
    data class Failed(val error: AppError) : RequestCancelOutcome

    /**
     * The answer was lost (no connection or timeout during the cancel, a 5xx without a text, an unreadable answer):
     * the request may or may not be withdrawn. [check] is what a read of the own requests after it said.
     */
    data class Unconfirmed(val check: RequestCancelCheck) : RequestCancelOutcome
}

/** What the own requests say about a request after a cancel whose answer was lost. */
sealed interface RequestCancelCheck {
    /** The request is gone from the list: it was withdrawn. */
    data object Gone : RequestCancelCheck

    /** The request is in the list with the status label it had before: it was not withdrawn. */
    data object Unchanged : RequestCancelCheck

    /**
     * The request is in the list with another label, [status] as my.itmo writes it. my.itmo publishes no label for a
     * withdrawn request, so this does not tell whether the cancel went through.
     */
    data class Changed(val status: String) : RequestCancelCheck {
        override fun toString(): String = "Changed"
    }

    /** The list could not be read: [error]. Nobody can tell whether it was withdrawn. */
    data class Unknown(val error: AppError) : RequestCancelCheck
}
