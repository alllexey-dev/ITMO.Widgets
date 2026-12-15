package dev.alllexey.itmowidgets.feature.requests.data.check

import dev.alllexey.itmowidgets.core.notification.AppNotificationChannels
import dev.alllexey.itmowidgets.core.notification.NotificationDestination
import dev.alllexey.itmowidgets.core.payments.check.PaymentsCheckPart
import dev.alllexey.itmowidgets.core.payments.check.PaymentsCheckState
import dev.alllexey.itmowidgets.core.payments.check.PaymentsNotice
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.data.bell.RequestStatusChange
import dev.alllexey.itmowidgets.feature.requests.data.bell.RequestsBellEvents
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsFeature
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsRepository
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.coroutines.flow.first

/**
 * The requests' part of the check `Общежитие и оплата`, on the channel `requests` with its own switch `Заявки и
 * справки`: a request not known to be final keeps the short cadence, and each status change in the bell is one
 * notice, the request's name over `Новый статус: <label>`, with a lock screen that names neither. The notices of one
 * request share a system notification, so its newer status replaces the older. The repository writes the bell events
 * of every refresh; the demo and a signed-out state never reach it from here.
 */
class RequestsCheckPart(
    private val repository: RequestsRepository,
    private val bell: RequestsBellEvents,
) : PaymentsCheckPart {

    override val feature: String = RequestsFeature.KEY

    /** Unused: the part has no Договоры, so no Платежи reminders; each notice names its own request. */
    override val destination: NotificationDestination = NotificationDestination.Request(0)

    override suspend fun stored(): PaymentsCheckState? = repository.observe().first()?.let { answer ->
        PaymentsCheckState(
            fetchedAt = answer.fetchedAt,
            pending = answer.openCount > 0,
            contracts = emptyList(),
            notices = bell.observe().first().mapNotNull { event ->
                RequestStatusChange.of(event)?.let { notice(event.id, it) }
            },
        )
    }

    override suspend fun refresh(): AppResult<Unit> = when (val result = repository.refresh()) {
        is AppResult.Success -> AppResult.Success(Unit)
        is AppResult.Failure -> result
    }

    private fun notice(key: String, change: RequestStatusChange) = PaymentsNotice(
        key = key,
        slot = "${RequestsFeature.KEY}-status-${change.requestId}",
        title = change.title,
        text = UiText.Res(RequestsStrings.requests_notification_status, listOf(change.now)),
        publicTitle = UiText.Res(RequestsStrings.requests_notification_public),
        destination = NotificationDestination.Request(change.requestId),
        channel = AppNotificationChannels.REQUESTS,
    )
}
