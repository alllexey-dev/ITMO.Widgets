package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.text.UiText

/**
 * The `Заявки и справки` screen (docs/features/requests.md). [open] is `2 в работе` under the title while a request is
 * not known to be final; [stale] is `Обновлено 2 ч назад` over the stored answer after a refresh failed; [refreshing]
 * a pull in flight.
 */
data class RequestsUiState(
    val content: RequestsContent = RequestsContent.Loading,
    val open: UiText? = null,
    val refreshing: Boolean = false,
    val stale: UiText? = null,
)

sealed interface RequestsContent {
    /** The first answer is on its way and none is stored. */
    data object Loading : RequestsContent

    /** Nothing stored and the refresh failed: [text] says why, the screen offers `Повторить`. */
    data class Failed(val text: UiText) : RequestsContent

    /** my.itmo lists no request of the student. */
    data object Empty : RequestsContent

    /** The requests, newest filed first. */
    data class Shown(val rows: List<RequestRow>) : RequestsContent
}

/**
 * One request: [name], [dates] (`Подана 12 ноября · обновлена 14 ноября`), [status] my.itmo's own label in a pill,
 * toned by [tone], and the office's [notice] in full, null without one. [id] names the request for the request sheet.
 */
data class RequestRow(
    val id: Long,
    val name: String,
    val dates: UiText,
    val status: UiText,
    val tone: RequestStatusTone,
    val notice: String?,
)
