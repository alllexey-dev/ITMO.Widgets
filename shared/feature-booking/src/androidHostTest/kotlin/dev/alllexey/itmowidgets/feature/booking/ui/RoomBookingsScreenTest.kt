package dev.alllexey.itmowidgets.feature.booking.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RoomBookingsScreenTest {

    @Test
    fun everyStateKeepsTouchTargets() = runComposeUiTest {
        var state by mutableStateOf(RoomBookingsSamples.upcoming)
        setContent { ItmoTheme { RoomBookingsScreen(state, RoomBookingsActions()) } }

        for (value in listOf(
            RoomBookingsSamples.pastUnfolded, RoomBookingsSamples.endBeforeStart, RoomBookingsSamples.pastOnly,
            RoomBookingsSamples.offline, RoomBookingsSamples.none, RoomBookingsSamples.failed, RoomBookingsSamples.loading,
        )) {
            state = value
            waitForIdle()
            assertTouchTargets()
        }
    }

    @Test
    fun theUpcomingBookingsShowTheirRoomTimeAndStatusAndThePastStaysFolded() = runComposeUiTest {
        setContent { ItmoTheme { RoomBookingsScreen(RoomBookingsSamples.upcoming, RoomBookingsActions()) } }

        onNodeWithText("Переговорная").assertExists()
        onNodeWithText("ср, 16 дек., 12:00–14:00").assertExists()
        onNodeWithText("согласована").assertExists()
        onNodeWithText("нужно исправить").performScrollTo().assertExists()
        onNodeWithText("Встреча проектной команды, 5\u00A0участников").assertDoesNotExist()
    }

    @Test
    fun eachCancellationActionNamesItsOwnBooking() = runComposeUiTest {
        val cancelled = mutableListOf<Long>()
        setContent {
            ItmoTheme {
                RoomBookingsScreen(RoomBookingsSamples.upcoming, RoomBookingsActions(onCancel = { cancelled += it }))
            }
        }

        val actions = onAllNodesWithTag(RoomBookingsTestTags.CANCEL)
        actions[1].performScrollTo().performClick()
        actions[0].performScrollTo().performClick()
        assertEquals(listOf(2L, 1L), cancelled)
    }

    @Test
    fun aBookingEndingBeforeItStartsShowsOnlyItsStart() = runComposeUiTest {
        setContent { ItmoTheme { RoomBookingsScreen(RoomBookingsSamples.endBeforeStart, RoomBookingsActions()) } }

        onNodeWithText("пт, 18 дек., с 15:00").assertExists()
    }

    /** The past unfolds on a tap, and a screen reader hears whether it is unfolded. */
    @Test
    fun thePastUnfoldsOnATapAndSaysWhetherItIsUnfolded() = runComposeUiTest {
        var toggles = 0
        var state by mutableStateOf(RoomBookingsSamples.upcoming)
        setContent { ItmoTheme { RoomBookingsScreen(state, RoomBookingsActions(onTogglePast = { toggles++ })) } }

        onNodeWithTag(RoomBookingsTestTags.PAST).performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "свёрнуто"))
            .performClick()
        assertEquals(1, toggles)

        state = RoomBookingsSamples.pastUnfolded
        onNodeWithTag(RoomBookingsTestTags.PAST).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "развёрнуто"))
        onNodeWithText("Встреча проектной команды, 5\u00A0участников").performScrollTo().assertExists()
    }
}
