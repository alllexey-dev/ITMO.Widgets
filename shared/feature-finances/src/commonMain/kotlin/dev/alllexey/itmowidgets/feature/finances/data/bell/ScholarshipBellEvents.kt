package dev.alllexey.itmowidgets.feature.finances.data.bell

import dev.alllexey.itmowidgets.core.bell.BellEvent
import dev.alllexey.itmowidgets.core.bell.BellEventStore
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.payments.Money
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.PaymentTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipAnswer
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipFeature
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format

/**
 * The scholarship's bell events, `noBackup/scholarship_bell.json`: a Выплата whose payment date was not in the
 * previous stored answer, whoever asked (the screen, Профиль or the check `Общежитие и оплата`), one event per date.
 * The first answer is a baseline, so the history my.itmo returns on the first load records nothing; a date already
 * known records nothing again, even when its amount changed. An event holds the date and the amount; never an
 * account.
 */
class ScholarshipBellEvents internal constructor(file: AtomicTextFile, clock: Clock, dispatchers: AppDispatchers) :
    BellEventStore(file, clock, dispatchers) {

    constructor(directories: AppDirectories, clock: Clock, dispatchers: AppDispatchers) :
        this(AtomicTextFile(directories.noBackup / FILE_NAME), clock, dispatchers)

    suspend fun record(previous: ScholarshipAnswer?, current: ScholarshipAnswer) {
        if (previous != null) add(between(previous, current))
    }

    private fun between(previous: ScholarshipAnswer, current: ScholarshipAnswer): List<BellEvent> {
        val known = previous.payouts.mapTo(mutableSetOf()) { it.date }
        val at = current.fetchedAt.toEpochMilliseconds()
        return current.payouts.filter { it.date !in known }.map { payout ->
            BellEvent(
                id = "${ScholarshipFeature.KEY}:payout:${payout.date}",
                type = PAYOUT,
                at = at,
                values = listOf(payout.date.toString(), payout.amount.kopecks.toString()),
            )
        }
    }

    companion object {
        const val FILE_NAME = "scholarship_bell.json"

        /** Values: the payment date (ISO) and the amount in kopecks. */
        const val PAYOUT = "payout"
    }
}

/** A [ScholarshipBellEvents.PAYOUT] event read back; null for another type or a malformed one. */
internal data class NewPayout(val date: LocalDate, val amount: Money) {

    /** `25 ноября · 4 321,50 ₽`: the bell row's and the notification's text. */
    fun line(): UiText = PaymentTexts.line(listOf(UiText.Dynamic(date.format(DateTexts.DAY_MONTH)), PaymentTexts.money(amount)))

    companion object {
        fun of(event: BellEvent): NewPayout? {
            if (event.type != ScholarshipBellEvents.PAYOUT || event.values.size != 2) return null
            val (date, kopecks) = event.values
            return NewPayout(
                date = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null,
                amount = kopecks.toLongOrNull()?.let(::Money) ?: return null,
            )
        }
    }
}
