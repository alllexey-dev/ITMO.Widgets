package dev.alllexey.itmowidgets.feature.finances.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import dev.alllexey.itmowidgets.designsystem.kit.ContractTestTags
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.finances.presentation.TuitionContent
import dev.alllexey.itmowidgets.feature.finances.presentation.TuitionSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertNoTextOverflow
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class TuitionScreenTest {

    @Test
    fun everyStateKeepsTouchTargets() = runComposeUiTest {
        var state by mutableStateOf(TuitionSamples.onTime)
        setContent { ItmoTheme { TuitionScreen(state, TuitionActions()) } }

        for (value in listOf(
            TuitionSamples.debt, TuitionSamples.pastYears, TuitionSamples.offline, TuitionSamples.none,
            TuitionSamples.failed, TuitionSamples.loading,
        )) {
            state = value
            waitForIdle()
            assertTouchTargets()
        }
    }

    @Test
    @Config(qualifiers = "+w320dp-h640dp")
    fun aNarrowScreenWithLargeTextKeepsTheBalancePaymentAndActionReadable() = runComposeUiTest {
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.5f)) {
                ItmoTheme { TuitionScreen(TuitionSamples.debt, TuitionActions()) }
            }
        }

        onNodeWithTag(ContractTestTags.PAY).performScrollTo().assertExists()
        assertTouchTargets()
        assertNoTextOverflow()
    }

    @Test
    fun aDebtShowsEveryPaymentAndPayOpensTheBrowser() = runComposeUiTest {
        var pays = 0
        setContent { ItmoTheme { TuitionScreen(TuitionSamples.debt, TuitionActions(onPay = { pays++ })) } }

        onNodeWithText("Договор об обучении").assertExists()
        onNodeWithText("Долг").performScrollTo().assertExists()
        onNodeWithText("просрочен").performScrollTo().assertExists()
        onNodeWithTag(ContractTestTags.PAY).performScrollTo().performClick()

        assertEquals(1, pays)
    }

    @Test
    fun pastYearsUnfoldOnATap() = runComposeUiTest {
        var toggles = 0
        setContent { ItmoTheme { TuitionScreen(TuitionSamples.pastYears, TuitionActions(onTogglePastYears = { toggles++ })) } }

        onNodeWithText("2025/2026 учебный год").performScrollTo().assertExists()
        onNodeWithTag(ContractTestTags.PAST_YEARS).performScrollTo().performClick()

        assertEquals(1, toggles)
    }

    /** Spec story 43: a screen reader hears whether `Прошлые годы` is unfolded. */
    @Test
    fun pastYearsSayWhetherTheyAreUnfolded() = runComposeUiTest {
        val expanded = TuitionSamples.pastYears
        val shown = expanded.content as TuitionContent.Shown
        val collapsed = expanded.copy(content = shown.copy(contracts = shown.contracts.copy(pastYears = shown.contracts.pastYears?.copy(expanded = false))))
        var state by mutableStateOf(collapsed)
        setContent { ItmoTheme { TuitionScreen(state, TuitionActions()) } }

        onNodeWithTag(ContractTestTags.PAST_YEARS).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "свёрнуто"))
        state = expanded
        onNodeWithTag(ContractTestTags.PAST_YEARS).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "развёрнуто"))
    }

    @Test
    fun aBudgetStudentSeesThatThereIsNoContract() = runComposeUiTest {
        setContent { ItmoTheme { TuitionScreen(TuitionSamples.none, TuitionActions()) } }

        onNodeWithText("Договоров об обучении нет").assertExists()
    }
}
