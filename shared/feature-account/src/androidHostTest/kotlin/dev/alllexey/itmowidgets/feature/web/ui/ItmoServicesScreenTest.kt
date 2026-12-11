package dev.alllexey.itmowidgets.feature.web.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.me.ui.IsuHubActions
import dev.alllexey.itmowidgets.feature.me.ui.IsuHubScreen
import dev.alllexey.itmowidgets.feature.me.ui.IsuHubTestTags
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSite
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSites
import dev.alllexey.itmowidgets.feature.web.presentation.ItmoServicesUiState
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ItmoServicesScreenTest {

    @Test
    fun theTwoCardsAreEqualAndEverySiteOfAVtStudentReachesTheHost() = runComposeUiTest {
        val state = ItmoServicesUiState(vtStudent = true)
        val opened = mutableListOf<ItmoSite>()
        var back = 0
        var seAccount = 0
        setContent {
            ItmoTheme {
                ItmoServicesScreen(
                    state,
                    ItmoServicesActions(onBack = { back++ }, onOpenSite = { opened += it }, onOpenSeAccount = { seAccount++ }),
                )
            }
        }

        onNodeWithText("Сервисы ИТМО").assertExists()
        onNodeWithTag(ItmoServicesTestTags.SIGN_IN).assertDoesNotExist()
        assertTouchTargets()
        val myItmo = onNodeWithTag(ItmoServicesTestTags.card(ItmoSite.MY_ITMO)).assertTextEquals("My ITMO").getBoundsInRoot()
        val isu = onNodeWithTag(ItmoServicesTestTags.card(ItmoSite.ISU)).assertTextEquals("ИСУ").getBoundsInRoot()
        assertEquals(myItmo.top, isu.top)
        assertEquals(myItmo.bottom, isu.bottom)
        assertEquals(myItmo.right - myItmo.left, isu.right - isu.left)

        ItmoSites.cards.forEach { onNodeWithTag(ItmoServicesTestTags.card(it)).performClick() }
        state.more.forEach { site ->
            onNodeWithTag(ItmoServicesTestTags.ROOT).performScrollToNode(hasTestTag(ItmoServicesTestTags.row(site)))
            onNodeWithTag(ItmoServicesTestTags.row(site)).performClick()
        }
        assertEquals(ItmoSites.cards + state.more, opened)
        assertEquals(ItmoSite.entries.toSet(), opened.toSet())

        // The account of the VT department is a sheet, not a site, right under the site it belongs to.
        onNodeWithTag(ItmoServicesTestTags.ROOT).performScrollToNode(hasTestTag(ItmoServicesTestTags.SE_ACCOUNT))
        val site = onNodeWithTag(ItmoServicesTestTags.row(ItmoSite.SE)).getBoundsInRoot()
        val account = onNodeWithTag(ItmoServicesTestTags.SE_ACCOUNT).getBoundsInRoot()
        assertTrue(account.top >= site.bottom && account.top - site.bottom < site.bottom - site.top)
        onNodeWithText("Учётная запись ВТ").assertExists()
        onNodeWithTag(ItmoServicesTestTags.SE_ACCOUNT).performClick()
        assertEquals(1, seAccount)
        assertEquals(ItmoSites.cards + state.more, opened)
    }

    @Test
    fun theVtEntriesShowOnlyToAVtStudent() = runComposeUiTest {
        var state by mutableStateOf(ItmoServicesUiState())
        val opened = mutableListOf<ItmoSite>()
        setContent { ItmoTheme { ItmoServicesScreen(state, ItmoServicesActions(onOpenSite = { opened += it })) } }

        val common = listOf(ItmoSite.BARS, ItmoSite.HELPDESK, ItmoSite.PHYSICS)
        common.forEach { site ->
            onNodeWithTag(ItmoServicesTestTags.ROOT).performScrollToNode(hasTestTag(ItmoServicesTestTags.row(site)))
            onNodeWithTag(ItmoServicesTestTags.row(site)).performClick()
        }
        assertEquals(common, opened)
        val vt = listOf(ItmoServicesTestTags.row(ItmoSite.SE), ItmoServicesTestTags.SE_ACCOUNT, ItmoServicesTestTags.row(ItmoSite.SE_LMS))
        vt.forEach { onNodeWithTag(it).assertDoesNotExist() }
        onNodeWithText("Учётная запись ВТ").assertDoesNotExist()
        assertTouchTargets()

        // The profile arrives: the department's entries close the list, in their order.
        state = ItmoServicesUiState(vtStudent = true)
        waitForIdle()
        // The group is one item of the list: after one scroll every row of it has its place.
        onNodeWithTag(ItmoServicesTestTags.ROOT).performScrollToNode(hasTestTag(vt.last()))
        val tops = (listOf(ItmoServicesTestTags.row(ItmoSite.PHYSICS)) + vt).map { onNodeWithTag(it).getBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        assertEquals(tops.size, tops.toSet().size)

        state = ItmoServicesUiState()
        waitForIdle()
        vt.forEach { onNodeWithTag(it).assertDoesNotExist() }
    }

    @Test
    fun theSignInNoticeShowsOnlyWithoutAnItmoIdSession() = runComposeUiTest {
        var state by mutableStateOf(ItmoServicesUiState(signInNeeded = true))
        var signIns = 0
        setContent { ItmoTheme { ItmoServicesScreen(state, ItmoServicesActions(onSignIn = { signIns++ })) } }

        onNodeWithText("Сайты попросят войти").assertExists()
        assertTouchTargets()
        onNodeWithTag(ItmoServicesTestTags.SIGN_IN_ACTION).performClick()
        assertEquals(1, signIns)

        state = ItmoServicesUiState()
        waitForIdle()
        onNodeWithTag(ItmoServicesTestTags.SIGN_IN).assertDoesNotExist()
    }

    /** The session is read after the screen first draws: the notice then takes the top, it is not added above it. */
    @Test
    fun theSignInNoticeThatComesLaterIsOnScreen() = runComposeUiTest {
        var state by mutableStateOf(ItmoServicesUiState())
        setContent { ItmoTheme { ItmoServicesScreen(state, ItmoServicesActions()) } }
        onNodeWithTag(ItmoServicesTestTags.card(ItmoSite.MY_ITMO)).assertIsDisplayed()

        state = ItmoServicesUiState(signInNeeded = true)
        waitForIdle()
        onNodeWithTag(ItmoServicesTestTags.SIGN_IN_ACTION).assertIsDisplayed()
        val notice = onNodeWithTag(ItmoServicesTestTags.SIGN_IN).getBoundsInRoot()
        val card = onNodeWithTag(ItmoServicesTestTags.card(ItmoSite.MY_ITMO)).getBoundsInRoot()
        assertTrue(notice.bottom <= card.top)
    }

    @Test
    fun isuHasItsMessagesItsWifiAndItsWebsite() = runComposeUiTest {
        val calls = mutableListOf<String>()
        setContent {
            ItmoTheme {
                IsuHubScreen(
                    IsuHubActions(
                        onOpenMessages = { calls += "messages" },
                        onOpenWifi = { calls += "wifi" },
                        onOpenSite = { calls += "site" },
                    ),
                )
            }
        }

        for (tag in listOf(IsuHubTestTags.MESSAGES_ROW, IsuHubTestTags.WIFI_ROW, IsuHubTestTags.SITE_ROW)) {
            onNodeWithTag(tag).performClick()
        }
        assertEquals(listOf("messages", "wifi", "site"), calls)
    }
}
