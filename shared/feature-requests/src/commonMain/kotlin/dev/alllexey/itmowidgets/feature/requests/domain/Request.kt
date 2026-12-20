package dev.alllexey.itmowidgets.feature.requests.domain

import kotlin.time.Instant

/**
 * One of the student's own Заявки as my.itmo lists it: [name] is the template's title (`Справка об обучении`),
 * [notice] the handling office's comment (empty without one, may run to a few hundred characters), [status] my.itmo's
 * number and [statusName] its own label for it (`Обработана`), shown as the server gives it. [templateId] is the
 * template the request was filed from, null when my.itmo omits it; the request sheet and a new request from the same
 * template will need it.
 */
data class Request(
    val id: Long,
    val name: String,
    val notice: String,
    val status: Int,
    val statusName: String,
    val templateId: Long?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** See [RequestStatus.isOpen]. */
    val isOpen: Boolean get() = RequestStatus.isOpen(status, statusName)
}

/**
 * my.itmo can list a rejected request as `Обработана` with a number other than [PROCESSED].
 * Match whole labels only. Unknown statuses stay open so a pending request is never hidden.
 */
object RequestStatus {
    const val PROCESSED = 1

    private val finalLabels = setOf("обработана", "отклонена")

    fun isOpen(status: Int, statusName: String): Boolean =
        status != PROCESSED && statusName.trim().lowercase() !in finalLabels
}

/**
 * The last successful answer from my.itmo and when it came: [requests] in my.itmo's order; the screen orders them
 * itself.
 */
data class RequestsAnswer(val requests: List<Request>, val fetchedAt: Instant) {
    /** The requests not known to be final ([RequestStatus.isOpen]): the number Профиль shows. */
    val openCount: Int get() = requests.count { it.isOpen }
}
