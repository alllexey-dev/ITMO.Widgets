package dev.alllexey.itmowidgets.feature.finances.presentation

import dev.alllexey.itmowidgets.core.payments.Money
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.finances.domain.Accrual
import dev.alllexey.itmowidgets.feature.finances.domain.AssignedScholarship
import dev.alllexey.itmowidgets.feature.finances.domain.Payout
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipAnswer
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipPeriod
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Synthetic `Стипендия` screens for the Android previews and the iOS snapshot tests, built by the same presenter as
 * the app. Today is 8 November 2026: this academic year has three Выплаты in September and October, the last one
 * with its Начисления unfolded, and the year before has three more.
 */
object ScholarshipSamples {
    private val now = Instant.parse("2026-11-08T09:00:00Z")

    /** The academic time standing at [now], 12:00 in Moscow. */
    private val time = object : AcademicTimeProvider {
        override val timeZone: TimeZone = TimeZone.of("Europe/Moscow")

        override fun today(): LocalDate = now.toLocalDateTime(timeZone).date

        override fun now(): Instant = now
    }

    private fun payout(date: LocalDate, vararg accruals: Pair<String, Double>) = Payout(
        date = date,
        amount = accruals.fold(Money.ZERO) { sum, (_, rubles) -> sum + Money.ofRubles(rubles) },
        accruals = accruals.map { (name, rubles) -> Accrual(name, Money.ofRubles(rubles)) },
    )

    private val thisYear = listOf(
        payout(LocalDate(2026, 10, 26), ACADEMIC to 3000.0, BONUS to 1321.5),
        payout(LocalDate(2026, 10, 5), SUPPORT to 5000.0),
        payout(LocalDate(2026, 9, 25), ACADEMIC to 3000.0),
    )

    private val lastYear = listOf(
        payout(LocalDate(2026, 6, 25), ACADEMIC to 3000.0),
        payout(LocalDate(2026, 5, 25), ACADEMIC to 3000.0),
        payout(LocalDate(2025, 12, 25), ACADEMIC to 2800.0),
    )

    /** This semester's academic scholarship and the next one's, which has no end yet. */
    private val assigned = AssignedScholarship(
        Money.ofRubles(3000.0),
        listOf(ScholarshipPeriod(LocalDate(2026, 9, 1), LocalDate(2027, 1, 31)), ScholarshipPeriod(LocalDate(2027, 2, 1), null)),
    )

    private fun shown(
        payouts: List<Payout>,
        assignments: List<AssignedScholarship>,
        failure: AppError? = null,
        age: Int = 0,
        pastYearsExpanded: Boolean = false,
    ) = ScholarshipPresenter.present(
        ScholarshipAnswer(payouts, assignments, now - age.hours),
        failure,
        refreshing = false,
        time = time,
        expanded = setOf("2026-10-26"),
        pastYearsExpanded = pastYearsExpanded,
    )

    /** The assigned scholarship, this year's months with the last Выплата unfolded, earlier years folded. */
    val shown: ScholarshipUiState = shown(thisYear + lastYear, listOf(assigned))

    /** Выплаты without any assigned scholarship (my.itmo may answer none), `Прошлые годы` unfolded. */
    val pastYears: ScholarshipUiState = shown(thisYear + lastYear, emptyList(), pastYearsExpanded = true)

    /** An assigned scholarship before its first Выплата. */
    val assignedOnly: ScholarshipUiState = shown(emptyList(), listOf(assigned))

    /** Offline: the stored answer from 2 hours ago. */
    val offline: ScholarshipUiState = shown(thisYear, listOf(assigned), AppError.Network, age = 2)

    val none: ScholarshipUiState = shown(emptyList(), emptyList())

    val failed: ScholarshipUiState = ScholarshipPresenter.present(null, AppError.Network, refreshing = false, time = time)

    val loading: ScholarshipUiState = ScholarshipUiState()

    private const val ACADEMIC = "Государственная академическая стипендия"
    private const val BONUS = "Надбавка за учебные достижения"
    private const val SUPPORT = "Материальная поддержка"
}
