package dev.alllexey.itmowidgets.feature.finances.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ScholarshipScreenTest {

    @Test
    fun everyStateKeepsTouchTargets() = runComposeUiTest {
        var state by mutableStateOf(ScholarshipSamples.shown)
        setContent { ItmoTheme { ScholarshipScreen(state, ScholarshipActions()) } }

        for (value in listOf(
            ScholarshipSamples.pastYears, ScholarshipSamples.assignedOnly, ScholarshipSamples.offline, ScholarshipSamples.none,
            ScholarshipSamples.failed, ScholarshipSamples.loading,
        )) {
            state = value
            waitForIdle()
            assertTouchTargets()
        }
    }

    @Test
    fun anUnfoldedPayoutShowsItsAccrualsAndATapNamesThePayout() = runComposeUiTest {
        val toggled = mutableListOf<String>()
        setContent { ItmoTheme { ScholarshipScreen(ScholarshipSamples.shown, ScholarshipActions(onTogglePayout = { toggled += it })) } }

        onNodeWithText("Назначенные стипендии").assertExists()
        onNodeWithText("Надбавка за учебные достижения").performScrollTo().assertExists()
        onNodeWithTag(ScholarshipTestTags.payout("2026-09-25")).performScrollTo().performClick()

        assertEquals(listOf("2026-09-25"), toggled)
    }

    @Test
    fun aPayoutSaysWhetherItIsUnfolded() = runComposeUiTest {
        setContent { ItmoTheme { ScholarshipScreen(ScholarshipSamples.shown, ScholarshipActions()) } }

        onNodeWithTag(ScholarshipTestTags.payout("2026-10-26"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "развёрнуто"))
        onNodeWithTag(ScholarshipTestTags.payout("2026-09-25"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "свёрнуто"))
    }

    @Test
    fun pastYearsUnfoldOnATapAndSayWhetherTheyAreUnfolded() = runComposeUiTest {
        val expanded = ScholarshipSamples.pastYears
        var state by mutableStateOf(ScholarshipSamples.shown)
        var toggles = 0
        setContent { ItmoTheme { ScholarshipScreen(state, ScholarshipActions(onTogglePastYears = { toggles++ })) } }

        onNodeWithText("2025/2026 учебный год").assertDoesNotExist()
        onNodeWithTag(ScholarshipTestTags.PAST_YEARS).performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "свёрнуто"))
            .performClick()
        assertEquals(1, toggles)

        state = expanded
        onNodeWithTag(ScholarshipTestTags.PAST_YEARS)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "развёрнуто"))
        onNodeWithText("2025/2026 учебный год").performScrollTo().assertExists()
        onNodeWithText("25 июня").performScrollTo().assertExists()
        // The only payout of its month needs no heading with the same month.
        onNodeWithText("Июнь 2026").assertDoesNotExist()

        state = ScholarshipSamples.shown
        onNodeWithText("25 июня").assertDoesNotExist()
    }

    @Test
    fun noScholarshipSaysSo() = runComposeUiTest {
        setContent { ItmoTheme { ScholarshipScreen(ScholarshipSamples.none, ScholarshipActions()) } }

        onNodeWithText("Стипендии нет").assertExists()
    }
}
