package dev.alllexey.itmowidgets.feature.mycontacts.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactRow
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsStatus
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsUiState
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class MyContactsScreenTest {

    @Test
    fun aLineIsTheKindAndTheValueAndOpensItsEditor() = runComposeUiTest {
        val opened = mutableListOf<AppRoute>()
        setContent {
            ItmoTheme { MyContactsScreen(MyContactsUiState(MyContactsStatus.Ready(ROWS, true)), MyContactsActions(onOpenRoute = { opened += it })) }
        }

        onNodeWithText("Мои контакты", substring = true).assertExists()
        onNodeWithText("Хранятся в ИСУ, их видят студенты и сотрудники ИТМО", substring = true).assertExists()
        onNodeWithText("Почта: anna@example.com").assertExists()
        onNodeWithText("Telegram: anna_example").assertExists()
        onNodeWithTag(MyContactsTestTags.SOCIAL_NOTE).assertDoesNotExist()
        assertTouchTargets()

        onNodeWithTag(MyContactsTestTags.row("TELEGRAM")).performClick()
        onNodeWithTag(MyContactsTestTags.ADD).performClick()
        onNodeWithTag(MyContactsTestTags.OPEN_ISU).performClick()
        assertEquals(
            listOf(AppRoutes.MyContactEditor("TELEGRAM"), AppRoutes.MyContactEditor(), AppRoutes.ItmoWeb(AppRoutes.MyContacts.ISU_PAGE)),
            opened,
        )
    }

    @Test
    fun withoutThePageOfSocialNetworksALineSaysWhereTheyAre() = runComposeUiTest {
        setContent { ItmoTheme { MyContactsScreen(MyContactsUiState(MyContactsStatus.Ready(ROWS.take(1), false)), MyContactsActions()) } }

        onNodeWithTag(MyContactsTestTags.SOCIAL_NOTE).assertExists()
        onNodeWithTag(MyContactsTestTags.OPEN_ISU).assertExists()
    }

    @Test
    fun anEmptyListOffersToAdd() = runComposeUiTest {
        val opened = mutableListOf<AppRoute>()
        setContent {
            ItmoTheme { MyContactsScreen(MyContactsUiState(MyContactsStatus.Ready(emptyList(), true)), MyContactsActions(onOpenRoute = { opened += it })) }
        }

        onNodeWithText("Контактов нет").assertExists()
        onNodeWithTag(MyContactsTestTags.STATE_ACTION).performClick()
        assertEquals(listOf<AppRoute>(AppRoutes.MyContactEditor()), opened)
    }

    @Test
    fun everyStateThatIsNoListHasItsWayOut() = runComposeUiTest {
        var state by mutableStateOf(MyContactsUiState(MyContactsStatus.Loading))
        val calls = mutableListOf<String>()
        setContent {
            ItmoTheme {
                MyContactsScreen(
                    state,
                    MyContactsActions(onSignIn = { calls += "sign-in" }, onRetry = { calls += "retry" }, onOpenRoute = { calls += "isu" }),
                )
            }
        }
        onNodeWithTag(MyContactsTestTags.ADD).assertDoesNotExist()

        state = MyContactsUiState(MyContactsStatus.SignInRequired)
        waitForIdle()
        onNodeWithText("ИСУ не открылась").assertExists()
        onNodeWithTag(MyContactsTestTags.STATE_ACTION).performClick()

        state = MyContactsUiState(MyContactsStatus.Unreadable)
        waitForIdle()
        onNodeWithTag(MyContactsTestTags.STATE_ACTION).performClick()

        state = MyContactsUiState(MyContactsStatus.Failed(AppError.Network))
        waitForIdle()
        onNodeWithTag(MyContactsTestTags.STATE_ACTION).performClick()

        assertEquals(listOf("sign-in", "isu", "retry"), calls)
    }

    private companion object {
        val ROWS = listOf(
            MyContactRow("1001", MyContactKind.EMAIL, "anna@example.com"),
            MyContactRow("TELEGRAM", MyContactKind.TELEGRAM, "anna_example"),
        )
    }
}
