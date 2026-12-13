package dev.alllexey.itmowidgets.app.shell.entries

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.app.shell.EntryRegistry
import dev.alllexey.itmowidgets.app.shell.Nav3AppNavigator
import dev.alllexey.itmowidgets.app.shell.ShellContent
import dev.alllexey.itmowidgets.app.shell.ShellTags
import dev.alllexey.itmowidgets.core.debug.BarsSessionProbe
import dev.alllexey.itmowidgets.core.debug.SportScoreOverride
import dev.alllexey.itmowidgets.core.debug.SportScoreOverrideController
import dev.alllexey.itmowidgets.core.model.UserGroup
import dev.alllexey.itmowidgets.core.model.UserProfile
import dev.alllexey.itmowidgets.core.model.UserSharing
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.OnboardingStatus
import dev.alllexey.itmowidgets.core.navigation.ShareLinkFactory
import dev.alllexey.itmowidgets.core.navigation.ShellBackStack
import dev.alllexey.itmowidgets.core.navigation.ShellGate
import dev.alllexey.itmowidgets.core.navigation.ShellSurface
import dev.alllexey.itmowidgets.core.navigation.appRouteSerializersModule
import dev.alllexey.itmowidgets.core.payments.check.PaymentsTracking
import dev.alllexey.itmowidgets.core.platform.AndroidPlatformCapabilities
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.LoadState
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import java.io.File
import kotlinx.coroutines.Dispatchers
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.settings.WidgetPreviewSettings
import dev.alllexey.itmowidgets.core.social.FriendRequests
import dev.alllexey.itmowidgets.core.social.SocialRepository
import dev.alllexey.itmowidgets.core.testing.FakeCalendarSync
import dev.alllexey.itmowidgets.core.testing.FakeCustomServicesRepository
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FakeDevicesOverview
import dev.alllexey.itmowidgets.core.testing.FakeMarkTracking
import dev.alllexey.itmowidgets.core.testing.FakeOnboardingRepository
import dev.alllexey.itmowidgets.core.testing.FakeScheduleChangeTracking
import dev.alllexey.itmowidgets.core.testing.FakeSessionRepository
import dev.alllexey.itmowidgets.core.testing.FakeSessionTokenStore
import dev.alllexey.itmowidgets.core.testing.FakeSportLessonTemplateController
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.testing.RecordingPaymentsScheduler
import dev.alllexey.itmowidgets.core.time.AcademicTimeOverrideController
import dev.alllexey.itmowidgets.core.ui.widget.WidgetPreview
import dev.alllexey.itmowidgets.core.ui.widget.WidgetPreviewFactory
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.di.bridge.StopKoinRule
import dev.alllexey.itmowidgets.feature.auth.presentation.AuthViewModel
import dev.alllexey.itmowidgets.feature.auth.ui.AuthTestTags
import dev.alllexey.itmowidgets.feature.auth.ui.LoginActivity
import dev.alllexey.itmowidgets.feature.debug.presentation.DebugToolsViewModel
import dev.alllexey.itmowidgets.feature.debug.ui.DebugToolsTestTags
import dev.alllexey.itmowidgets.feature.debug.ui.PreviewHostApplication
import dev.alllexey.itmowidgets.feature.me.presentation.MeViewModel
import dev.alllexey.itmowidgets.feature.me.ui.IsuHubTestTags
import dev.alllexey.itmowidgets.feature.me.presentation.MeService
import dev.alllexey.itmowidgets.feature.me.ui.MeTestTags
import dev.alllexey.itmowidgets.feature.messages.domain.AttachmentFile
import dev.alllexey.itmowidgets.feature.messages.domain.IsuAttachment
import dev.alllexey.itmowidgets.feature.messages.domain.IsuFolder
import dev.alllexey.itmowidgets.feature.messages.domain.IsuMessagesPage
import dev.alllexey.itmowidgets.feature.messages.domain.IsuMessagesRepository
import dev.alllexey.itmowidgets.feature.messages.presentation.IsuMessagesViewModel
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContact
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContacts
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRead
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRepository
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsWrite
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactEditorViewModel
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsViewModel
import dev.alllexey.itmowidgets.feature.mycontacts.ui.MyContactEditorTestTags
import dev.alllexey.itmowidgets.feature.mycontacts.ui.MyContactsTestTags
import dev.alllexey.itmowidgets.feature.onboarding.presentation.OnboardingViewModel
import dev.alllexey.itmowidgets.feature.onboarding.ui.ONBOARDING_ROOT_TEST_TAG
import dev.alllexey.itmowidgets.feature.recordbook.ui.BarsLoginActivity
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountAccess
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountRepository
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountViewModel
import dev.alllexey.itmowidgets.feature.seaccount.ui.SeAccountTestTags
import dev.alllexey.itmowidgets.feature.update.domain.AppUpdate
import dev.alllexey.itmowidgets.feature.update.domain.AppUpdateReminder
import dev.alllexey.itmowidgets.feature.update.domain.AppUpdateRepository
import dev.alllexey.itmowidgets.feature.update.domain.AppVersionName
import dev.alllexey.itmowidgets.feature.update.navigation.UpdateRoutes
import dev.alllexey.itmowidgets.feature.update.presentation.AppUpdateArgs
import dev.alllexey.itmowidgets.feature.update.presentation.AppUpdateViewModel
import dev.alllexey.itmowidgets.feature.update.ui.AppUpdateCopy
import dev.alllexey.itmowidgets.feature.update.ui.AppUpdateTestTags
import dev.alllexey.itmowidgets.feature.update.ui.UpdateAction
import dev.alllexey.itmowidgets.feature.web.data.WebFileDownloader
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSite
import dev.alllexey.itmowidgets.feature.web.domain.ItmoWebPolicy
import dev.alllexey.itmowidgets.feature.web.presentation.ItmoServicesViewModel
import dev.alllexey.itmowidgets.feature.web.ui.ItmoServicesTestTags
import dev.alllexey.itmowidgets.feature.web.ui.ItmoWebTestTags
import dev.alllexey.itmowidgets.feature.wifi.domain.WifiAccess
import dev.alllexey.itmowidgets.feature.wifi.domain.WifiRepository
import dev.alllexey.itmowidgets.feature.wifi.presentation.WifiViewModel
import dev.alllexey.itmowidgets.feature.wifi.ui.WifiTestTags
import kotlin.time.Instant
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDate
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.KoinContext
import org.koin.core.Koin
import dev.alllexey.itmowidgets.core.storage.DeviceHintPreferences
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * The account keys in the Compose shell with the real [shellEntries] and Koin ViewModels on synthetic data: sign-in
 * and the first-run flow fill the window, the Me tab root opens its route-map routes, pairing and «Устройства» have
 * entries, the services open their sites, a website in the browser, the update offer and the debug tools render and close themselves, the Wi-Fi sheet
 * signs in to ITMO.ID for a result, the demo session refuses pairing, «Устройства» and My ITMO, the update key survives saving, and a release registry has no debug tools.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = PreviewHostApplication::class)
