package dev.alllexey.itmowidgets.feature.map.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.map.presentation.CampusMapSamples
import dev.alllexey.itmowidgets.feature.map.presentation.CampusMapUiState
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import kotlin.test.Test

/** The panel over the plan comes, changes and goes at any moment; its sheet always knows where it is. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class CampusMapPanelTest {
    private val panels = listOf(
        CampusMapSamples.Room,
        CampusMapSamples.Room.copy(room = CampusMapSamples.Room.room?.copy(booking = null)),
        CampusMapSamples.Missing,
        CampusMapSamples.Route,
    )
    private val bare = CampusMapSamples.Room.copy(room = null)

    @Test
    fun aPanelThereFromTheStart() = panels.forEach { panel -> runComposeUiTest { play(panel) } }

    @Test
    fun aPanelThatComesWithTheLoadedPlan() = panels.forEach { panel -> runComposeUiTest { play(CampusMapUiState.Loading, panel) } }

    @Test
    fun aPanelThatComesOverABarePlanAndGoes() = panels.forEach { panel -> runComposeUiTest { play(bare, panel, bare) } }

    @Test
    fun onePanelAfterAnother() = runComposeUiTest { play(*(panels + panels.reversed()).toTypedArray()) }

    private fun ComposeUiTest.play(vararg states: CampusMapUiState) {
        var state by mutableStateOf(states.first())
        setContent { ItmoTheme { CampusMapScreen(state, CampusMapActions()) { _, _, modifier -> Box(modifier) } } }
        states.forEach {
            state = it
            waitForIdle()
        }
        if (states.last() is CampusMapUiState.Plan) onNodeWithTag(CampusMapTestTags.MAP).assertIsDisplayed()
    }
}
