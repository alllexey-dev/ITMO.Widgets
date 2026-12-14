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
    val isOpen: Boolean get() = RequestStatus.isOpen(status)
}

/**
 * What the app knows of my.itmo's numeric request statuses. my.itmo publishes no dictionary: the one value seen live
 * is 1, `Обработана` (the request sheet's tag `processed`); other numbers exist and differ by request type.
 *
 * A request is open while its status is not known to be final, so an unknown number counts as open rather than being
 * guessed done. The cost of an unknown final status (a rejected request, say) is a count one too high until its
 * number is added to [FINAL]; the other way round would hide a request the office has not handled yet.
 */
object RequestStatus {
    /** `Обработана`: the office has handled the request; checked live on every request of one account. */
    const val PROCESSED = 1

    /** Statuses known to be final. Add a number here only after it is seen live with a final tag. */
    private val FINAL = setOf(PROCESSED)

    fun isOpen(status: Int): Boolean = status !in FINAL
}

/**
 * The last successful answer from my.itmo and when it came: [requests] in my.itmo's order; the screen orders them
 * itself.
 */
data class RequestsAnswer(val requests: List<Request>, val fetchedAt: Instant) {
    /** The requests not known to be final ([RequestStatus.isOpen]): the number Профиль shows. */
    val openCount: Int get() = requests.count { it.isOpen }
}
