package dev.alllexey.itmowidgets.feature.recap.presentation

/**
 * The card on Сегодня: [played] once the digits have gathered in this run of the app, [ahead] the address a web view
 * without a window opens to fetch the page's files; null when there is nothing to fetch.
 */
data class RecapCardUiState(
    val shown: Boolean = false,
    val played: Boolean = false,
    val ahead: String? = null,
)
