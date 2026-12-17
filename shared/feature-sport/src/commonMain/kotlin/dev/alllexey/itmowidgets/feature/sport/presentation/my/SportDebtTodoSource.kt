package dev.alllexey.itmowidgets.feature.sport.presentation.my

import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.navigation.TabRequest
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.today.TodayTodo
import dev.alllexey.itmowidgets.core.today.TodayTodoSource
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportDebt
import dev.alllexey.itmowidgets.feature.sport.domain.repository.SportDataRepository
import dev.alllexey.itmowidgets.shared.feature.sport.SportPlurals
import dev.alllexey.itmowidgets.shared.feature.sport.SportStrings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The sport's part of `Нужно сделать`: `Закройте долг по физкультуре` while My ITMO's last debt answer has a debt,
 * read from the answer kept on the device only ([SportDataRepository.observeStoredSportDebt]), so it shows offline
 * and Сегодня sends nothing; the sport tab's refresh keeps the answer fresh. The demo keeps its answer in memory.
 * `Открыть` opens `Моё` of the Спорт tab.
 */
class SportDebtTodoSource(private val repository: SportDataRepository) : TodayTodoSource {

    override fun observe(): Flow<List<TodayTodo>> = repository.observeStoredSportDebt()
        .map { debt -> debt?.takeIf { it.hasDebt }?.let { listOf(todo(it)) }.orEmpty() }
        .distinctUntilChanged()

    private fun todo(debt: SportDebt) = TodayTodo(
        id = ID,
        icon = AppIcon.SPRINT,
        title = UiText.Res(SportStrings.sport_todo_debt_title),
        reason = SportStatusPresenter.points(
            debt.neededScore,
            whole = SportPlurals.sport_todo_debt_reason,
            fraction = SportStrings.sport_todo_debt_reason_fraction,
            none = SportStrings.sport_todo_debt_reason_plain,
        ),
        action = UiText.Res(SportStrings.sport_todo_debt_action),
        target = EntryRoute(AppTab.SPORT, request = TabRequest.SportMine),
    )

    private companion object {
        const val ID = "sport-debt"
    }
}
