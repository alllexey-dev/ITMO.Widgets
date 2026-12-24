package dev.alllexey.itmowidgets.feature.recap.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapCardUiState
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapLoad
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapPhase
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapUiState
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RecapUiTest {

    @Test
    fun theCardPlaysOnceAndItsButtonsAreApart() = runComposeUiTest {
        val calls = mutableListOf<String>()
        var state by mutableStateOf(RecapCardUiState(shown = true))
        val actions = RecapCardActions(
            onOpen = { calls += "open" },
            onHide = { calls += "hide" },
            onPlayed = {
                calls += "played"
                state = state.copy(played = true)
            },
        )
        setContent { ItmoTheme { RecapCard(state, actions) } }

        // Idle is a clock nobody asks for a frame.
        waitForIdle()
        assertEquals(listOf("played"), calls)
        assertTouchTargets()
        onNodeWithTag(RecapCardTestTags.CARD).performClick()
        onNodeWithTag(RecapCardTestTags.HIDE).performClick()
        waitForIdle()

        assertEquals(listOf("played", "open", "hide"), calls)
    }

    @Test
    fun aNewAttemptIsANewWebViewAndTheCoverLeavesADrawnPage() = runComposeUiTest {
        val made = mutableListOf<Int>()
        var state by mutableStateOf(RecapUiState(RecapPhase.LOADING, RecapLoad(1, "a")))
        setContent {
            RecapScreen(state, RecapActions()) { load ->
                LaunchedEffect(Unit) { made += load.attempt }
            }
        }
        waitForIdle()
        onNodeWithTag(RecapTestTags.COVER).assertExists()

        state = RecapUiState(RecapPhase.SHOWN, RecapLoad(1, "a#sport"))
        waitForIdle()
        onNodeWithTag(RecapTestTags.COVER).assertDoesNotExist()

        state = RecapUiState(RecapPhase.OPENING, RecapLoad(2, "a#sport"))
        waitForIdle()
        onNodeWithTag(RecapTestTags.COVER).assertExists()
        assertEquals(listOf(1, 2), made)
    }

    @Test
    fun everyFailureHasARetryAndAWayOut() = runComposeUiTest {
        var closed = 0
        var retried = 0
        var state by mutableStateOf(RecapUiState())
        setContent { RecapScreen(state, RecapActions(onClose = { closed++ }, onRetry = { retried++ })) }

        for (phase in listOf(RecapPhase.SLOW, RecapPhase.OFFLINE, RecapPhase.FAILED, RecapPhase.OUTDATED)) {
            state = RecapUiState(phase)
            waitForIdle()
            assertTouchTargets()
            onNodeWithTag(RecapTestTags.RETRY).performClick()
            onNodeWithTag(RecapTestTags.CLOSE).performClick()
        }

        assertEquals(4, retried)
        assertEquals(4, closed)
    }
}
