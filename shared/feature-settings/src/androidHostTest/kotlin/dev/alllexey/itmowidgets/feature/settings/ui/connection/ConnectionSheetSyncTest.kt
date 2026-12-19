package dev.alllexey.itmowidgets.feature.settings.ui.connection

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.settings.presentation.connection.ConnectionSheetSync
import dev.alllexey.itmowidgets.feature.settings.ui.preview.ConnectionSamples
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.common_cancel
import dev.alllexey.itmowidgets.shared.compose.strings.common_retry
import dev.alllexey.itmowidgets.shared.compose.strings.connection_sheet_sync_disable
import dev.alllexey.itmowidgets.shared.compose.strings.connection_sheet_sync_enable
import dev.alllexey.itmowidgets.testkit.testString
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+w360dp-h568dp")
class ConnectionSheetSyncTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun bothDirectionsAskFirstAndOnlyTheServerMovesTheSwitch() {
        var choice by mutableStateOf(ConnectionSheetSync.Ready(false))
        val confirmations = mutableListOf<Boolean>()
        val actions = ConnectionActions(
            onRequestSheetSync = { choice = choice.copy(confirming = true) },
            onDismissSheetSync = { choice = choice.copy(confirming = false) },
            onConfirmSheetSync = {
                confirmations += !choice.enabled
                choice = choice.copy(confirming = false, saving = true)
            },
        )
        compose.setContent {
            ItmoTheme {
                ConnectionScreen(ConnectionSamples.state("on").copy(sheetSync = choice), actions)
            }
        }
        val toggle = compose.onNodeWithTag(ConnectionTags.SHEET_SYNC)
        toggle.performScrollTo().assertIsOff().performClick()
        button(testString(Res.string.common_cancel)).performClick()
        toggle.assertIsOff().performClick()
        button(testString(Res.string.connection_sheet_sync_enable)).performClick()
        toggle.assertIsNotEnabled().assertIsOff()
        compose.runOnIdle { choice = ConnectionSheetSync.Ready(true) }
        toggle.assertIsOn().performClick()
        button(testString(Res.string.connection_sheet_sync_disable)).performClick()
        toggle.assertIsNotEnabled().assertIsOn()
        assertEquals(listOf(true, false), confirmations)
    }

    @Test
    fun failedReadOffersRetryAndDisconnectHidesTheChoice() {
        var state by mutableStateOf(ConnectionSamples.state("on").copy(sheetSync = ConnectionSheetSync.Failed))
        var attempts = 0
        compose.setContent {
            ItmoTheme { ConnectionScreen(state, ConnectionActions(onRetrySheetSync = { attempts++ })) }
        }
        compose.onNodeWithText(testString(Res.string.common_retry)).performScrollTo().performClick()
        compose.runOnIdle { state = state.copy(connected = false) }
        compose.onNodeWithTag(ConnectionTags.SHEET_SYNC).assertDoesNotExist()
        assertEquals(1, attempts)
    }

    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction() and hasAnyAncestor(isDialog()))
}
