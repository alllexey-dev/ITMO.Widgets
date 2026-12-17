package dev.alllexey.itmowidgets.feature.finances.domain

import dev.alllexey.itmowidgets.core.payments.Money
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/**
 * The last successful scholarship answer from my.itmo and when it came: [payouts] every Выплата of the student's
 * history, newest first, one per payment date; [assignments] the scholarships assigned now. my.itmo may well answer
 * no assignment at all (its shape is known only from the site's code), so everything here works with payouts alone.
 */
data class ScholarshipAnswer(
    val payouts: List<Payout>,
    val assignments: List<AssignedScholarship>,
    val fetchedAt: Instant,
) {
    /** Something to show: a Выплата or an assigned scholarship. */
    val hasAnything: Boolean get() = payouts.isNotEmpty() || assignments.isNotEmpty()
}

/**
 * A Выплата: what my.itmo credited to the student's bank account on [date], [amount] in all, and the Начисления it
 * was made of ([accruals], my.itmo's order). The bank account is never kept: my.itmo sends it masked, and even so it
 * is not the app's business.
 */
data class Payout(val date: LocalDate, val amount: Money, val accruals: List<Accrual>)

/** One Начисление of a [Payout]: my.itmo's name of the accrual kind and its amount. */
data class Accrual(val name: String, val amount: Money)

/**
 * A scholarship assigned to the student: its [amount] (presumably per month; null when my.itmo gives none) and the
 * [periods] it is paid for, in my.itmo's order.
 */
data class AssignedScholarship(val amount: Money?, val periods: List<ScholarshipPeriod>)

/** One period of an [AssignedScholarship]; [end] null is open-ended, [start] null unknown. Never both null. */
data class ScholarshipPeriod(val start: LocalDate?, val end: LocalDate?)
