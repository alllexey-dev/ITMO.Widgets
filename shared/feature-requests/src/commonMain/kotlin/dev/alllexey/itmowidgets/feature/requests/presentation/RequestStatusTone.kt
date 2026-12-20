package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.text.htmlText
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails

/** Colour only. The label comes from my.itmo and the count uses Request.isOpen. */
enum class RequestStatusTone { PENDING, PROCESSED, REJECTED }

// The list can say Обработана for both outcomes. Only a leading rejection statement is evidence of refusal.
private val rejection = Regex("""^Заявка\s+отклонена(?:[\s.:!]|$)""", RegexOption.IGNORE_CASE)

internal fun requestStatusTone(request: Request?, details: RequestDetails? = null): RequestStatusTone {
    // The sheet has a machine tag. Prefer a known outcome over the cached list and its free-text notice.
    when (details?.statusTag) {
        "rejected" -> return RequestStatusTone.REJECTED
        "processed" -> return RequestStatusTone.PROCESSED
    }
    val label = (request?.statusName ?: details?.status).orEmpty().trim()
    return when {
        label.equals("Отклонена", ignoreCase = true) -> RequestStatusTone.REJECTED
        label.equals("Обработана", ignoreCase = true) && request != null &&
            rejection.containsMatchIn(htmlText(request.notice)) -> RequestStatusTone.REJECTED
        request?.isOpen == false -> RequestStatusTone.PROCESSED
        else -> RequestStatusTone.PENDING
    }
}
