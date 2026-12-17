package dev.alllexey.itmowidgets.feature.finances.data.check

import dev.alllexey.itmowidgets.core.notification.AppNotificationChannels
import dev.alllexey.itmowidgets.core.notification.NotificationDestination
import dev.alllexey.itmowidgets.core.payments.check.PaymentsCheckPart
import dev.alllexey.itmowidgets.core.payments.check.PaymentsCheckState
import dev.alllexey.itmowidgets.core.payments.check.PaymentsNotice
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.finances.data.bell.NewPayout
import dev.alllexey.itmowidgets.feature.finances.data.bell.ScholarshipBellEvents
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipFeature
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipRepository
import dev.alllexey.itmowidgets.shared.feature.finances.FinancesStrings
import kotlinx.coroutines.flow.first

/**
 * The scholarship's part of the check `Общежитие и оплата`, on its channel and switch: nothing is ever left to pay,
 * so my.itmo is asked once a day, and each new Выплата in the bell is one notice, `Стипендия зачислена` over the date
 * and the amount, with a lock screen that shows the title only. The repository writes the bell events of every
 * refresh; the demo and a signed-out state never reach it from here.
 */
class ScholarshipCheckPart(
    private val repository: ScholarshipRepository,
    private val bell: ScholarshipBellEvents,
) : PaymentsCheckPart {

    override val feature: String = ScholarshipFeature.KEY

    /** Unused for reminders: the part has no Договоры; its notices name it themselves. */
    override val destination: NotificationDestination = NotificationDestination.Scholarship

    override suspend fun stored(): PaymentsCheckState? = repository.observe().first()?.let { answer ->
        PaymentsCheckState(
            fetchedAt = answer.fetchedAt,
            pending = false,
            contracts = emptyList(),
            notices = bell.observe().first().mapNotNull { event -> NewPayout.of(event)?.let { notice(event.id, it) } },
        )
    }

    override suspend fun refresh(): AppResult<Unit> = when (val result = repository.refresh()) {
        is AppResult.Success -> AppResult.Success(Unit)
        is AppResult.Failure -> result
    }

    private fun notice(key: String, payout: NewPayout): PaymentsNotice {
        val title = UiText.Res(FinancesStrings.scholarship_bell_title)
        return PaymentsNotice(
            key = key,
            slot = "${ScholarshipFeature.KEY}-payout-${payout.date}",
            title = title,
            text = payout.line(),
            publicTitle = title,
            destination = NotificationDestination.Scholarship,
            channel = AppNotificationChannels.DORMITORY_PAYMENTS,
        )
    }
}
