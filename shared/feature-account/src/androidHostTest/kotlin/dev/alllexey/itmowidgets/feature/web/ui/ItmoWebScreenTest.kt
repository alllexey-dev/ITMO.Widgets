package dev.alllexey.itmowidgets.feature.web.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ItmoWebScreenTest {

    @Test
    fun theBrowserStaysComposedAtOneSizeWhileOnlyLoadingShowsTheLineAndOnlyFailureTheErrorPage() = runComposeUiTest {
        var state by mutableStateOf(ItmoWebState.Loading)
        var created = 0
        var released = 0
        setContent {
            ItmoTheme {
                ItmoWebScreen(state, TITLE, HOST, false, ItmoWebActions(), browser = { modifier ->
                    DisposableEffect(Unit) {
                        created++
                        onDispose { released++ }
                    }
                    Box(modifier.testTag(BROWSER))
                })
            }
        }

        val bounds = onNodeWithTag(BROWSER).getBoundsInRoot()
        for (value in ItmoWebState.entries + ItmoWebState.Loading) {
            state = value
            waitForIdle()
            assertTouchTargets()
            assertEquals(bounds, onNodeWithTag(BROWSER).getBoundsInRoot(), "$value moved the browser")
            onNodeWithTag(ItmoWebTestTags.LOADING).run {
                if (value == ItmoWebState.Loading) assertExists() else assertDoesNotExist()
            }
            onNodeWithTag(ItmoWebTestTags.STATE_CONTAINER).run {
                if (value == ItmoWebState.Failed) assertExists() else assertDoesNotExist()
            }
        }
        assertEquals(1, created)
        assertEquals(0, released)
    }

    @Test
    fun everyControlCallsItsCallback() = runComposeUiTest {
        val calls = mutableListOf<String>()
        var forward by mutableStateOf(false)
        setContent {
            ItmoTheme {
                ItmoWebScreen(
                    ItmoWebState.Failed,
                    title = TITLE,
                    host = HOST,
                    canGoForward = forward,
                    actions = ItmoWebActions(
                        onClose = { calls += "close" },
                        onReload = { calls += "reload" },
                        onForward = { calls += "forward" },
                        onOpenExternal = { calls += "external" },
                        onCopyLink = { calls += "copy" },
                        onShare = { calls += "share" },
                    ),
                    browser = { modifier -> Box(modifier) },
                )
            }
        }

        onNodeWithTag(ItmoWebTestTags.CLOSE).performClick()
        onNodeWithTag(ItmoWebTestTags.RELOAD).performClick()
        onNodeWithTag(ItmoWebTestTags.STATE_ACTION).assert(hasText("Повторить")).performClick()
        onNodeWithText("Открыть в браузере").assertDoesNotExist()
        onNodeWithTag(ItmoWebTestTags.MORE).performClick()
        onNodeWithText("Вперёд").performClick()
        waitForIdle()
        onNodeWithText("Открыть в браузере").performClick()
        waitForIdle()
        assertEquals(listOf("close", "reload", "reload", "external"), calls)
        onNodeWithText("Открыть в браузере").assertDoesNotExist()

        forward = true
        for ((item, call) in listOf("Вперёд" to "forward", "Скопировать ссылку" to "copy", "Поделиться" to "share")) {
            calls.clear()
            onNodeWithTag(ItmoWebTestTags.MORE).performClick()
            onNodeWithText(item).performClick()
            waitForIdle()
            assertEquals(listOf(call), calls)
        }
    }

    @Test
    fun withoutAHostTheBarShowsTheTitleAlone() = runComposeUiTest {
        setContent {
            ItmoTheme {
                ItmoWebScreen(ItmoWebState.Shown, TITLE, null, false, ItmoWebActions(), browser = { modifier -> Box(modifier) })
            }
        }

        onNodeWithText(TITLE).assertExists()
        onNodeWithText(HOST).assertDoesNotExist()
    }

    @Test
    fun theErrorPageReadsTheXmlTexts() = runComposeUiTest {
        setContent {
            ItmoTheme {
                ItmoWebScreen(ItmoWebState.Failed, TITLE, HOST, false, ItmoWebActions(), browser = { modifier -> Box(modifier) })
            }
        }

        onNodeWithText(TITLE).assertExists()
        onNodeWithText(HOST).assertExists()
        onNodeWithText("Не удалось открыть страницу").assertExists()
        onNodeWithText("Проверьте подключение к интернету и попробуйте ещё раз").assertExists()
    }

    private companion object {
        const val BROWSER = "browser"
        const val HOST = "id.itmo.ru"
        const val TITLE = "Вход в ITMO.ID"
    }
}
