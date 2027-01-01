package dev.alllexey.itmowidgets.feature.recordbook.presentation

import dev.alllexey.itmowidgets.core.result.AppError

/** The BARS sign-in page: the callback is being exchanged, or the last attempt failed with [error]. */
data class BarsLoginUiState(val completing: Boolean = false, val error: AppError? = null) {

    /**
     * Whether a retry first clears the web store's cookies, so that another ITMO.ID account can sign in. Only a refused
     * sign-in needs that; after a network failure, or a page that did not open, the live ITMO.ID session stays.
     */
    val retryClearsCookies: Boolean get() = error != null && error != AppError.Network
}
