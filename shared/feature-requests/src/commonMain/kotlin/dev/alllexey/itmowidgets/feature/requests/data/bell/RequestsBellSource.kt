package dev.alllexey.itmowidgets.feature.requests.data.bell

import dev.alllexey.itmowidgets.core.bell.BellEvent
import dev.alllexey.itmowidgets.core.bell.BellItem
import dev.alllexey.itmowidgets.core.bell.BellKind
import dev.alllexey.itmowidgets.core.bell.BellSource
import dev.alllexey.itmowidgets.core.navigation.EntryRouteParser
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The requests in the bell: the request's name with my.itmo's status label `было` and `стало`, opening the request's
 * sheet over Сегодня.
 */
class RequestsBellSource(private val events: RequestsBellEvents) : BellSource {

    override fun observe(): Flow<List<BellItem>> = events.observe().map { list -> list.mapNotNull(::item) }

    private fun item(event: BellEvent): BellItem? {
        val change = RequestStatusChange.of(event) ?: return null
        return BellItem(
            id = event.id,
            kind = BellKind.REQUEST,
            at = event.seenAt,
            title = change.title,
            was = change.was.takeIf { it.isNotEmpty() }?.let(UiText::Dynamic) ?: UiText.Res(RequestsStrings.requests_status_unknown),
            now = UiText.Dynamic(change.now),
            target = EntryRouteParser.requestRoute(change.requestId),
        )
    }
}

/** A [RequestsBellEvents.STATUS_CHANGED] event read back; null for another type or a malformed one. */
internal data class RequestStatusChange(val requestId: Long, val name: String, val was: String, val now: String) {

    /** The request's name, `Заявка` when my.itmo gave none. */
    val title: UiText get() = name.takeIf { it.isNotEmpty() }?.let(UiText::Dynamic) ?: UiText.Res(RequestsStrings.requests_sheet_title)

    companion object {
        fun of(event: BellEvent): RequestStatusChange? {
            if (event.type != RequestsBellEvents.STATUS_CHANGED || event.values.size != 4) return null
            val (id, name, was, now) = event.values
            return RequestStatusChange(id.toLongOrNull()?.takeIf { it > 0 } ?: return null, name, was, now)
        }
    }
}
