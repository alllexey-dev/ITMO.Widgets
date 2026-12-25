package dev.alllexey.itmowidgets.feature.recordbook.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookBody
import dev.alllexey.itmowidgets.feature.recordbook.ui.preview.RecordbookSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import kotlin.test.Test
import kotlin.test.assertEquals

/** The programme row of Зачётка: only with several programmes, over a list of any state, a tap picks another one. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RecordbookProgramRowTest {

    private val picked = mutableListOf<Long>()
    private val actions = RecordbookActions(onSelectProgram = { picked += it })

    @Test
    fun theMenuPicksAnotherProgramme() = runComposeUiTest {
        setContent { ItmoTheme { RecordbookScreen("Зачётка", RecordbookSamples.TwoPrograms, actions) } }

        onNodeWithTag(RecordbookTestTags.PROGRAM).performClick()
        onNodeWithText("Прикладная информатика").performClick()

        assertEquals(listOf(2L), picked)
    }

    @Test
    fun anEmptyListKeepsTheRow() = runComposeUiTest {
        setContent {
            ItmoTheme { RecordbookScreen("Зачётка", RecordbookSamples.TwoPrograms.copy(body = RecordbookBody.Empty), actions) }
        }

        onNodeWithTag(RecordbookTestTags.PROGRAM).assertIsDisplayed()
        onNodeWithTag(RecordbookTestTags.EMPTY).assertIsDisplayed()
    }

    @Test
    fun oneProgrammeHasNoRow() = runComposeUiTest {
        setContent { ItmoTheme { RecordbookScreen("Зачётка", RecordbookSamples.list("mid", "on"), actions) } }

        onNodeWithTag(RecordbookTestTags.PROGRAM).assertDoesNotExist()
    }
}
