package dev.alllexey.itmowidgets.feature.sport.presentation.my

import dev.alllexey.itmowidgets.core.text.AppLanguage
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportAttempts
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportDebt
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportHealthGroup
import dev.alllexey.itmowidgets.shared.feature.sport.SportPlurals
import dev.alllexey.itmowidgets.shared.feature.sport.SportStrings
import kotlin.math.roundToLong

/** What a line of the status area under the ring of `Моё` is about; the platforms pick its icon by it. */
enum class SportStatusKind {
    /** `Долг: нужно 20 баллов`; opens the debt sheet. */
    DEBT,

    /** `Попыток записи: 13 из 25`. */
    ATTEMPTS,

    /** No attempts left, or My ITMO lets nobody sign up now. */
    ATTEMPTS_BLOCKED,

    /** The health group as the server words it. */
    HEALTH_GROUP,
}

/**
 * One line of the status area: [title] over an optional [subtitle]; [alert] draws it in the error tone, the tone of a
 * condition that blocks (the lesson sheet's `SportCheckState.NO`). Only a [SportStatusKind.DEBT] line is a target.
 */
data class SportStatusLineUi(
    val kind: SportStatusKind,
    val title: UiText,
    val subtitle: UiText? = null,
    val alert: Boolean = false,
) {
    val opensDebt: Boolean get() = kind == SportStatusKind.DEBT
}

/**
 * The debt sheet: [points] (`Чтобы закрыть долг, нужно набрать 20 баллов`, or that My ITMO names no number), the
 * special [attempts] when the server sends them, and [howTo], that visits work the debt off.
 */
data class SportDebtSheetUi(
    val points: UiText,
    val attempts: UiText?,
    val howTo: UiText,
)

/** The status area of `Моё` and the debt's texts; a part whose data is missing or failed is left out. */
object SportStatusPresenter {

    /** The debt first, then the attempts, then the health group; empty when nothing is known. */
    fun lines(attempts: SportAttempts?, debt: SportDebt?, health: SportHealthGroup?): List<SportStatusLineUi> = listOfNotNull(
        debt?.takeIf { it.hasDebt }?.let(::debtLine),
        attempts?.let(::attemptsLine),
        health?.name?.trim()?.takeIf { it.isNotEmpty() }?.let { SportStatusLineUi(SportStatusKind.HEALTH_GROUP, UiText.Dynamic(it)) },
    )

    /** The sheet of [debt]; null without a debt. */
    fun debtSheet(debt: SportDebt?): SportDebtSheetUi? {
        if (debt?.hasDebt != true) return null
        return SportDebtSheetUi(
            points = points(
                debt.neededScore,
                whole = SportPlurals.sport_debt_points,
                fraction = SportStrings.sport_debt_points_fraction,
                none = SportStrings.sport_debt_points_unknown,
            ),
            attempts = debt.specialAttempts?.let { UiText.Res(SportStrings.sport_debt_attempts, listOf(it)) },
            howTo = UiText.Res(SportStrings.sport_debt_how),
        )
    }

    /**
     * The line under the sign-up action of the lesson sheet: that signing up spends an attempt and how many are left;
     * null without a known counter.
     */
    fun signUpNote(attempts: SportAttempts?): UiText? {
        val known = attempts?.takeIf { it.total > 0 } ?: return null
        return if (known.free <= 0) {
            UiText.Res(SportStrings.sport_sheet_attempt_note_none)
        } else {
            UiText.Plural(SportPlurals.sport_sheet_attempt_note, known.free, listOf(known.free, known.total))
        }
    }

    /**
     * [score] points as a plural text of [whole] when it is whole, else in the app language with up to two fraction
     * digits through [fraction] (`20,5 балла`); [none] without a number.
     */
    fun points(score: Double?, whole: String, fraction: String, none: String): UiText {
        val value = score?.takeIf { it.isFinite() && it > 0 && it < Int.MAX_VALUE } ?: return UiText.Res(none)
        val hundredths = (value * HUNDRED).roundToLong()
        if (hundredths % HUNDRED == 0L) {
            val count = (hundredths / HUNDRED).toInt()
            return UiText.Plural(whole, count, listOf(count))
        }
        return UiText.Res(fraction, listOf(formatFraction(hundredths)))
    }

    /** [hundredths] with at most two fraction digits, trailing zeros dropped: `12,5`, `12,25`. */
    internal fun formatFraction(hundredths: Long, language: AppLanguage = AppLanguage.current): String {
        val rest = (hundredths % HUNDRED).toString().padStart(2, '0').trimEnd('0')
        return "${hundredths / HUNDRED}${language.decimalSeparator}$rest"
    }

    private const val HUNDRED = 100L

    private fun debtLine(debt: SportDebt) = SportStatusLineUi(
        kind = SportStatusKind.DEBT,
        title = points(
            debt.neededScore,
            whole = SportPlurals.sport_status_debt,
            fraction = SportStrings.sport_status_debt_fraction,
            none = SportStrings.sport_debt_title,
        ),
        subtitle = UiText.Res(SportStrings.sport_status_debt_more),
        alert = true,
    )

    /** Hidden with no counter (a total of 0); the attempts say so when none are left or My ITMO closes sign-up. */
    private fun attemptsLine(attempts: SportAttempts): SportStatusLineUi? {
        if (attempts.total <= 0) return null
        val counter = UiText.Res(SportStrings.sport_status_attempts, listOf(attempts.free.coerceAtLeast(0), attempts.total))
        return when {
            attempts.free <= 0 -> SportStatusLineUi(
                SportStatusKind.ATTEMPTS_BLOCKED,
                UiText.Res(SportStrings.sport_status_attempts_none),
                UiText.Res(SportStrings.sport_status_attempts_used, listOf(attempts.used, attempts.total)),
                alert = true,
            )
            !attempts.canSignIn -> SportStatusLineUi(
                SportStatusKind.ATTEMPTS_BLOCKED,
                UiText.Res(SportStrings.sport_status_sign_closed),
                counter,
                alert = true,
            )
            else -> SportStatusLineUi(SportStatusKind.ATTEMPTS, counter)
        }
    }
}
