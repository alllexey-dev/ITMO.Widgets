package dev.alllexey.itmowidgets.feature.finances.presentation

import dev.alllexey.itmowidgets.core.payments.AcademicYear
import dev.alllexey.itmowidgets.core.payments.Money
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.PaymentTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.text.updatedAgo
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.finances.domain.AssignedScholarship
import dev.alllexey.itmowidgets.feature.finances.domain.Payout
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipAnswer
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipPeriod
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.finances.FinancesStrings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.format

/** Builds every text of the `Стипендия` screen, so Compose and SwiftUI only lay it out. */
internal object ScholarshipPresenter {

    /**
     * [answer] is the stored one (null before the first), [failure] the last refresh's error: with an answer it only
     * adds the age, without one it is the screen. [time] gives the Moscow day that picks the shown academic year;
     * [expanded] are the ids of the unfolded Выплаты, [pastYearsExpanded] unfolds `Прошлые годы`.
     *
     * The shown year is the current academic year, or the latest one with a Выплата when the current has none yet
     * (September before the first Выплата), so the screen never opens on a fold alone.
     */
    fun present(
        answer: ScholarshipAnswer?,
        failure: AppError?,
        refreshing: Boolean,
        time: AcademicTimeProvider,
        expanded: Set<String> = emptySet(),
        pastYearsExpanded: Boolean = false,
    ): ScholarshipUiState {
        if (answer == null) {
            val content = failure?.let { ScholarshipContent.Failed(it.toUiText()) } ?: ScholarshipContent.Loading
            return ScholarshipUiState(content, refreshing)
        }
        val stale = failure?.let { updatedAgo(answer.fetchedAt, time.now()) }
        if (!answer.hasAnything) return ScholarshipUiState(ScholarshipContent.Empty, refreshing, stale)
        val today = time.today()
        val byYear = answer.payouts.groupBy { AcademicYear.of(it.date) }
        val shownYear = AcademicYear.of(today).takeIf { it in byYear } ?: byYear.keys.maxOrNull()
        val (current, past) = byYear.entries.sortedByDescending { it.key }.partition { shownYear == null || it.key >= shownYear }
        return ScholarshipUiState(
            content = ScholarshipContent.Shown(
                assigned = answer.assignments.mapIndexed { index, it -> it.card(index) },
                months = current.flatMap { it.value }.months(today, expanded),
                pastYears = past.takeIf { it.isNotEmpty() }?.let { years ->
                    PayoutPastYears(
                        expanded = pastYearsExpanded,
                        state = foldState(pastYearsExpanded),
                        years = years.map { (year, payouts) -> PayoutYear(PaymentTexts.academicYear(year), payouts.months(today, expanded)) },
                    )
                },
                noPayouts = answer.payouts.isEmpty(),
            ),
            refreshing = refreshing,
            stale = stale,
        )
    }

    /** `25 ноября`; another calendar year than [today]'s adds the year. */
    private fun date(date: LocalDate, today: LocalDate): String =
        date.format(if (date.year == today.year) DateTexts.DAY_MONTH else DateTexts.DAY_MONTH_YEAR)

    private fun List<Payout>.months(today: LocalDate, expanded: Set<String>): List<PayoutMonth> =
        groupBy { YearMonth(it.date.year, it.date.month) }
            .entries
            .sortedByDescending { it.key }
            .map { (month, payouts) ->
                PayoutMonth(
                    id = month.toString(),
                    title = UiText.Dynamic(month.format(DateTexts.MONTH_YEAR).replaceFirstChar(Char::uppercaseChar)),
                    total = PaymentTexts.money(payouts.fold(Money.ZERO) { sum, it -> sum + it.amount }),
                    payouts = payouts.sortedByDescending { it.date }.map { it.row(today, it.date.toString() in expanded) },
                )
            }

    private fun Payout.row(today: LocalDate, expanded: Boolean) = PayoutRow(
        id = date.toString(),
        date = UiText.Dynamic(date(date, today)),
        amount = PaymentTexts.money(amount),
        expanded = expanded,
        state = foldState(expanded),
        accruals = if (expanded) {
            accruals.map { accrual ->
                AccrualLine(
                    name = accrual.name.takeIf { it.isNotBlank() }?.let(UiText::Dynamic) ?: UiText.Res(FinancesStrings.scholarship_accrual_unnamed),
                    amount = PaymentTexts.money(accrual.amount),
                )
            }
        } else {
            emptyList()
        },
    )

    private fun AssignedScholarship.card(index: Int) = AssignedCard(
        id = "assigned-$index",
        amount = amount?.let(PaymentTexts::money) ?: UiText.Res(FinancesStrings.scholarship_assigned_no_amount),
        periods = periods.map { it.text() },
    )

    /** `1 сентября 2026 - 31 января 2027`, `с 1 февраля 2027` or `по 31 января 2027`. */
    private fun ScholarshipPeriod.text(): UiText {
        val from = start?.format(DateTexts.DAY_MONTH_YEAR)
        val to = end?.format(DateTexts.DAY_MONTH_YEAR)
        return when {
            from != null && to != null -> UiText.Res(FinancesStrings.scholarship_period, listOf(from, to))
            from != null -> UiText.Res(FinancesStrings.scholarship_period_from, listOf(from))
            else -> UiText.Res(FinancesStrings.scholarship_period_until, listOf(to.orEmpty()))
        }
    }

    private fun foldState(expanded: Boolean) =
        UiText.Res(if (expanded) CoreStrings.contract_past_years_expanded else CoreStrings.contract_past_years_collapsed)
}