class AccountEntriesTest {

    @get:Rule(order = 0)
    val stopKoin = StopKoinRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sessions = FakeSessionRepository(SessionState.SignedIn(user = null))
    private val updates = FakeAppUpdateRepository()
    private val wifi = NoIsuSession()
    private val seAccount = NoSeSession()
    private val myContacts = OneContact()
    private val cookies = PhoneCookies()
    private val profile = BackendProfile()
    private val navigator = Nav3AppNavigator(ShellBackStack(AppTab.ME))
    private var surface by mutableStateOf<ShellSurface>(ShellSurface.Tabs(demoBanner = false))
    private lateinit var koin: Koin

    @Before
    fun startGraph() {
        koin = startKoin {
            modules(
                // First, so this test's own widget previews override the settings graph's.
                settingsTestModule(),
                module {
                    viewModel { AuthViewModel(sessions, TimeSource.Monotonic) }
                    viewModel { MeViewModel(sessions, EmptySocial, FakeCustomServicesRepository(enabled = true), FakeDevicesOverview()) }
                    viewModel { AppUpdateViewModel(updates, get<SavedStateHandle>()) }
                    viewModel {
                        OnboardingViewModel(
                            FakeOnboardingRepository(completed = false),
                            FakeCustomServicesRepository(),
                            sessions,
                            FakeCalendarSync(),
                            AndroidPlatformCapabilities,
                            get<SavedStateHandle>(),
                        )
                    }
                    viewModel {
                        DebugToolsViewModel(
                            FixedAcademicTime(),
                            NoTimeOverride,
                            NoScoreOverride,
                            FakeSportLessonTemplateController(),
                            sessions,
                            FakeSessionTokenStore(signedIn = false),
                            FakeCustomServicesRepository(),
                            FakeScheduleChangeTracking(),
                            NoBarsProbe,
                            FakeMarkTracking(),
                            PaymentsTracking(FakeSessionTokenStore(signedIn = false), RecordingPaymentsScheduler()),
                        )
                    }
                    viewModel { WifiViewModel(wifi) }
                    viewModel { SeAccountViewModel(seAccount) }
                    viewModel { MyContactsViewModel(myContacts) }
                    viewModel { MyContactEditorViewModel(myContacts) }
                    viewModel { ItmoServicesViewModel(cookies, FakeDemoMode(), sessions, profile) }
                    single {
                        val io = Dispatchers.IO
                        WebFileDownloader(File("build/tmp/web-files"), AppDispatchers(io, io, Dispatchers.Main), cookies = { null })
                    }
                    viewModel { IsuMessagesViewModel(NoIsuMessages, FixedAcademicTime()) }
                    single<WidgetPreviewFactory> { NoPreviews }
                    single { ShareLinkFactory("https://widgets.alllexey.dev") }
                    single { DeviceHintPreferences(InMemoryPreferencesDataStore()) }
                    single<UpdateAction> { NoUpdateAction }
                    single { AppUpdateCopy.Download }
                },
                socialTestModule(),
            )
        }.koin
    }

