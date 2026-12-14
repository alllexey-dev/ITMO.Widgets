package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RequestSheetTest {

    @Test
    fun everyStateKeepsTouchTargets() = runComposeUiTest {
        var state by mutableStateOf(RequestSheetSamples.shown)
        setContent { ItmoTheme { RequestSheetContent(state, RequestSheetActions()) } }

        val states = listOf(
            RequestSheetSamples.downloading,
            RequestSheetSamples.inWorkFailedFile,
            RequestSheetSamples.loading,
            RequestSheetSamples.failed,
        )
        for (value in states) {
            state = value
            waitForIdle()
            assertTouchTargets()
        }
    }

    @Test
    fun theSheetShowsTheStatusTheCommentTheFilesAndEveryField() = runComposeUiTest {
        setContent { ItmoTheme { RequestSheetContent(RequestSheetSamples.shown, RequestSheetActions()) } }

        onNodeWithText("Обработана", useUnmergedTree = true).assertExists()
        onNodeWithText("Электронная копия приложена к заявке.", substring = true, useUnmergedTree = true).assertExists()
        onNodeWithText("Справка об обучении.pdf", useUnmergedTree = true).performScrollTo().assertExists()
        onNodeWithText("Готовый документ", useUnmergedTree = true).assertExists()
        onNodeWithText("1 сентября 2025", useUnmergedTree = true).performScrollTo().assertExists()
        onNodeWithText("18 декабря 2026, 14:30", useUnmergedTree = true).performScrollTo().assertExists()
        onNodeWithText("Файл\u00A0— в My ITMO", useUnmergedTree = true).performScrollTo().assertExists()
        onNodeWithText("Не заполнено", useUnmergedTree = true).performScrollTo().assertExists()
        assertEquals(7, onAllNodesWithTag(RequestSheetTestTags.FIELD).fetchSemanticsNodes().size)
    }

    @Test
    fun aTapOnAFileAsksForItAndAFailedOneSaysWhy() = runComposeUiTest {
        val files = mutableListOf<String>()
        setContent {
            ItmoTheme { RequestSheetContent(RequestSheetSamples.downloading, RequestSheetActions(onFile = { files += it })) }
        }

        onNodeWithText("Нет сети", useUnmergedTree = true).performScrollTo().assertExists()
        onNodeWithText("Справка об обучении.pdf", useUnmergedTree = true).performClick()
        // The application is on its way: a tap does nothing.
        onNodeWithText("Заявление.pdf", useUnmergedTree = true).performClick()

        assertEquals(listOf("1104"), files)
    }

    @Test
    fun aFailureBeforeMyItmoAnsweredOffersRetry() = runComposeUiTest {
        var retries = 0
        setContent {
            ItmoTheme { RequestSheetContent(RequestSheetSamples.failed, RequestSheetActions(onRetry = { retries++ })) }
        }

        onNodeWithText("Повторить").performScrollTo().performClick()

        assertEquals(1, retries)
    }
}
