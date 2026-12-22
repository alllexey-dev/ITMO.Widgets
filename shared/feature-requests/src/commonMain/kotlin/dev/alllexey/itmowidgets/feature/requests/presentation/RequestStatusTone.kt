package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.htmlText
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings

/** The pill's colour; [WITHDRAWN] is the student's own cancel, neither handled nor refused. Counts and cancellation use the domain rules, never a colour or office comment. */
enum class RequestStatusTone { PENDING, PROCESSED, REJECTED, WITHDRAWN }

// The list can say Обработана for both outcomes. Only a leading rejection statement is evidence of refusal.
private val rejection = Regex("""^Заявка[\s\p{Zs}]+отклонена(?:$|[\s\p{Zs}\p{Pd}.,:;!])""", RegexOption.IGNORE_CASE)

private val RequestDetails.tagTone: RequestStatusTone? get() = when (statusTag) {
    "rejected" -> RequestStatusTone.REJECTED
    "processed" -> RequestStatusTone.PROCESSED
    else -> null
}

private val String.labelTone: RequestStatusTone? get() = when (trim().lowercase()) {
    "отклонена" -> RequestStatusTone.REJECTED
    "обработана" -> RequestStatusTone.PROCESSED
    else -> null
}

private fun statusLabel(request: Request?, details: RequestDetails?): String =
    details?.status?.takeIf { it.isNotBlank() } ?: request?.statusName.orEmpty()

internal fun requestStatusTone(request: Request?, details: RequestDetails? = null): RequestStatusTone {
    details?.tagTone?.let { return it }
    val tone = statusLabel(request, details).labelTone
    return when {
        tone == RequestStatusTone.PROCESSED && request != null &&
            rejection.containsMatchIn(htmlText(request.notice)) -> RequestStatusTone.REJECTED
        tone != null -> tone
        details?.status.isNullOrBlank() && request?.isOpen == false -> RequestStatusTone.PROCESSED
        else -> RequestStatusTone.PENDING
    }
}

/** One visible, spoken outcome. Keep my.itmo's wording when it agrees with the sheet's machine tag. */
internal fun requestSheetStatus(request: Request?, details: RequestDetails?): UiText {
    val label = statusLabel(request, details)
    val tag = details?.tagTone
    return when {
        tag == null || label.labelTone == tag -> RequestsPresenter.status(label)
        request != null && request.statusName.labelTone == tag -> RequestsPresenter.status(request.statusName)
        tag == RequestStatusTone.REJECTED -> UiText.Res(RequestsStrings.requests_status_rejected)
        else -> UiText.Res(RequestsStrings.requests_status_processed)
    }
}