    @Test
    fun signInFillsTheWindowOpensItmoIdForAResultAndTheLogoEntersTheDemo() {
        surface = ShellSurface.Auth
        show()

        compose.onNodeWithTag(AuthTestTags.CONTENT).assertIsDisplayed()
        compose.onNodeWithTag(EntryRegistry.placeholderTag(AppRoutes.Auth)).assertDoesNotExist()

        compose.onNodeWithTag(AuthTestTags.ITMO_ID_LOGIN).performClick()
        compose.waitForIdle()
        val started = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(LoginActivity::class.java.name, started.intent.component?.className)

        repeat(DEMO_TAPS) { compose.onNodeWithTag(AuthTestTags.LOGO).performClick() }
        compose.waitForIdle()
        assertEquals(1, sessions.demoStarts)
        assertEquals("Демо-режим", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun theFirstRunFlowFillsTheWindow() {
        surface = ShellSurface.Onboarding
        show()

        compose.onNodeWithTag(ONBOARDING_ROOT_TEST_TAG).assertIsDisplayed()
        compose.onNodeWithTag(EntryRegistry.placeholderTag(AppRoutes.Onboarding)).assertDoesNotExist()
    }

    @Test
    fun theMeTabRootOpensItsRoutes() {
        show()
        compose.onNodeWithTag(MeTestTags.ROOT).assertIsDisplayed()
        compose.onNodeWithTag(EntryRegistry.placeholderTag(AppRoutes.TabRoot(AppTab.ME))).assertDoesNotExist()

        assertOpens(MeTestTags.FRIENDS_ROW, overlays = listOf(AppRoutes.Friends))
        assertOpens(MeTestTags.WIDGETS_ROW, overlays = listOf(AppRoutes.Settings("WIDGETS")))
        assertOpens(MeTestTags.SETTINGS_ROW, overlays = listOf(AppRoutes.Settings()))
        assertOpens(MeTestTags.DEBUG_TOOLS_ROW, overlays = listOf(AppRoutes.DebugTools))
        // A row with buttons is tapped beside them.
        assertOpens(MeTestTags.ITMO_SERVICES_ROW, overlays = listOf(AppRoutes.ItmoServices), atStart = true)
        assertOpens(MeTestTags.ABOUT_ROW, overlays = listOf(AppRoutes.Settings("ABOUT")), atStart = true)
    }

    @Test
    fun theMeTabRootOpensTheRoutesItsStateNames() {
        show()
        compose.onNodeWithTag(MeTestTags.ROOT).assertIsDisplayed()

        assertOpens(MeTestTags.service(MeService.MY_ITMO), overlays = listOf(AppRoutes.ItmoWeb()))
        assertOpens(MeTestTags.service(MeService.ISU), overlays = listOf(AppRoutes.Isu))
        assertOpens(MeTestTags.CONTACTS_ROW, overlays = listOf(AppRoutes.MyContacts))
    }

    @Test
    fun theIsuScreenOpensTheMessagesAndTheWifiSheet() {
        show()
        act { open(AppRoutes.Isu) }
        compose.onNodeWithTag(IsuHubTestTags.ROOT).assertIsDisplayed()

        compose.onNodeWithTag(IsuHubTestTags.WIFI_ROW).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.Isu), navigator.state.overlays)
        assertEquals(listOf(AppRoutes.Wifi), navigator.state.floating)

        act { close(AppRoutes.Wifi) }
        compose.onNodeWithTag(IsuHubTestTags.MESSAGES_ROW).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.Isu, AppRoutes.IsuMessages), navigator.state.overlays)
    }

    @Test
    fun theServicesOpenIsuOnItsOwnScreenAndEveryOtherSiteInTheBrowser() {
        cookies.header = "KEYCLOAK_IDENTITY=session"
        show()
        act { open(AppRoutes.ItmoServices) }
        compose.onNodeWithTag(ItmoServicesTestTags.SIGN_IN).assertDoesNotExist()

        compose.onNodeWithTag(ItmoServicesTestTags.card(ItmoSite.ISU)).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.ItmoServices, AppRoutes.Isu), navigator.state.overlays)
        compose.onNodeWithTag(IsuHubTestTags.SITE_ROW).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.ItmoServices, AppRoutes.Isu, ItmoSite.ISU.route), navigator.state.overlays)

        act { close(ItmoSite.ISU.route); close(AppRoutes.Isu) }
        compose.onNodeWithTag(ItmoServicesTestTags.card(ItmoSite.MY_ITMO)).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.ItmoServices, AppRoutes.ItmoWeb()), navigator.state.overlays)

        act { close(AppRoutes.ItmoWeb()) }
        compose.onNodeWithTag(ItmoServicesTestTags.ROOT).performScrollToNode(hasTestTag(ItmoServicesTestTags.row(ItmoSite.BARS)))
        compose.onNodeWithTag(ItmoServicesTestTags.row(ItmoSite.BARS)).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.ItmoServices, ItmoSite.BARS.route), navigator.state.overlays)
        val page = webView(compose.activity.window.decorView)
        compose.runOnIdle { assertEquals("https://bars.itmo.ru/", shadowOf(page).lastLoadedUrl) }
    }

    @Test
    fun theServicesWithoutAnItmoIdSessionSignInForAResultAndLookAgain() {
        show()
        act { open(AppRoutes.ItmoServices) }
        compose.onNodeWithTag(ItmoServicesTestTags.SIGN_IN_ACTION).performClick()
        compose.waitForIdle()

        val started = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(BarsLoginActivity::class.java.name, started.intent.component?.className)
        assertTrue(started.intent.getBooleanExtra(BarsLoginActivity.EXTRA_ITMO_ID_TITLE, false))

        cookies.header = "KEYCLOAK_IDENTITY=session"
        compose.runOnIdle { shadowOf(compose.activity).receiveResult(started.intent, Activity.RESULT_OK, null) }
        compose.waitForIdle()
        compose.onNodeWithTag(ItmoServicesTestTags.SIGN_IN).assertDoesNotExist()
    }

    @Test
    fun aSiteOutsideTheOfficialHostsStartsAtMyItmo() {
        show()
        act { open(AppRoutes.ItmoWeb("https://example.invalid/")) }

        val page = webView(compose.activity.window.decorView)
        compose.runOnIdle { assertEquals(ItmoWebPolicy.HOME_URL, shadowOf(page).lastLoadedUrl) }
    }

    @Test
    fun pairingTheDevicesAndAClientHaveEntries() {
        val entries = shellEntries(debugTools = false)
        listOf(AppRoutes.Pairing(), AppRoutes.Devices, AppRoutes.Connection("conn-1")).forEach { route ->
            assertTrue("$route", entries.isRegistered(route))
        }
    }

    @Test
    fun myItmoInTheBrowserRendersAndClosesItself() {
        show()
        act { open(AppRoutes.ItmoWeb()) }

        compose.onNodeWithTag(ItmoWebTestTags.RELOAD).assertIsDisplayed()
        compose.onNodeWithTag(ItmoWebTestTags.CLOSE).performClick()
        compose.waitForIdle()
        assertTrue(navigator.state.overlays.isEmpty())
    }

    @Test
    fun myItmoInTheBrowserStartsAtTheSectionItWasOpenedFor() {
        show()
        act { open(AppRoutes.ItmoWeb.myItmo("/services/dormitories")) }

        val page = webView(compose.activity.window.decorView)
        compose.runOnIdle { assertEquals("https://my.itmo.ru/services/dormitories", shadowOf(page).lastLoadedUrl) }
    }

    /**
     * The web history takes Back first; without history the entry's handler is off, so `NavDisplay`'s handler, the
     * one that follows the predictive gesture, closes the screen.
     */
    @Test
    fun backOnMyItmoGoesBackInTheWebHistoryThenLeavesItToTheOverlayGesture() {
        show()
        act { open(AppRoutes.ItmoWeb()) }
        val page = webView(compose.activity.window.decorView)
        compose.runOnIdle {
            // The shadow keeps no history of its own loads: the home page, then a second one.
            shadowOf(page).pushEntryToHistory(ItmoWebPolicy.HOME_URL)
            shadowOf(page).pushEntryToHistory(SECOND_PAGE)
            assertTrue(page.canGoBack())
            shadowOf(page).webViewClient.doUpdateVisitedHistory(page, SECOND_PAGE, false)
        }
        compose.waitForIdle()

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1, shadowOf(page).goBackInvocations)
        assertEquals(listOf<AppRoute>(AppRoutes.ItmoWeb()), navigator.state.overlays)

        val screen = compose.onNodeWithTag(ShellTags.overlay(AppRoutes.ItmoWeb().toString()))
        val full = screen.getBoundsInRoot()
        compose.runOnIdle {
            compose.activity.onBackPressedDispatcher.dispatchOnBackStarted(backEvent(0f))
            compose.activity.onBackPressedDispatcher.dispatchOnBackProgressed(backEvent(0.5f))
        }
        compose.waitForIdle()
        val held = screen.getBoundsInRoot()
        assertTrue("the predictive Back shrinks the screen: $held of $full", held.right - held.left < full.right - full.left)

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1, shadowOf(page).goBackInvocations)
        assertTrue(navigator.state.overlays.isEmpty())
    }

    @Test
    fun theDemoSessionRefusesPairingTheDevicesAndMyItmo() {
        navigator.guard = { route -> ShellGate.check(route, SessionState.SignedIn(user = null, demo = true), PASSED) }
        navigator.onRefusedInDemo = { refuseInDemo(compose.activity) }
        surface = ShellSurface.Tabs(demoBanner = true)
        show()

        listOf(AppRoutes.Pairing(), AppRoutes.Devices, AppRoutes.Connection("conn-1"), AppRoutes.ItmoWeb()).forEach { route ->
            ShadowToast.reset()
            act { open(route) }
            assertEquals("$route", ShellBackStack(AppTab.ME), navigator.state)
            assertEquals("$route", compose.activity.getString(R.string.error_demo_unavailable), ShadowToast.getTextOfLatestToast())
        }
    }

    @Test
    fun wifiWithoutAnItmoIdSessionSignsInForAResultAndReadsIsuAgain() {
        show()
        act { open(AppRoutes.Wifi) }
        compose.onNodeWithTag(WifiTestTags.SIGN_IN).performClick()
        compose.waitForIdle()

        val started = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(BarsLoginActivity::class.java.name, started.intent.component?.className)
        assertTrue(started.intent.getBooleanExtra(BarsLoginActivity.EXTRA_ITMO_ID_TITLE, false))

        val reads = wifi.reads
        compose.runOnIdle { shadowOf(compose.activity).receiveResult(started.intent, Activity.RESULT_OK, null) }
        compose.waitForIdle()
        assertEquals(reads + 1, wifi.reads)
    }

    @Test
    fun theServicesOfAVtStudentOpenTheVtAccountSheetWhichSignsInForAResultAndReadsThePageAgain() {
        show()
        act { open(AppRoutes.ItmoServices) }
        compose.onNodeWithTag(ItmoServicesTestTags.row(ItmoSite.BARS)).assertExists()
        compose.onNodeWithTag(ItmoServicesTestTags.SE_ACCOUNT).assertDoesNotExist()
        compose.onNodeWithTag(ItmoServicesTestTags.row(ItmoSite.SE)).assertDoesNotExist()

        profile.studentOf("P3219")
        compose.waitForIdle()
        compose.onNodeWithTag(ItmoServicesTestTags.ROOT).performScrollToNode(hasTestTag(ItmoServicesTestTags.SE_ACCOUNT))
        compose.onNodeWithTag(ItmoServicesTestTags.SE_ACCOUNT).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.ItmoServices), navigator.state.overlays)
        assertEquals(listOf(AppRoutes.SeAccount), navigator.state.floating)

        compose.onNodeWithTag(SeAccountTestTags.SIGN_IN).performClick()
        compose.waitForIdle()
        val started = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(BarsLoginActivity::class.java.name, started.intent.component?.className)
        assertTrue(started.intent.getBooleanExtra(BarsLoginActivity.EXTRA_ITMO_ID_TITLE, false))

        val reads = seAccount.reads
        compose.runOnIdle { shadowOf(compose.activity).receiveResult(started.intent, Activity.RESULT_OK, null) }
        compose.waitForIdle()
        assertEquals(reads + 1, seAccount.reads)
    }

    @Test
    fun theUpdateOfferReadsItsKeyAndClosesItself() {
        show()
        act { open(UpdateRoutes.of(UPDATE)) }

        compose.onNodeWithTag(AppUpdateTestTags.TITLE).assertIsDisplayed()
        compose.onNode(hasTestTag(AppUpdateTestTags.VERSIONS) and hasText("2.3.0", substring = true)).assertExists()
        compose.onNodeWithTag(AppUpdateTestTags.CLOSE).performClick()
        compose.waitForIdle()
        assertTrue(navigator.state.overlays.isEmpty())
    }

    @Test
    fun theUpdateKeyRoundTripsThroughTheSavedShell() {
        val key: AppRoute = UpdateRoutes.AppUpdate(AppUpdateArgs.of(UPDATE))
        val json = Json { serializersModule = appRouteSerializersModule(UpdateRoutes.registration) }
        val serializer = PolymorphicSerializer(AppRoute::class)
        assertEquals(key, json.decodeFromString(serializer, json.encodeToString(serializer, key)))

        val saver = Nav3AppNavigator.saver(UpdateRoutes.registration)
        val shown = Nav3AppNavigator(ShellBackStack(AppTab.HOME, listOf(key)))
        val saved = with(saver) { SaverScope { true }.save(shown) }
        assertEquals(shown.state, saver.restore(checkNotNull(saved))?.state)
    }

    @Test
    fun theDebugToolsRenderInADebugRegistryAndAReleaseRegistryHasNone() {
        assertTrue(shellEntries(debugTools = true).isRegistered(AppRoutes.DebugTools))
        assertFalse(shellEntries(debugTools = false).isRegistered(AppRoutes.DebugTools))

        show()
        act { open(AppRoutes.DebugTools) }
        compose.onNodeWithTag(DebugToolsTestTags.BACK).performClick()
        compose.waitForIdle()
        assertTrue(navigator.state.overlays.isEmpty())
    }

    private fun show() {
        compose.setContent {
            // Koin Compose caches the first graph it reads for the JVM; this test's graph replaces the stopped one.
            KoinContext(koin) {
                ItmoTheme { ShellContent(navigator, shellEntries(debugTools = true), surface, onDemoSignIn = {}) }
            }
        }
        compose.waitForIdle()
    }

    private fun act(block: Nav3AppNavigator.() -> Unit) {
        compose.runOnIdle { navigator.block() }
        compose.waitForIdle()
    }

    private fun tap(tag: String, atStart: Boolean = false) {
        compose.onNodeWithTag(MeTestTags.ROOT).performScrollToNode(hasTestTag(tag))
        if (atStart) {
            compose.onNodeWithTag(tag).performTouchInput { click(centerLeft + Offset(8f, 0f)) }
        } else {
            compose.onNodeWithTag(tag).performClick()
        }
        compose.waitForIdle()
    }

    /** [tag] on the Me tab opens exactly [overlays] and [floating]; the Me tab is selected again afterwards. */
    @Test
    fun myContactsOpensTheEditorOfARowAndOfANewContactAndIsuOwnPage() {
        show()
        tap(MeTestTags.CONTACTS_ROW)
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.MyContacts), navigator.state.overlays)

        compose.onNodeWithTag(MyContactsTestTags.row("1001")).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.MyContactEditor("1001")), navigator.state.floating)
        compose.onNodeWithTag(MyContactEditorTestTags.FIELD).assertIsDisplayed()
        act { close(AppRoutes.MyContactEditor("1001")) }

        compose.onNodeWithTag(MyContactsTestTags.ADD).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.MyContactEditor()), navigator.state.floating)
        act { close(AppRoutes.MyContactEditor()) }

        compose.onNodeWithTag(MyContactsTestTags.OPEN_ISU).performClick()
        compose.waitForIdle()
        assertEquals(listOf(AppRoutes.MyContacts, AppRoutes.ItmoWeb(AppRoutes.MyContacts.ISU_PAGE)), navigator.state.overlays)
    }

    private fun assertOpens(
        tag: String,
        overlays: List<AppRoute> = emptyList(),
        floating: List<AppRoute> = emptyList(),
        atStart: Boolean = false,
    ) {
        tap(tag, atStart)
        assertEquals(tag, AppTab.ME, navigator.tab)
        assertEquals(tag, overlays, navigator.state.overlays)
        assertEquals(tag, floating, navigator.state.floating)
        act { select(AppTab.ME) }
    }

    private fun backEvent(progress: Float) = BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)

    private fun webView(view: View): WebView = checkNotNull(findWebView(view)) { "no WebView on the screen" }

    private fun findWebView(view: View): WebView? = when (view) {
        is WebView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findWebView(view.getChildAt(it)) }
        else -> null
    }

    /** What `ShellHost` shows for a refusal. */
    private fun refuseInDemo(context: Context) {
        Toast.makeText(context, R.string.error_demo_unavailable, Toast.LENGTH_SHORT).show()
    }

    /**
     * The own profile as Backend answers it. The session's user here has no id-token groups, so these groups decide
     * the VT entries of the services.
     */
    private class BackendProfile : SocialRepository by EmptySocial {
        val user = MutableStateFlow<UserSummary?>(null)
        override fun observeCurrentUser(): Flow<UserSummary?> = user

        fun studentOf(group: String) {
            user.value = UserSummary(
                isu = 100001,
                name = "Иванов Иван",
                pictureUrl = null,
                groups = listOf(UserGroup(group, 2, "ФПИиКТ")),
                sharing = UserSharing(sport = false, schedule = false),
            )
        }
    }

    private object EmptySocial : SocialRepository {

        override fun observeFriends(): Flow<LoadState<List<UserProfile>>> = flowOf(LoadState.Content(emptyList()))
        override fun observeRequests(): Flow<LoadState<FriendRequests>> =
            flowOf(LoadState.Content(FriendRequests.EMPTY))
        override fun observeCurrentUser(): Flow<UserSummary?> = flowOf(null)
        override val currentFriends: List<UserProfile>? = emptyList()
        override suspend fun refresh() = Unit
        override suspend fun userFriends(isu: Int): AppResult<List<UserProfile>> = error("not on the Me tab")
        override suspend fun profile(isu: Int): AppResult<UserProfile> = error("not on the Me tab")
        override suspend fun lookup(isus: List<Int>): AppResult<List<UserProfile>> = error("not on the Me tab")
        override suspend fun sendRequest(isu: Int): AppResult<UserProfile> = error("not on the Me tab")
        override suspend fun acceptRequest(isu: Int): AppResult<UserProfile> = error("not on the Me tab")
        override suspend fun rejectRequest(isu: Int): AppResult<UserProfile> = error("not on the Me tab")
        override suspend fun cancelRequest(isu: Int): AppResult<UserProfile> = error("not on the Me tab")
        override suspend fun removeFriend(isu: Int): AppResult<UserProfile> = error("not on the Me tab")
    }

    /** The widgets gallery gets empty views. */
    private object NoPreviews : WidgetPreviewFactory {
        override fun create(context: Context, scope: CoroutineScope, settings: WidgetPreviewSettings): WidgetPreview =
            object : WidgetPreview {
                override val view: View = View(context)
                override fun bind(settings: WidgetPreviewSettings) = Unit
            }
    }

    /** ISU holds one e-mail of the user. */
    private class OneContact : MyContactsRepository {
        override val contacts = MutableStateFlow<MyContacts?>(null)
        override suspend fun load(): AppResult<MyContactsRead> {
            val read = MyContacts(listOf(MyContact("1001", MyContactKind.EMAIL, "anna@example.com")))
            contacts.value = read
            return AppResult.Success(MyContactsRead.Ready(read))
        }
        override suspend fun add(kind: MyContactKind, value: String): AppResult<MyContactsWrite> = AppResult.Failure(AppError.Unknown())
        override suspend fun replace(id: String, value: String): AppResult<MyContactsWrite> = AppResult.Failure(AppError.Unknown())
        override suspend fun delete(id: String): AppResult<MyContactsWrite> = AppResult.Failure(AppError.Unknown())
    }

    /** ISU wants the user every time: the phone has no ITMO.ID session. */
    private class NoSeSession : SeAccountRepository {
        var reads = 0
        override suspend fun load(): AppResult<SeAccountAccess> {
            reads++
            return AppResult.Success(SeAccountAccess.SignInRequired)
        }
    }

    private class NoIsuSession : WifiRepository {
        var reads = 0
        override suspend fun load(): AppResult<WifiAccess> {
            reads++
            return AppResult.Success(WifiAccess.SignInRequired)
        }
    }

    /** The phone's web store: no ITMO.ID session until [header] has its cookie. */
    private class PhoneCookies : ItmoIdCookies {
        var header: String? = null
        override suspend fun cookieHeader(url: String): String? = header
        override suspend fun store(url: String, setCookies: List<String>) = Unit
    }

    /** ISU wants the user: the messages screen shows its sign-in state. */
    private object NoIsuMessages : IsuMessagesRepository {
        override suspend fun page(folder: IsuFolder, number: Int): AppResult<IsuMessagesPage> = AppResult.Failure(AppError.Unauthorized)
        override suspend fun download(attachment: IsuAttachment): AppResult<AttachmentFile> = AppResult.Failure(AppError.Unauthorized)
    }

    private object NoUpdateAction : UpdateAction {
        override fun start(activity: Activity, unsupported: Boolean, onFailed: () -> Unit) = Unit
    }

    private object NoTimeOverride : AcademicTimeOverrideController {
        override fun getOverrideDate(): LocalDate? = null
        override fun setOverrideDate(date: LocalDate?) = Unit
    }

    private object NoScoreOverride : SportScoreOverrideController {
        override fun getOverride(): SportScoreOverride? = null
        override fun setOverride(value: SportScoreOverride?) = Unit
    }

    private object NoBarsProbe : BarsSessionProbe {
        override fun start() = Unit
    }

    private class FakeAppUpdateRepository : AppUpdateRepository {
        override suspend fun loadUpdate(): AppUpdate? = null
        override suspend fun reminder() = AppUpdateReminder(AppVersionName("2.2.0"), Instant.fromEpochMilliseconds(0))
        override suspend fun markNotified() = Unit
        override suspend fun skip(version: AppVersionName) = Unit
    }

    private companion object {
        const val DEMO_TAPS = 5
        const val SECOND_PAGE = "https://my.itmo.ru/test/second"
        val PASSED = OnboardingStatus.PASSED
        val UPDATE = AppUpdate(AppVersionName("2.2.0"), AppVersionName("2.3.0"), note = "", unsupported = false)
    }
}
