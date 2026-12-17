package dev.alllexey.itmowidgets.feature.finances.data

import dev.alllexey.itmoapi.myitmo.finances.ScholarshipAssignment
import dev.alllexey.itmoapi.myitmo.finances.ScholarshipPayout
import dev.alllexey.itmoapi.myitmo.finances.ScholarshipPayoutItem
import dev.alllexey.itmowidgets.core.payments.Money
import dev.alllexey.itmowidgets.feature.finances.domain.Accrual
import dev.alllexey.itmowidgets.feature.finances.domain.AssignedScholarship
import dev.alllexey.itmowidgets.feature.finances.domain.Payout
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipAnswer
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipPeriod
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/**
 * my.itmo's payout history as kept: one Выплата per payment date (two entries of one date add up), newest first. The
 * amount is what reached the bank account (`income`), or the sum of the Начисления when my.itmo lists no income. The
 * Начисления are `income_details`, or the income items themselves when my.itmo gives no breakdown, so a Выплата
 * always says what it was. The masked bank account and the accounting comment are dropped here and never stored. An
 * entry without a date (MyItmoApi's 1970 fallback) or without any amount is no Выплата.
 */
internal fun List<ScholarshipPayout>.storedPayouts(): List<StoredPayout> = filter { it.paymentDate != NO_DATE }
    .groupBy { it.paymentDate }
    .mapNotNull { (date, entries) ->
        val income = entries.flatMap { it.payment.income }
        val details = entries.flatMap { it.payment.incomeDetails }
        if (income.isEmpty() && details.isEmpty()) return@mapNotNull null
        StoredPayout(
            date = date,
            kopecks = (income.ifEmpty { details }).sumOf { it.kopecks() },
            accruals = (details.ifEmpty { income }).map { StoredAccrual(it.itemName.trim(), it.kopecks()) },
        )
    }
    .sortedByDescending { it.date }

/** The assigned scholarships as kept; one with neither an amount nor a dated period says nothing and is dropped. */
internal fun List<ScholarshipAssignment>.storedAssignments(): List<StoredAssignment> = mapNotNull { assignment ->
    val periods = assignment.paymentItems
        .filter { it.dateStart != null || it.dateEnd != null }
        .map { StoredPeriod(it.dateStart, it.dateEnd) }
    val kopecks = assignment.sum?.let { Money.ofRubles(it).kopecks }
    if (kopecks == null && periods.isEmpty()) null else StoredAssignment(kopecks, periods)
}

internal fun StoredScholarship.toAnswer() = ScholarshipAnswer(
    payouts = payouts.map { payout ->
        Payout(payout.date, Money(payout.kopecks), payout.accruals.map { Accrual(it.name, Money(it.kopecks)) })
    },
    assignments = assignments.map { assignment ->
        AssignedScholarship(assignment.kopecks?.let(::Money), assignment.periods.map { ScholarshipPeriod(it.start, it.end) })
    },
    fetchedAt = Instant.fromEpochMilliseconds(fetchedAt),
)

private fun ScholarshipPayoutItem.kopecks(): Long = Money.ofRubles(sum).kopecks

/** MyItmoApi's `paymentDate` when the wire has none. */
private val NO_DATE = LocalDate(1970, 1, 1)
