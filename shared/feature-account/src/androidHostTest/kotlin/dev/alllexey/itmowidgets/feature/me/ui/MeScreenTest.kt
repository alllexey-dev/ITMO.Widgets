package dev.alllexey.itmowidgets.feature.me.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.social.PersonContactKind
import dev.alllexey.itmowidgets.core.testing.FakeCustomServicesRepository
import dev.alllexey.itmowidgets.core.testing.FakeDevicesOverview
import dev.alllexey.itmowidgets.core.testing.FakePersonContactsRepository
import dev.alllexey.itmowidgets.core.testing.FakeSessionRepository
import dev.alllexey.itmowidgets.core.testing.FakeSocialRepository
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.me.presentation.MeContacts
import dev.alllexey.itmowidgets.feature.me.presentation.MeFriendsSummary
import dev.alllexey.itmowidgets.feature.me.presentation.MeService
import dev.alllexey.itmowidgets.feature.me.presentation.MeUiState
import dev.alllexey.itmowidgets.feature.me.presentation.MeViewModel
import dev.alllexey.itmowidgets.feature.me.ui.preview.MeSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class MeScreenTest {

    @Test
    fun everyStateKeepsTouchTargets() = runComposeUiTest {
        var state by mutableStateOf(Connected)
        setContent { ItmoTheme { MeScreen(state, showDebugTools = true, actions = MeActions()) } }

        for (value in listOf(Connected, Offline, MeSamples.loading, MeSamples.longName, MeSamples.full, MeUiState())) {
            state = value
            waitForIdle()
            assertTouchTargets()
        }
    }

    @Test
    fun aReturnToTheTabRefreshesNothingAfterTheFirstShow() = runComposeUiTest {
        val social = FakeSocialRepository()
        val viewModel = MeViewModel(FakeSessionRepository(SessionState.SignedIn(null)), social, FakeCustomServicesRepository(true), FakeDevicesOverview())
        var shown by mutableStateOf(true)
        setContent { ItmoTheme { if (shown) MeRoute(MeActions(), showDebugTools = false, viewModel = viewModel) } }
        waitForIdle()

        // A pop to the tab root composes it again, as a tab switch does.
        repeat(2) {
            shown = false
            waitForIdle()
            shown = true
            waitForIdle()
        }

        assertEquals(1, social.refreshes)
    }

    @Test
    fun theReturnFromMyContactsReadsTheDirectoryAgain() = runComposeUiTest {
        val contacts = FakePersonContactsRepository().apply { kinds = mapOf(284731 to emptyList()) }
        val viewModel = MeViewModel(
            FakeSessionRepository(SessionState.SignedIn(CurrentUser(284731, "Александрова Мария", null))),
            FakeSocialRepository(), FakeCustomServicesRepository(true), FakeDevicesOverview(), personContacts = contacts,
        )
        val opened = mutableListOf<AppRoute>()
        var shown by mutableStateOf(true)
        setContent {
            ItmoTheme { if (shown) MeRoute(MeActions(onOpenRoute = { opened += it }), showDebugTools = false, viewModel = viewModel) }
        }
        waitForIdle()
        onNodeWithText("Добавить").assertExists()
        assertEquals(1, contacts.calls.size)

        // A return that followed another screen reads nothing.
        shown = false
        waitForIdle()
        shown = true
        waitForIdle()
        assertEquals(1, contacts.calls.size)

        onNodeWithTag(MeTestTags.CONTACTS_ROW).performClick()
        assertEquals(listOf<AppRoute>(AppRoutes.MyContacts), opened)
        contacts.kinds = mapOf(284731 to listOf(PersonContactKind.TELEGRAM))
        shown = false
        waitForIdle()
        shown = true
        waitForIdle()

        assertEquals(2, contacts.calls.size)
        onNodeWithText("Изменить").assertExists()
    }

    @Test
    fun theIsuLineOfTheRoutePutsTheNumberOnTheClipboard() = runComposeUiTest {
        val viewModel = MeViewModel(
            FakeSessionRepository(SessionState.SignedIn(CurrentUser(284731, "Александрова Мария", null))),
            FakeSocialRepository(), FakeCustomServicesRepository(true), FakeDevicesOverview(),
        )
        setContent { ItmoTheme { MeRoute(MeActions(), showDebugTools = false, viewModel = viewModel) } }
        waitForIdle()

        onNodeWithTag(MeTestTags.PROFILE_META).performClick()

        val clipboard = ApplicationProvider.getApplicationContext<Context>().getSystemService(ClipboardManager::class.java)
        assertEquals("284731", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun theFriendsRowEndsWithTheCountAndReadsTheRequests() = runComposeUiTest {
        setContent { ItmoTheme { MeScreen(Connected, showDebugTools = false, actions = MeActions()) } }

        val row = onNodeWithTag(MeTestTags.FRIENDS_ROW).fetchSemanticsNode()
        assertEquals(listOf("Друзья", "1", "3"), row.config[SemanticsProperties.Text].map { it.text })
        assertEquals(listOf("Входящих заявок: 1"), row.config[SemanticsProperties.ContentDescription])
    }

    @Test
    fun withoutTheConnectionTheFriendsRowSaysSoAndOnlyItsButtonActs() = runComposeUiTest {
        val calls = mutableListOf<String>()
        val actions = MeActions(onOpenConnection = { calls += "connection" }, onOpenFriends = { calls += "friends" })
        setContent { ItmoTheme { MeScreen(Offline, showDebugTools = false, actions = actions) } }

        onNodeWithTag(MeTestTags.FRIENDS_ROW).assertExists().assertHasNoClickAction()
        onNodeWithText("Сервер не подключён").assertExists()
        onNodeWithTag(MeTestTags.FRIENDS_ROW).performClick()
        assertEquals(emptyList(), calls)

        onNodeWithTag(MeTestTags.CONNECT).assertTextEquals("Подключить").performClick()
        assertEquals(listOf("connection"), calls)
    }

    @Test
    fun theHeaderOpensTheOwnCardAndItsIsuLineCopiesTheNumber() = runComposeUiTest {
        val opened = mutableListOf<AppRoute>()
        val copied = mutableListOf<Int>()
        val actions = MeActions(onOpenRoute = { opened += it }, onCopyIsu = { copied += it })
        setContent { ItmoTheme { MeScreen(Connected, showDebugTools = false, actions = actions) } }

        onNodeWithTag(MeTestTags.PROFILE_META)
            .assertContentDescriptionEquals("Номер ИСУ 284731, скопировать")
            .performClick()
        assertEquals(listOf(284731), copied)
        assertEquals(emptyList(), opened)

        onNodeWithTag(MeTestTags.HEADER).performTouchInput { click(centerRight - Offset(8f, 0f)) }
        assertEquals(listOf<AppRoute>(AppRoutes.UserProfile(284731)), opened)
        assertEquals(listOf(284731), copied)
    }

    @Test
    fun theContactsRowNamesItsActionAndOpensMyContacts() = runComposeUiTest {
        val edited = mutableListOf<AppRoute>()
        var state by mutableStateOf(Connected)
        setContent { ItmoTheme { MeScreen(state, showDebugTools = false, actions = MeActions(onEditContacts = { edited += it })) } }

        fun texts() = onNodeWithTag(MeTestTags.CONTACTS_ROW).fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
        assertEquals(listOf("Мои контакты", "Изменить"), texts())
        onNodeWithTag(MeTestTags.CONTACTS_ROW).performClick()
        assertEquals(listOf<AppRoute>(AppRoutes.MyContacts), edited)

        state = Connected.copy(contacts = MeContacts(emptyList()))
        waitForIdle()
        assertEquals(listOf("Мои контакты", "Добавить"), texts())

        // A read that is pending or failed: the row is there, without marks, and still opens the page.
        state = Connected.copy(contacts = MeContacts())
        waitForIdle()
        assertEquals(listOf("Мои контакты", "Изменить"), texts())
        onNodeWithTag(MeTestTags.CONTACTS_ROW).performClick()
        assertEquals(2, edited.size)
    }

    @Test
    fun theServicesRowOpensTheHubAndItsButtonsTheirSites() = runComposeUiTest {
        val calls = mutableListOf<Any>()
        val actions = MeActions(onOpenItmoServices = { calls += "hub" }, onOpenRoute = { calls += it })
        setContent { ItmoTheme { MeScreen(Connected, showDebugTools = false, actions = actions) } }

        val labels = MeService.entries.map { service ->
            onNodeWithTag(MeTestTags.service(service), useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        }
        assertEquals(listOf("My ITMO", "ИСУ"), labels)
        // The buttons are elements of their own: the row reads only its name.
        val row = onNodeWithTag(MeTestTags.ITMO_SERVICES_ROW).fetchSemanticsNode()
        assertEquals(listOf("Сервисы ИТМО"), row.config[SemanticsProperties.Text].map { it.text })

        MeService.entries.forEach { onNodeWithTag(MeTestTags.service(it)).performClick() }
        // The row beside its buttons.
        onNodeWithTag(MeTestTags.ITMO_SERVICES_ROW).performTouchInput { click(centerLeft + Offset(8f, 0f)) }

        assertEquals(listOf<Any>(AppRoutes.ItmoWeb(), AppRoutes.Isu, "hub"), calls)
    }

    @Test
    fun aFeatureRowFollowsTheMapWithItsStateAtTheEndAndOpensItsRoute() = runComposeUiTest {
        val opened = mutableListOf<AppRoute>()
        val entry = ProfileEntry("dormitory", AppIcon.SCHOOL, UiText.Dynamic("Общежитие"), UiText.Dynamic("Заселён"), AppRoutes.Bell)
        var state by mutableStateOf(Connected)
        setContent { ItmoTheme { MeScreen(state, showDebugTools = false, actions = MeActions(onOpenRoute = { opened += it })) } }

        scrollTo(MeTestTags.MAP_ROW)
        onNodeWithTag(MeTestTags.entry("dormitory")).assertDoesNotExist()
        state = Connected.copy(entries = listOf(entry))
        waitForIdle()
        scrollTo(MeTestTags.entry("dormitory"))
        val row = onNodeWithTag(MeTestTags.entry("dormitory")).fetchSemanticsNode()
        assertEquals(listOf("Общежитие", "Заселён"), row.config[SemanticsProperties.Text].map { it.text })
        onNodeWithTag(MeTestTags.entry("dormitory")).performClick()
        assertEquals(listOf<AppRoute>(AppRoutes.Bell), opened)
    }

    @Test
    fun noGroupTitleAndNoLineUnderARowsNameIsLeft() = runComposeUiTest {
        setContent { ItmoTheme { MeScreen(MeSamples.university, showDebugTools = true, actions = MeActions()) } }

        for (text in listOf("Люди", "Университет", "Приложение", "Ссылки", "Схема корпусов", "Сайты университета", "Договор об обучении")) {
            onNodeWithText(text, substring = true).assertDoesNotExist()
        }
    }

    @Test
    @Config(qualifiers = "+w320dp-h640dp")
    fun aDeviceWarningWrapsInsteadOfLosingTheEndAtLargeTextSizes() = runComposeUiTest {
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f)) {
                ItmoTheme { MeScreen(MeSamples.full, showDebugTools = false, actions = MeActions()) }
            }
        }

        scrollTo(MeTestTags.DEVICES_ROW)
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText("Claude: вход в ИТМО закрыт", useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertTrue(layouts.single().lineCount > 1)
        assertFalse(layouts.single().hasVisualOverflow)
    }

    @Test
    fun theDebugToolsRowFollowsTheHost() = runComposeUiTest {
        var debug by mutableStateOf(false)
        setContent { ItmoTheme { MeScreen(Connected, showDebugTools = debug, actions = MeActions()) } }

        onNodeWithTag(MeTestTags.DEBUG_TOOLS_ROW).assertDoesNotExist()
        debug = true
        waitForIdle()
        scrollTo(MeTestTags.DEBUG_TOOLS_ROW)
        onNodeWithTag(MeTestTags.DEBUG_TOOLS_ROW).assertExists()
    }

    @Test
    fun everyRowReachesTheHost() = runComposeUiTest {
        val calls = mutableListOf<String>()
        val actions = MeActions(
            onOpenFriends = { calls += "friends" },
            onOpenWidgets = { calls += "widgets" },
            onOpenMap = { calls += "map" },
            onOpenItmoServices = { calls += "services" },
            onOpenSettings = { calls += "settings" },
            onOpenDevices = { calls += "devices" },
            onOpenAbout = { calls += "about" },
            onOpenDebugTools = { calls += "debug" },
            onShareProfile = { name, isu -> calls += "share $name $isu" },
            onOpenProjectLink = { calls += it.name; true },
        )
        setContent { ItmoTheme { MeScreen(Connected, showDebugTools = true, actions = actions) } }

        onNodeWithTag(MeTestTags.SHARE).performClick()
        for (tag in listOf(
            MeTestTags.FRIENDS_ROW, MeTestTags.MAP_ROW, MeTestTags.WIDGETS_ROW, MeTestTags.DEVICES_ROW,
            MeTestTags.SETTINGS_ROW, MeTestTags.DEBUG_TOOLS_ROW, MeTestTags.TELEGRAM, MeTestTags.GITHUB, MeTestTags.FEEDBACK,
        )) {
            scrollTo(tag)
            onNodeWithTag(tag).performClick()
        }

        assertEquals(
            listOf(
                "share Александрова Мария 284731", "friends", "map", "widgets", "devices", "settings", "debug",
                "TELEGRAM", "GITHUB", "FEEDBACK",
            ),
            calls,
        )
        // The row itself, beside its buttons, opens the about page.
        onNodeWithTag(MeTestTags.ABOUT_ROW).performTouchInput { click(centerLeft + Offset(8f, 0f)) }
        assertEquals("about", calls.last())
    }

    @Test
    fun theProjectButtonsAreNamedForAScreenReader() = runComposeUiTest {
        setContent { ItmoTheme { MeScreen(Connected, showDebugTools = false, actions = MeActions()) } }

        scrollTo(MeTestTags.ABOUT_ROW)
        val labels = listOf(MeTestTags.TELEGRAM, MeTestTags.GITHUB, MeTestTags.FEEDBACK).map { tag ->
            onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        }
        assertEquals(listOf("Канал в Telegram", "GitHub", "Написать нам"), labels)
    }

    @Test
    fun signOutAsksFirstAndIsInertWhileItRuns() = runComposeUiTest {
        var state by mutableStateOf(Connected)
        var signOuts = 0
        setContent {
            ItmoTheme { MeScreen(state, showDebugTools = false, actions = MeActions(onSignOut = { signOuts++ })) }
        }

        scrollTo(MeTestTags.SIGN_OUT)
        onNodeWithTag(MeTestTags.SIGN_OUT).performClick()
        onNodeWithText("Выйти из аккаунта?").assertExists()
        onNodeWithText("Отмена").performClick()
        assertEquals(0, signOuts)

        onNodeWithTag(MeTestTags.SIGN_OUT).performClick()
        onNode(hasText("Выйти") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(1, signOuts)
        onNode(isDialog()).assertDoesNotExist()

        state = Connected.copy(signOutInProgress = true)
        waitForIdle()
        onNodeWithTag(MeTestTags.SIGN_OUT).performClick()
        onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun anUnknownProfileSaysSoAndOffersNoShareAndNoCard() = runComposeUiTest {
        val opened = mutableListOf<AppRoute>()
        setContent { ItmoTheme { MeScreen(MeUiState(), showDebugTools = false, actions = MeActions(onOpenRoute = { opened += it })) } }

        onNodeWithText("Профиль не загрузился").assertExists()
        onNodeWithTag(MeTestTags.HEADER).assertHasNoClickAction().performClick()
        assertEquals(emptyList(), opened)
        onNodeWithTag(MeTestTags.PROFILE_META).assertDoesNotExist()
        onNodeWithTag(MeTestTags.PROFILE_GROUP).assertDoesNotExist()
        onNodeWithTag(MeTestTags.SHARE).assertDoesNotExist()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.scrollTo(tag: String) {
        onNodeWithTag(MeTestTags.ROOT).performScrollToNode(hasTestTag(tag))
    }

    private companion object {
        val Connected = MeSamples.state(connection = "on", requests = "yes")
        val Offline = MeSamples.state(connection = "off")
            .copy(friends = MeFriendsSummary.Disabled)
    }
}
