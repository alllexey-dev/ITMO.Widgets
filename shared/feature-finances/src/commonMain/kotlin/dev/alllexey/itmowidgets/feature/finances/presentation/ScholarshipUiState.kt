package dev.alllexey.itmowidgets.feature.finances.presentation

import dev.alllexey.itmowidgets.core.text.UiText

/**
 * The `Стипендия` screen (docs/features/finances.md#scholarship). [stale] is `Обновлено 2 ч назад` over the stored
 * answer after a refresh failed; [refreshing] a pull in flight.
 */
data class ScholarshipUiState(
    val content: ScholarshipContent = ScholarshipContent.Loading,
    val refreshing: Boolean = false,
    val stale: UiText? = null,
)

sealed interface ScholarshipContent {
    /** The first answer is on its way and none is stored. */
    data object Loading : ScholarshipContent

    /** Nothing stored and the refresh failed: [text] says why, the screen offers `Повторить`. */
    data class Failed(val text: UiText) : ScholarshipContent

    /** my.itmo knows no Выплата and no assigned scholarship. */
    data object Empty : ScholarshipContent

    /**
     * [assigned] the assigned scholarships (none is no section), [months] the Выплаты of the shown academic year by
     * month, newest first, and [pastYears] the earlier years folded into `Прошлые годы` (null without any).
     * [noPayouts] says `Выплат пока не было` under an assigned scholarship before its first Выплата.
     */
    data class Shown(
        val assigned: List<AssignedCard>,
        val months: List<PayoutMonth>,
        val pastYears: PayoutPastYears?,
        val noPayouts: Boolean,
    ) : ScholarshipContent
}

/** An assigned scholarship: [amount] or `Сумма не указана`, and its [periods], one line each. */
data class AssignedCard(val id: String, val amount: UiText, val periods: List<UiText>)

/** One month, `Ноябрь 2026`, with the [total] of its [payouts], newest first. */
data class PayoutMonth(val id: String, val title: UiText, val total: UiText, val payouts: List<PayoutRow>)

/**
 * One Выплата: its [date], [amount] and, while [expanded], its Начисления in [accruals]. [state] is `развёрнуто` or
 * `свёрнуто` for a screen reader; [id] is what `ScholarshipViewModel.togglePayout` takes.
 */
data class PayoutRow(
    val id: String,
    val date: UiText,
    val amount: UiText,
    val expanded: Boolean,
    val state: UiText,
    val accruals: List<AccrualLine>,
)

/** One Начисление of a Выплата: my.itmo's name and its amount. */
data class AccrualLine(val name: UiText, val amount: UiText)

/** `Прошлые годы`: [years] newest first, shown while [expanded]; [state] says which for a screen reader. */
data class PayoutPastYears(val expanded: Boolean, val state: UiText, val years: List<PayoutYear>)

/** One earlier academic year, `2025/2026 учебный год`, with its months. */
data class PayoutYear(val title: UiText, val months: List<PayoutMonth>)
