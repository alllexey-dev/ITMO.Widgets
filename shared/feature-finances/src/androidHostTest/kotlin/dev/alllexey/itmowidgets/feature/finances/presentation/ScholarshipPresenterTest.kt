package dev.alllexey.itmowidgets.feature.finances.presentation

import dev.alllexey.itmowidgets.core.payments.Money
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.finances.domain.Accrual
import dev.alllexey.itmowidgets.feature.finances.domain.AssignedScholarship
import dev.alllexey.itmowidgets.feature.finances.domain.Payout
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipAnswer
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipPeriod
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.finances.FinancesStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

/** The presenter's rules on domain answers alone. */
class ScholarshipPresenterTest {

    @Test
    fun severalPayoutsOfAMonthAddUpUnderItsHeaderNewestFirst() {
        val state = present(
            LocalDate(2026, 11, 8),
            payouts = listOf(payout(2026, 10, 5, 5000.0), payout(2026, 10, 26, 3000.0), payout(2026, 9, 25, 3000.0)),
        )

        val months = (state.content as ScholarshipContent.Shown).months
        assertEquals(listOf("2026-10", "2026-09"), months.map { it.id })
        assertEquals(UiText.Res(CoreStrings.payment_money, listOf("8\u00A0000")), months[0].total)
        assertEquals(listOf("2026-10-26", "2026-10-05"), months[0].payouts.map { it.id })
    }

    @Test
    fun beforeTheFirstPayoutOfTheYearTheLatestYearWithOneIsShownUnfolded() {
        val state = present(
            LocalDate(2026, 9, 10),
            payouts = listOf(payout(2026, 6, 25, 3000.0), payout(2025, 12, 25, 3000.0), payout(2025, 6, 25, 2500.0)),
        )

        val shown = state.content as ScholarshipContent.Shown
        assertEquals(listOf("2026-06", "2025-12"), shown.months.map { it.id })
        assertEquals(
            listOf(UiText.Res(CoreStrings.contract_academic_year, listOf("2024", "2025"))),
            shown.pastYears?.years?.map { it.title },
        )
    }

    @Test
    fun anotherCalendarYearsPayoutNamesItsYear() {
        val state = present(LocalDate(2027, 1, 20), payouts = listOf(payout(2026, 12, 25, 3000.0)))

        val row = (state.content as ScholarshipContent.Shown).months.single().payouts.single()
        assertEquals(UiText.Dynamic("25 декабря 2026"), row.date)
    }

    @Test
    fun anAssignedScholarshipWithoutAmountOrEndReadsSo() {
        val state = present(
            LocalDate(2026, 11, 8),
            assignments = listOf(
                AssignedScholarship(null, listOf(ScholarshipPeriod(null, LocalDate(2027, 1, 31)), ScholarshipPeriod(LocalDate(2027, 2, 1), null))),
            ),
        )

        val shown = state.content as ScholarshipContent.Shown
        assertEquals(
            AssignedCard(
                "assigned-0",
                UiText.Res(FinancesStrings.scholarship_assigned_no_amount),
                listOf(
                    UiText.Res(FinancesStrings.scholarship_period_until, listOf("31 января 2027")),
                    UiText.Res(FinancesStrings.scholarship_period_from, listOf("1 февраля 2027")),
                ),
            ),
            shown.assigned.single(),
        )
        assertEquals(emptyList(), shown.months)
        assertNull(shown.pastYears)
    }

    @Test
    fun anUnnamedAccrualIsAnAccrual() {
        val payout = Payout(LocalDate(2026, 10, 26), Money.ofRubles(100.0), listOf(Accrual(" ", Money.ofRubles(100.0))))
        val state = present(LocalDate(2026, 11, 8), payouts = listOf(payout), expanded = setOf("2026-10-26"))

        val line = (state.content as ScholarshipContent.Shown).months.single().payouts.single().accruals.single()
        assertEquals(UiText.Res(FinancesStrings.scholarship_accrual_unnamed), line.name)
    }

    @Test
    fun nothingAtAllIsTheEmptyScreen() {
        assertEquals(ScholarshipContent.Empty, present(LocalDate(2026, 11, 8)).content)
    }

    private fun payout(year: Int, month: Int, day: Int, rubles: Double) =
        Payout(LocalDate(year, month, day), Money.ofRubles(rubles), emptyList())

    private fun present(
        today: LocalDate,
        payouts: List<Payout> = emptyList(),
        assignments: List<AssignedScholarship> = emptyList(),
        expanded: Set<String> = emptySet(),
    ): ScholarshipUiState {
        val zone = TimeZone.of("Europe/Moscow")
        val now = today.atStartOfDayIn(zone)
        val time = object : AcademicTimeProvider {
            override val timeZone: TimeZone = zone

            override fun today(): LocalDate = today

            override fun now(): Instant = now
        }
        return ScholarshipPresenter.present(ScholarshipAnswer(payouts, assignments, now), null, false, time, expanded)
    }
}
