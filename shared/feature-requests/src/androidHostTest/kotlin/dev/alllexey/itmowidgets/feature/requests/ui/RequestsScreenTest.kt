package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RequestsScreenTest {

    @Test
    fun everyStateKeepsTouchTargets() = runComposeUiTest {
        var state by mutableStateOf(RequestsSamples.list)
        setContent { ItmoTheme { RequestsScreen(state, RequestsActions()) } }

        for (value in listOf(RequestsSamples.offline, RequestsSamples.empty, RequestsSamples.failed, RequestsSamples.loading)) {
            state = value
            waitForIdle()
            assertTouchTargets()
        }
    }

    @Test
    fun theListShowsEveryRequestWithItsStatusTheCommentAndTheOpenCount() = runComposeUiTest {
        setContent { ItmoTheme { RequestsScreen(RequestsSamples.list, RequestsActions()) } }

        onNodeWithText("2\u00A0в\u00A0работе", substring = true, useUnmergedTree = true).assertExists()
        onNodeWithText("На рассмотрении", useUnmergedTree = true).assertExists()
        onNodeWithText("Статус не указан", useUnmergedTree = true).performScrollTo().assertExists()
        onNodeWithText("Подана 1 декабря · обновлена 3 декабря", useUnmergedTree = true).performScrollTo().assertExists()
        // The last sentence stays in semantics, but a long notice takes only two lines in the list.
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText("Электронная копия приложена к заявке.", substring = true, useUnmergedTree = true)
            .performScrollTo().fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val preview = layouts.single()
        assertEquals(2, preview.lineCount)
        assertTrue(preview.isLineEllipsized(1))
        assertEquals(5, onAllNodesWithTag(RequestsTestTags.ROW).fetchSemanticsNodes().size)
    }

    @Test
    fun withNothingStoredAFailureOffersRetry() = runComposeUiTest {
        var retries = 0
        setContent { ItmoTheme { RequestsScreen(RequestsSamples.failed, RequestsActions(onRetry = { retries++ })) } }

        onNodeWithText("Повторить").performClick()

        assertEquals(1, retries)
    }

    @Test
    fun aTapOnARequestOpensItsSheet() = runComposeUiTest {
        val opened = mutableListOf<Long>()
        setContent { ItmoTheme { RequestsScreen(RequestsSamples.list, RequestsActions(onOpen = { opened += it })) } }

        onNodeWithText("Академическая справка", useUnmergedTree = true).performScrollTo().performClick()

        assertEquals(listOf(1001L), opened)
    }

    @Test
    fun aStudentWithoutRequestsSeesThatThereAreNone() = runComposeUiTest {
        setContent { ItmoTheme { RequestsScreen(RequestsSamples.empty, RequestsActions()) } }

        onNodeWithText("Заявок нет").assertExists()
    }
}
