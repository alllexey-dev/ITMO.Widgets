package dev.alllexey.itmowidgets.feature.sport.presentation.my

import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.navigation.TabRequest
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.today.TodayTodo
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportDebt
import dev.alllexey.itmowidgets.feature.sport.presentation.FakeSportDataRepository
import dev.alllexey.itmowidgets.shared.feature.sport.SportPlurals
import dev.alllexey.itmowidgets.shared.feature.sport.SportStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class SportDebtTodoSourceTest {

    private val data = FakeSportDataRepository()
    private val source = SportDebtTodoSource(data)

    @Test
    fun aKeptDebtIsAThingToDoThatOpensMine() = runTest {
        data.storedDebt.value = SportDebt(hasDebt = true, neededScore = 20.0, specialAttempts = 2)

        assertEquals(
            listOf(
                TodayTodo(
                    id = "sport-debt",
                    icon = AppIcon.SPRINT,
                    title = UiText.Res(SportStrings.sport_todo_debt_title),
                    reason = UiText.Plural(SportPlurals.sport_todo_debt_reason, 20, listOf(20)),
                    action = UiText.Res(SportStrings.sport_todo_debt_action),
                    target = EntryRoute(AppTab.SPORT, request = TabRequest.SportMine),
                ),
            ),
            source.observe().first(),
        )
    }

    @Test
    fun aDebtWithoutANumberStillShows() = runTest {
        data.storedDebt.value = SportDebt(hasDebt = true)

        assertEquals(UiText.Res(SportStrings.sport_todo_debt_reason_plain), source.observe().first().single().reason)
    }

    @Test
    fun noDebtOrNoAnswerYetIsNothingToDo() = runTest {
        assertEquals(emptyList(), source.observe().first())
        data.storedDebt.value = SportDebt(hasDebt = false)
        assertEquals(emptyList(), source.observe().first())
    }
}
