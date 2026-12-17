package dev.alllexey.itmowidgets.feature.sport.presentation.my

import dev.alllexey.itmowidgets.core.text.AppLanguage
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportAttempts
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportDebt
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportHealthGroup
import dev.alllexey.itmowidgets.shared.feature.sport.SportPlurals
import dev.alllexey.itmowidgets.shared.feature.sport.SportStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SportStatusPresenterTest {

    private val attempts = SportAttempts(total = 25, used = 12, free = 13, canSignIn = true)
    private val group = SportHealthGroup("Основная группа здоровья")

    @Test
    fun theAttemptsAreFreeOfTotalAndTheGroupIsAsTheServerWordsIt() {
        assertEquals(
            listOf(
                SportStatusLineUi(SportStatusKind.ATTEMPTS, UiText.Res(SportStrings.sport_status_attempts, listOf(13, 25))),
                SportStatusLineUi(SportStatusKind.HEALTH_GROUP, UiText.Dynamic("Основная группа здоровья")),
            ),
            SportStatusPresenter.lines(attempts, SportDebt(hasDebt = false), group),
        )
    }

    @Test
    fun noAttemptsLeftSaysSoInTheErrorTone() {
        val line = SportStatusPresenter.lines(attempts.copy(used = 25, free = 0), null, null).single()

        assertEquals(SportStatusKind.ATTEMPTS_BLOCKED, line.kind)
        assertEquals(UiText.Res(SportStrings.sport_status_attempts_none), line.title)
        assertEquals(UiText.Res(SportStrings.sport_status_attempts_used, listOf(25, 25)), line.subtitle)
        assertTrue(line.alert)
    }

    @Test
    fun aClosedSignUpSaysSoAndKeepsTheCounterUnderIt() {
        val line = SportStatusPresenter.lines(attempts.copy(canSignIn = false), null, null).single()

        assertEquals(SportStatusKind.ATTEMPTS_BLOCKED, line.kind)
        assertEquals(UiText.Res(SportStrings.sport_status_sign_closed), line.title)
        assertEquals(UiText.Res(SportStrings.sport_status_attempts, listOf(13, 25)), line.subtitle)
        assertTrue(line.alert)
    }

    @Test
    fun aMissingCounterABlankGroupAndUnknownPartsAreHidden() {
        assertEquals(emptyList(), SportStatusPresenter.lines(SportAttempts(0, 0, 0, canSignIn = false), null, SportHealthGroup("  ")))
        assertEquals(emptyList(), SportStatusPresenter.lines(null, null, null))
    }

    @Test
    fun aDebtComesFirstInTheErrorToneAndOpensItsSheet() {
        val lines = SportStatusPresenter.lines(attempts, SportDebt(hasDebt = true, neededScore = 20.0, specialAttempts = 2), group)

        val debt = lines.first()
        assertEquals(SportStatusKind.DEBT, debt.kind)
        assertEquals(UiText.Plural(SportPlurals.sport_status_debt, 20, listOf(20)), debt.title)
        assertEquals(UiText.Res(SportStrings.sport_status_debt_more), debt.subtitle)
        assertTrue(debt.alert)
        assertTrue(debt.opensDebt)
        assertEquals(listOf(SportStatusKind.DEBT, SportStatusKind.ATTEMPTS, SportStatusKind.HEALTH_GROUP), lines.map { it.kind })
    }

    @Test
    fun aFractionalScoreKeepsItsFractionAndNoScoreKeepsTheLine() {
        val language = AppLanguage.current
        AppLanguage.select("ru")
        try {
            assertEquals(
                UiText.Res(SportStrings.sport_status_debt_fraction, listOf("12,5")),
                SportStatusPresenter.lines(null, SportDebt(hasDebt = true, neededScore = 12.5), null).single().title,
            )
            assertEquals(
                UiText.Res(SportStrings.sport_debt_title),
                SportStatusPresenter.lines(null, SportDebt(hasDebt = true), null).single().title,
            )
        } finally {
            AppLanguage.select(language.tag)
        }
    }

    @Test
    fun pointsAreWholeWithoutDecimalsAndAFractionHasAtMostTwoDigits() {
        assertEquals(UiText.Plural("w", 20, listOf(20)), SportStatusPresenter.points(20.0, "w", "f", "n"))
        assertEquals(UiText.Plural("w", 20, listOf(20)), SportStatusPresenter.points(20.001, "w", "f", "n"))
        assertEquals(UiText.Res("n"), SportStatusPresenter.points(null, "w", "f", "n"))
        assertEquals(UiText.Res("n"), SportStatusPresenter.points(0.0, "w", "f", "n"))
        assertEquals("12.25", SportStatusPresenter.formatFraction(1225, AppLanguage.ENGLISH))
        assertEquals("12,5", SportStatusPresenter.formatFraction(1250, AppLanguage.RUSSIAN))
    }

    @Test
    fun theDebtSheetNamesThePointsTheSpecialAttemptsAndHowToWorkItOff() {
        assertEquals(
            SportDebtSheetUi(
                points = UiText.Plural(SportPlurals.sport_debt_points, 20, listOf(20)),
                attempts = UiText.Res(SportStrings.sport_debt_attempts, listOf(2)),
                howTo = UiText.Res(SportStrings.sport_debt_how),
            ),
            SportStatusPresenter.debtSheet(SportDebt(hasDebt = true, neededScore = 20.0, specialAttempts = 2)),
        )
        val plain = SportStatusPresenter.debtSheet(SportDebt(hasDebt = true))!!
        assertEquals(UiText.Res(SportStrings.sport_debt_points_unknown), plain.points)
        assertNull(plain.attempts)
        assertNull(SportStatusPresenter.debtSheet(SportDebt(hasDebt = false)))
        assertNull(SportStatusPresenter.debtSheet(null))
    }

    @Test
    fun theSignUpNoteSaysAnAttemptIsSpentAndHowManyAreLeft() {
        assertEquals(
            UiText.Plural(SportPlurals.sport_sheet_attempt_note, 13, listOf(13, 25)),
            SportStatusPresenter.signUpNote(attempts),
        )
        assertEquals(UiText.Res(SportStrings.sport_sheet_attempt_note_none), SportStatusPresenter.signUpNote(attempts.copy(free = 0)))
        assertNull(SportStatusPresenter.signUpNote(null))
        assertNull(SportStatusPresenter.signUpNote(SportAttempts(0, 0, 0, canSignIn = true)))
    }
}
