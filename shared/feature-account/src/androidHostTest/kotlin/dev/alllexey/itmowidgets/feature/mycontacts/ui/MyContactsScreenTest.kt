package dev.alllexey.itmowidgets.feature.mycontacts.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactRow
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsStatus
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsUiState
import dev.alllexey.itmowidgets.testkit.assertNoTextOverflow
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class MyContactsScreenTest {

    @Test
    fun aLineIsTheKindAndTheValueAndOpensItsEditor() = runComposeUiTest {
        val opened = mutableListOf<AppRoute>()
        setContent {
            ItmoTheme { MyContactsScreen(MyContactsUiState(MyContactsStatus.Ready(ROWS, true)), MyContactsActions(onOpenRoute = { opened += it })) }
        }

        onNodeWithText("Мои контакты").assertExists()
        onNode(hasText(VISIBILITY) and hasAnyAncestor(hasTestTag(MyContactsTestTags.LIST))).assertExists()
        onNodeWithTag(MyContactsTestTags.row("1001")).assertTextEquals("Почта", "anna@example.com")
        onNodeWithTag(MyContactsTestTags.row("TELEGRAM")).assertTextEquals("Telegram", "anna_example")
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
        onNodeWithText(VISIBILITY).assertExists()
        onNodeWithTag(MyContactsTestTags.STATE_ACTION).performClick()
        assertEquals(listOf<AppRoute>(AppRoutes.MyContactEditor()), opened)
    }

    @Test
    @Config(qualifiers = "+w320dp-h360dp")
    fun aShortWindowCanShowTheAudienceAndReachBothEmptyStateActions() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f)) {
                ItmoTheme { MyContactsScreen(MyContactsUiState(MyContactsStatus.Ready(emptyList(), true)), MyContactsActions()) }
            }
        }

        onNodeWithText(VISIBILITY).performScrollTo().assertIsDisplayed()
        onNodeWithTag(MyContactsTestTags.STATE_ACTION).performScrollTo().assertIsDisplayed()
        onNodeWithTag(MyContactsTestTags.OPEN_ISU).performScrollTo().assertIsDisplayed()
        assertNoTextOverflow()
    }

    @Test
    @Config(qualifiers = "+w320dp-h360dp")
    fun aShortWindowWrapsTheVisibilityNoteAndKeepsContactsReachable() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f)) {
                ItmoTheme { MyContactsScreen(MyContactsUiState(MyContactsStatus.Ready(ROWS, true)), MyContactsActions()) }
            }
        }

        onNodeWithText(VISIBILITY).assertIsDisplayed()
        assertNoTextOverflow()
        onNodeWithTag(MyContactsTestTags.LIST).performScrollToNode(hasTestTag(MyContactsTestTags.OPEN_ISU))
        onNodeWithTag(MyContactsTestTags.OPEN_ISU).assertIsDisplayed()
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
        const val VISIBILITY = "Контакты из ИСУ видны студентам и сотрудникам ИТМО. Настройка «Кто видит» на них не влияет."
        val ROWS = listOf(
            MyContactRow("1001", MyContactKind.EMAIL, "anna@example.com"),
            MyContactRow("TELEGRAM", MyContactKind.TELEGRAM, "anna_example"),
        )
    }
}
