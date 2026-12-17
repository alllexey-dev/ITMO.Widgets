package dev.alllexey.itmowidgets.feature.finances.data.demo

import dev.alllexey.itmowidgets.core.payments.Money
import dev.alllexey.itmowidgets.feature.finances.domain.Accrual
import dev.alllexey.itmowidgets.feature.finances.domain.AssignedScholarship
import dev.alllexey.itmowidgets.feature.finances.domain.Payout
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipAnswer
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipPeriod
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.minus

/**
 * The demo session's scholarship, synthetic and relative to [today] so it always looks current: the 25th of each of
 * the last four months with the academic scholarship, one of them with a one-time support payment, and the academic
 * scholarship assigned for the current semester. No request, no bell event, no notification.
 */
internal object DemoScholarship {

    fun answer(now: Instant, today: LocalDate): ScholarshipAnswer {
        val latest = LocalDate(today.year, today.month, PAY_DAY).let { if (it > today) it.minus(DatePeriod(months = 1)) else it }
        val payouts = (0 until MONTHS).map { back ->
            val date = latest.minus(DatePeriod(months = back))
            val accruals = listOfNotNull(
                Accrual(ACADEMIC, Money.ofRubles(ACADEMIC_RUBLES)),
                Accrual(SUPPORT, Money.ofRubles(SUPPORT_RUBLES)).takeIf { back == SUPPORT_MONTH },
            )
            Payout(date, accruals.fold(Money.ZERO) { sum, it -> sum + it.amount }, accruals)
        }
        return ScholarshipAnswer(payouts = payouts, assignments = listOf(semester(today)), fetchedAt = now)
    }

    /** The academic scholarship for the semester [today] is in: September to January, else February to August. */
    private fun semester(today: LocalDate): AssignedScholarship {
        val autumn = today.month >= Month.SEPTEMBER || today.month == Month.JANUARY
        val startYear = if (today.month == Month.JANUARY) today.year - 1 else today.year
        val period = if (autumn) {
            ScholarshipPeriod(LocalDate(startYear, Month.SEPTEMBER, 1), LocalDate(startYear + 1, Month.JANUARY, 31))
        } else {
            ScholarshipPeriod(LocalDate(today.year, Month.FEBRUARY, 1), LocalDate(today.year, Month.AUGUST, 31))
        }
        return AssignedScholarship(Money.ofRubles(ACADEMIC_RUBLES), listOf(period))
    }

    private const val PAY_DAY = 25
    private const val MONTHS = 4
    private const val SUPPORT_MONTH = 1
    private const val ACADEMIC = "Государственная академическая стипендия"
    private const val ACADEMIC_RUBLES = 3200.0
    private const val SUPPORT = "Материальная поддержка"
    private const val SUPPORT_RUBLES = 5000.0
}
