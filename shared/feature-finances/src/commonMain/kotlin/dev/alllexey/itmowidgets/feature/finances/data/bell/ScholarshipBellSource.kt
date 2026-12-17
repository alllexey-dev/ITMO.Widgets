package dev.alllexey.itmowidgets.feature.finances.data.bell

import dev.alllexey.itmowidgets.core.bell.BellItem
import dev.alllexey.itmowidgets.core.bell.BellKind
import dev.alllexey.itmowidgets.core.bell.BellSource
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.shared.feature.finances.FinancesStrings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The scholarship in the bell: `Стипендия зачислена` with the date and the amount, opening `Стипендия` over Сегодня. */
class ScholarshipBellSource(private val events: ScholarshipBellEvents) : BellSource {

    override fun observe(): Flow<List<BellItem>> = events.observe().map { list ->
        list.mapNotNull { event ->
            NewPayout.of(event)?.let { payout ->
                BellItem(
                    id = event.id,
                    kind = BellKind.PAYMENT,
                    at = event.seenAt,
                    title = UiText.Res(FinancesStrings.scholarship_bell_title),
                    text = payout.line(),
                    target = TARGET,
                )
            }
        }
    }

    private companion object {
        val TARGET = EntryRoute(AppTab.HOME, overlay = AppRoutes.Scholarship)
    }
}
