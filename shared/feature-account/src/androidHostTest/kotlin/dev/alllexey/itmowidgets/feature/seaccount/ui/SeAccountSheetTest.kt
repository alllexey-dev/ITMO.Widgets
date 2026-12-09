package dev.alllexey.itmowidgets.feature.seaccount.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeCredentials
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountStatus
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountUiState
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class SeAccountSheetTest {

    @Test
    fun thePasswordIsDotsUntilShownAndEveryButtonCopiesItsValue() = runComposeUiTest {
        var state by mutableStateOf(SeAccountUiState(status = SeAccountStatus.Ready(SAMPLE)))
        val copied = mutableListOf<String>()
        setContent {
            ItmoTheme {
                SeAccountSheetContent(
                    state,
                    SeAccountActions(
                        onCopyLogin = { copied += "login $it" },
                        onCopyPassword = { copied += "password $it" },
                        onCopySsh = { copied += it },
                        onTogglePassword = { state = state.copy(passwordShown = !state.passwordShown) },
                    ),
                )
            }
        }

        onNodeWithText("Учётная запись ВТ").assertExists()
        onNodeWithText("s123456").assertExists()
        onNodeWithText(SAMPLE.password).assertDoesNotExist()
        onNodeWithText("Работает на se.ifmo.ru и на сервере helios: ssh, порт 2222").assertExists()
        assertTouchTargets()

        onNodeWithContentDescription("Скопировать логин").performClick()
        onNodeWithContentDescription("Скопировать пароль").performClick()
        onNodeWithTag(SeAccountTestTags.COPY_SSH).performClick()
        assertEquals(listOf("login s123456", "password Abcd(1234", "ssh s123456@helios.cs.ifmo.ru -p 2222"), copied)

        onNodeWithTag(SeAccountTestTags.TOGGLE).performClick()
        onNodeWithText(SAMPLE.password).assertExists()
        onNodeWithContentDescription("Скрыть пароль").assertExists()
    }

    @Test
    fun withoutCredentialsTheSheetSaysWhyAndOffersTheWayOut() = runComposeUiTest {
        var state by mutableStateOf(SeAccountUiState(status = SeAccountStatus.NoAccount))
        val calls = mutableListOf<String>()
        setContent {
            ItmoTheme {
                SeAccountSheetContent(state, SeAccountActions(onSignIn = { calls += "sign-in" }, onRetry = { calls += "retry" }))
            }
        }

        onNodeWithText("Учётной записи нет").assertExists()
        onNodeWithText("Её выдают студентам ВТ.").assertExists()

        state = SeAccountUiState(status = SeAccountStatus.SignInRequired)
        waitForIdle()
        onNodeWithTag(SeAccountTestTags.SIGN_IN).performClick()

        state = SeAccountUiState(status = SeAccountStatus.Failed(AppError.Network))
        waitForIdle()
        onNodeWithText("Повторить").performClick()
        assertEquals(listOf("sign-in", "retry"), calls)

        state = SeAccountUiState()
        waitForIdle()
        onNodeWithTag(SeAccountTestTags.STATE).assertExists()
        onNodeWithTag(SeAccountTestTags.LOGIN).assertDoesNotExist()
    }

    private companion object {
        /** Synthetic credentials; no real account. */
        val SAMPLE = SeCredentials(login = "s123456", password = "Abcd(1234")
    }
}
