package dev.alllexey.itmowidgets.feature.debug.presentation

import dev.alllexey.itmowidgets.feature.debug.domain.BookingVerdict
import kotlinx.datetime.LocalDate

internal data class CoachCheckState(
    val today: LocalDate,
    val day: LocalDate = LocalDate.fromEpochDays(today.toEpochDays() - 1),
    val coach: String = "",
    val checking: Boolean = false,
    val verdict: BookingVerdict? = null,
    val elapsedMillis: Long = 0,
) {
    val editable: Boolean get() = !checking && verdict == null
    val canCheck: Boolean get() = editable && day < today && (coach.toLongOrNull() ?: 0) > 0
}
