package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.htmlText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.text.updatedAgo
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsAnswer
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

/** Builds every text of the `Заявки и справки` screen and its Профиль row, so Compose and SwiftUI only lay it out. */
internal object RequestsPresenter {

    /**
     * [answer] is the stored one (null before the first), [failure] the last refresh's error: with an answer it only
     * adds the age, without one it is the screen. [time] gives the Moscow calendar the dates are written in.
     */
    fun present(answer: RequestsAnswer?, failure: AppError?, refreshing: Boolean, time: AcademicTimeProvider): RequestsUiState {
        if (answer == null) {
            val content = failure?.let { RequestsContent.Failed(it.toUiText()) } ?: RequestsContent.Loading
            return RequestsUiState(content, refreshing = refreshing)
        }
        val rows = ordered(answer.requests).map { row(it, time) }
        return RequestsUiState(
            content = if (rows.isEmpty()) RequestsContent.Empty else RequestsContent.Shown(rows),
            open = openText(answer.openCount),
            refreshing = refreshing,
            stale = failure?.let { updatedAgo(answer.fetchedAt, time.now()) },
        )
    }

    /** `2 в работе`, null while every request is known to be final. */
    fun openText(count: Int): UiText? = if (count > 0) UiText.Res(RequestsStrings.requests_open_count, listOf(count)) else null

    /** Newest filed first; the same moment by the larger id, which my.itmo hands out in filing order. */
    fun ordered(requests: List<Request>): List<Request> =
        requests.sortedWith(compareByDescending<Request> { it.createdAt }.thenByDescending { it.id })

    private fun row(request: Request, time: AcademicTimeProvider) = RequestRow(
        id = request.id,
        name = request.name.trim(),
        dates = dates(request, time),
        status = status(request.statusName),
        tone = requestStatusTone(request),
        notice = notice(request),
    )

    /** `Подана 12 ноября`, or `Подана 1 декабря · обновлена 3 декабря` when my.itmo changed it on a later day. */
    fun dates(request: Request, time: AcademicTimeProvider): UiText {
        val today = time.today()
        val filed = request.createdAt.day(time)
        val updated = request.updatedAt.day(time)
        return if (updated > filed) {
            UiText.Res(RequestsStrings.requests_filed_updated, listOf(filed.text(today), updated.text(today)))
        } else {
            UiText.Res(RequestsStrings.requests_filed, listOf(filed.text(today)))
        }
    }

    /** my.itmo's own status label, `Статус не указан` without one. */
    fun status(label: String): UiText =
        label.trim().takeIf { it.isNotEmpty() }?.let(UiText::Dynamic) ?: UiText.Res(RequestsStrings.requests_status_unknown)

    /** The office's comment with character references decoded, null without one. */
    fun notice(request: Request): String? = htmlText(request.notice).takeIf { it.isNotEmpty() }

    private fun Instant.day(time: AcademicTimeProvider): LocalDate = toLocalDateTime(time.timeZone).date

    /** `12 ноября` this year, `12 ноября 2025` before. */
    private fun LocalDate.text(today: LocalDate): String =
        format(if (year == today.year) DateTexts.DAY_MONTH else DateTexts.DAY_MONTH_YEAR)
}
