package dev.alllexey.itmowidgets.app.shell.entries

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.WebChromeClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.material.snackbar.Snackbar
import dev.alllexey.itmowidgets.BuildConfig
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.app.shell.ActivityRoutes
import dev.alllexey.itmowidgets.app.shell.EntryRegistry
import dev.alllexey.itmowidgets.app.shell.Nav3AppNavigator
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.OpenDecision
import dev.alllexey.itmowidgets.core.navigation.ShareLinkFactory
import dev.alllexey.itmowidgets.core.storage.DeviceHintPreferences
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.UiTextResolver
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.resolve
import dev.alllexey.itmowidgets.core.ui.messageRes
import dev.alllexey.itmowidgets.core.ui.permission.RequestNotificationPermission
import dev.alllexey.itmowidgets.core.ui.spoiler.SpoilerCropResult
import dev.alllexey.itmowidgets.di.KoinStarter
import dev.alllexey.itmowidgets.feature.auth.presentation.AuthViewModel
import dev.alllexey.itmowidgets.feature.auth.ui.AuthRoute
import dev.alllexey.itmowidgets.feature.auth.ui.confirmDemoEntry
import dev.alllexey.itmowidgets.feature.connections.data.BiometricDeviceUnlock
import dev.alllexey.itmowidgets.feature.connections.domain.DeviceUnlock
import dev.alllexey.itmowidgets.feature.connections.domain.DeviceUnlockResult
import dev.alllexey.itmowidgets.feature.connections.presentation.AccountDeletionViewModel
import dev.alllexey.itmowidgets.feature.connections.presentation.ConnectedClientViewModel
import dev.alllexey.itmowidgets.feature.connections.presentation.DevicesViewModel
import dev.alllexey.itmowidgets.feature.connections.presentation.PairingViewModel
import dev.alllexey.itmowidgets.feature.connections.ui.AccountDeletionRoute
import dev.alllexey.itmowidgets.feature.connections.ui.ConnectionRoute
import dev.alllexey.itmowidgets.feature.connections.ui.DevicesRoute
import dev.alllexey.itmowidgets.feature.connections.ui.PairingSheetRoute
import dev.alllexey.itmowidgets.feature.connections.ui.scanPairingLink
import dev.alllexey.itmowidgets.feature.debug.presentation.DebugToolsViewModel
import dev.alllexey.itmowidgets.feature.debug.ui.DebugToolsScreen
import dev.alllexey.itmowidgets.feature.debug.ui.debugToolsActions
import dev.alllexey.itmowidgets.feature.debug.ui.handleDebugToolsEvent
import dev.alllexey.itmowidgets.feature.me.presentation.MeViewModel
import dev.alllexey.itmowidgets.feature.me.ui.IsuHubActions
import dev.alllexey.itmowidgets.feature.me.ui.IsuHubScreen
import dev.alllexey.itmowidgets.feature.me.ui.MeActions
import dev.alllexey.itmowidgets.feature.me.ui.MeHost
import dev.alllexey.itmowidgets.feature.me.ui.MeRoute
import dev.alllexey.itmowidgets.feature.me.ui.openProjectLink
import dev.alllexey.itmowidgets.feature.me.ui.shareOwnProfile
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactEditorViewModel
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsViewModel
import dev.alllexey.itmowidgets.feature.mycontacts.ui.MyContactEditorRoute
import dev.alllexey.itmowidgets.feature.mycontacts.ui.MyContactsRoute
import dev.alllexey.itmowidgets.feature.onboarding.presentation.OnboardingViewModel
import dev.alllexey.itmowidgets.feature.onboarding.ui.OnboardingContent
import dev.alllexey.itmowidgets.feature.onboarding.ui.canStepBack
import dev.alllexey.itmowidgets.feature.onboarding.ui.handleOnboardingEvent
import dev.alllexey.itmowidgets.feature.onboarding.ui.onNotificationsEnabled
import dev.alllexey.itmowidgets.feature.onboarding.ui.onboardingActions
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountViewModel
import dev.alllexey.itmowidgets.feature.seaccount.ui.SeAccountRoute
import dev.alllexey.itmowidgets.feature.settings.presentation.SettingsPage
import dev.alllexey.itmowidgets.feature.settings.ui.CALENDAR_PERMISSIONS
import dev.alllexey.itmowidgets.feature.update.navigation.UpdateRoutes
import dev.alllexey.itmowidgets.feature.update.ui.AppUpdateCopy
import dev.alllexey.itmowidgets.feature.update.ui.AppUpdateRoute
import dev.alllexey.itmowidgets.feature.update.ui.UpdateAction
import dev.alllexey.itmowidgets.feature.update.ui.toBundle
import dev.alllexey.itmowidgets.feature.web.data.WebFile
import dev.alllexey.itmowidgets.feature.web.data.WebFileDownloader
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSite
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSites
import dev.alllexey.itmowidgets.feature.web.domain.ItmoWebPolicy
import dev.alllexey.itmowidgets.feature.web.domain.WebDownload
import dev.alllexey.itmowidgets.feature.web.presentation.ItmoServicesViewModel
import dev.alllexey.itmowidgets.feature.web.ui.ItmoBrowser
import dev.alllexey.itmowidgets.feature.web.ui.ItmoServicesActions
import dev.alllexey.itmowidgets.feature.web.ui.ItmoServicesRoute
import dev.alllexey.itmowidgets.feature.web.ui.ItmoWebContent
import dev.alllexey.itmowidgets.feature.web.ui.openExternalPage
import dev.alllexey.itmowidgets.feature.wifi.domain.ItmoWifi
import dev.alllexey.itmowidgets.feature.wifi.presentation.WifiViewModel
import dev.alllexey.itmowidgets.feature.wifi.ui.WifiRoute
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import kotlinx.coroutines.launch
import org.koin.core.parameter.parametersOf

/**
 * The account keys: sign-in and the first-run flow (the gate
 * surfaces), «Устройства», a client's screen and the «Подключить устройство» sheet, the account deletion, My ITMO in the browser, `ИСУ` and its Wi-Fi sheet, the update offer keyed by the feature's
 * [UpdateRoutes.AppUpdate], and the debug tools when [debugTools] (debug builds only, as the Me row that opens them).
 * The shell's guard refuses pairing, «Устройства» and the websites in the demo session before they open.
 */
internal fun EntryRegistry.Builder.accountEntries(debugTools: Boolean) {
    entry<AppRoutes.Auth> { _, _ -> AuthEntry() }
    entry<AppRoutes.Onboarding> { _, _ -> OnboardingEntry() }
    entry<AppRoutes.Pairing> { key, navigator -> PairingEntry(key.link, key.appLink, onClose = { navigator.close(key) }) }
    entry<AppRoutes.Devices> { key, navigator ->
        val viewModel: DevicesViewModel = entryViewModel()
        DevicesRoute(
            viewModel = viewModel,
            onBack = { navigator.close(key) },
            onConnect = { navigator.open(AppRoutes.Pairing()) },
            onEnableServer = { navigator.open(AppRoutes.Settings(SERVICES_PAGE)) },
            onOpenClient = { navigator.open(AppRoutes.Connection(it)) },
        )
    }
    entry<AppRoutes.Connection> { key, navigator -> ConnectionEntry(key.id, navigator, onBack = { navigator.close(key) }) }
    entry<AppRoutes.AccountDeletion> { key, navigator ->
        val viewModel: AccountDeletionViewModel = entryViewModel()
        AccountDeletionRoute(viewModel, onBack = { navigator.close(key) })
    }
    entry<AppRoutes.ItmoWeb> { key, navigator -> ItmoWebEntry(key.url, onClose = { navigator.close(key) }) }
    entry<AppRoutes.ItmoServices> { key, navigator -> ItmoServicesEntry(navigator, onBack = { navigator.close(key) }) }
    entry<AppRoutes.Isu> { key, navigator ->
        IsuHubScreen(
            IsuHubActions(
                onBack = { navigator.close(key) },
                onOpenMessages = { navigator.open(AppRoutes.IsuMessages) },
                onOpenWifi = { navigator.open(AppRoutes.Wifi) },
                onOpenSite = { navigator.open(ItmoSite.ISU.route) },
            )
        )
    }
    entry<AppRoutes.Wifi> { key, navigator ->
        WifiEntry(
            onClose = { navigator.close(key) },
            // The browser is a screen under the sheet, so the sheet goes once the browser opens.
            onOpenIsu = {
                (navigator.open(AppRoutes.ItmoWeb(ItmoWifi.ISU_PAGE_URL)) == OpenDecision.OPEN).also { opened ->
                    if (opened) navigator.close(key)
                }
            },
        )
    }
    entry<AppRoutes.SeAccount> { key, navigator -> SeAccountEntry(onClose = { navigator.close(key) }) }
    entry<AppRoutes.MyContacts> { key, navigator ->
        MyContactsEntry(onBack = { navigator.close(key) }, onOpenRoute = { navigator.open(it) })
    }
    entry<AppRoutes.MyContactEditor> { key, navigator ->
        MyContactEditorEntry(
            id = key.id,
            onClose = { navigator.close(key) },
            // ISU's page is a screen under the sheet, so the sheet goes once it opens.
            onOpenRoute = { route -> if (navigator.open(route) == OpenDecision.OPEN) navigator.close(key) },
        )
    }
    entry<UpdateRoutes.AppUpdate>(args = { it.args.toBundle() }) { key, navigator ->
        AppUpdateEntry(onClose = { navigator.close(key) })
    }
    if (debugTools) {
        entry<AppRoutes.DebugTools> { key, navigator -> DebugToolsEntry(onBack = { navigator.close(key) }) }
    }
}

/**
 * The Me tab's root: `MeRoute` with its ViewModel in the root's own store. Its rows open the
 * social screens, the settings (their widgets and about pages for the rows of those names), «Устройства» and, in
 * debug builds, the debug tools through [navigator], as do the routes the state names: the user's own person card,
 * `Мои контакты` and the websites of the services row, which the shell's guard refuses in the demo
 * session. Sharing and the project pages go through the Android helpers of `MeHost.kt`.
 */
@Composable
internal fun MeTabRoot(navigator: Nav3AppNavigator) {
    val context = LocalContext.current
    val viewModel: MeViewModel = entryViewModel()
    val actions = remember(navigator, context) { meActions(navigator, context) }
    MeRoute(actions, showDebugTools = BuildConfig.DEBUG && !MeHost.releaseLook, viewModel = viewModel)
}

private fun meActions(navigator: Nav3AppNavigator, context: Context) = MeActions(
    onOpenFriends = { navigator.open(AppRoutes.Friends) },
    onOpenConnection = { navigator.open(AppRoutes.Settings(SERVICES_PAGE)) },
    onOpenDevices = { navigator.open(AppRoutes.Devices) },
    onOpenWidgets = { navigator.open(AppRoutes.Settings(SettingsPage.WIDGETS.name)) },
    onOpenMap = { navigator.open(AppRoutes.CampusMap()) },
    onOpenItmoServices = { navigator.open(AppRoutes.ItmoServices) },
    onOpenSettings = { navigator.open(AppRoutes.Settings()) },
    onOpenAbout = { navigator.open(AppRoutes.Settings(SettingsPage.ABOUT.name)) },
    onOpenDebugTools = { navigator.open(AppRoutes.DebugTools) },
    onOpenRoute = { route -> navigator.open(route) },
    onShareProfile = { name, isu ->
        context.shareOwnProfile(KoinStarter.ensureStarted(context).get<ShareLinkFactory>(), name, isu)
    },
    onOpenProjectLink = { link -> context.openProjectLink(link) },
)

/** Sign-in: ITMO ID in `LoginActivity` for a result; five taps on the logo enter the demo. */
@Composable
private fun AuthEntry() {
    val context = LocalContext.current
    val view = LocalView.current
    val viewModel: AuthViewModel = entryViewModel()
    val login = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) viewModel.clearError()
    }
    AuthRoute(
        onSignInWithItmoId = { login.launch(ActivityRoutes.login(context)) },
        onDemoStarted = { message -> confirmDemoEntry(context, view, message) },
        viewModel = viewModel,
    )
}

/**
 * The first-run flow: the notification permission, the calendar permission (granted, the sync turns on), the
 * consent sheet in this entry's saved state, and Back as a step back from the second step on. The shell leaves the
 * flow on its own once the first-run flag is set.
 */
@Composable
private fun OnboardingEntry() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: OnboardingViewModel = entryViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbars = remember { SnackbarHostState() }
    var consent by rememberSaveable { mutableStateOf(false) }
    val showSnackbar: (Int) -> Unit = { message ->
        scope.launch { snackbars.showSnackbar(resources.getString(message), duration = SnackbarDuration.Long) }
    }
    val notifications = rememberLauncherForActivityResult(RequestNotificationPermission()) { granted ->
        viewModel.onNotificationPermission(granted)
    }
    val calendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.isNotEmpty() && results.values.all { it }) viewModel.onCalendarAccessGranted()
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.onNotificationsEnabled(context)
        onPauseOrDispose { }
    }
    BackHandler(enabled = state.canStepBack) { viewModel.back() }
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                context.handleOnboardingEvent(
                    event,
                    notifications,
                    askCalendar = { calendar.launch(CALENDAR_PERMISSIONS) },
                    showSnackbar = showSnackbar,
                )
            }
        }
    }
    val actions = remember(viewModel) { onboardingActions(viewModel, onShowConsent = { consent = it }) }
    OnboardingContent(state = state, actions = actions, consentShown = consent, snackbars = snackbars)
}

/**
 * «Подключить устройство»: Google's code scanner runs in Play services, the screen lock is `BiometricPrompt` on this
 * activity. A [link] from an App Link ([appLink]) or a client's renewal scan is read once, not again after recreation.
 */
@Composable
private fun PairingEntry(link: String?, appLink: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val unlock = rememberDeviceUnlock()
    val viewModel: PairingViewModel = entryViewModel()
    var linkRead by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(link) {
        if (link != null && !linkRead) {
            linkRead = true
            if (appLink) viewModel.onAppLink(link) else viewModel.onScanned(link)
        }
    }
    PairingSheetRoute(
        viewModel = viewModel,
        unlock = unlock,
        onScan = { scanPairingLink(context, viewModel::onScanned, viewModel::onScannerUnavailable) },
        onClose = onClose,
    )
}

/** A connected client; its renewal scans the client's QR and continues in the pairing sheet. */
@Composable
private fun ConnectionEntry(id: String, navigator: Nav3AppNavigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val unlock = rememberDeviceUnlock()
    val viewModel: ConnectedClientViewModel = viewModel {
        KoinStarter.ensureStarted(context).get<ConnectedClientViewModel> { parametersOf(id) }
    }
    ConnectionRoute(
        viewModel = viewModel,
        unlock = unlock,
        onBack = onBack,
        onScan = { scanPairingLink(context, { navigator.open(AppRoutes.Pairing(link = it)) }, {}) },
    )
}

/** The screen lock on this activity; MainActivity is a FragmentActivity, a host without fragments (a test) has none. */
@Composable
private fun rememberDeviceUnlock(): DeviceUnlock {
    val activity = LocalActivity.current
    return remember(activity) {
        (activity as? FragmentActivity)?.let { BiometricDeviceUnlock(it, UiTextResolver { text -> text.resolve() }) }
            ?: DeviceUnlock { DeviceUnlockResult.NOT_SET_UP }
    }
}

/**
 * `Сервисы ИТМО`: ISU's card opens ISU's own screen, every other site the browser; `Войти через ITMO.ID` runs the
 * BARS sign-in for its ITMO.ID cookies, as the Wi-Fi sheet does, and the screen looks for the session again after it.
 */
@Composable
private fun ItmoServicesEntry(navigator: Nav3AppNavigator, onBack: () -> Unit) {
    val viewModel: ItmoServicesViewModel = entryViewModel()
    val signIn = rememberBarsLogin(onSignedIn = viewModel::refresh, intent = ActivityRoutes::itmoIdLogin)
    ItmoServicesRoute(
        viewModel,
        ItmoServicesActions(
            onBack = onBack,
            onSignIn = signIn,
            onOpenSite = { site -> navigator.open(if (site == ItmoSite.ISU) AppRoutes.Isu else site.route) },
            onOpenSeAccount = { navigator.open(AppRoutes.SeAccount) },
        ),
    )
}

/**
 * A university website in the browser: one [ItmoBrowser] whose history, page and failure survive recreation in this
 * entry's saved state. Back goes back in the browser's history first; without history the shell's overlay handler
 * takes it, so the predictive gesture previews closing the screen. A file a page offers is saved by
 * [WebFileDownloader] and handed to an app that views it; a page's file field opens the system's picker.
 */
@Composable
private fun ItmoWebEntry(url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbars = remember { SnackbarHostState() }
    val say: (String) -> Unit = remember(scope, snackbars) {
        { text -> scope.launch { snackbars.showSnackbar(text, duration = SnackbarDuration.Long) } }
    }
    val linkFailed = resources.getString(R.string.link_open_failed)
    val downloadStarted = UiText.Res(AccountStrings.itmo_web_download_started).asString()
    val downloadFailed = UiText.Res(AccountStrings.itmo_web_download_failed).asString()
    val fileOpenFailed = UiText.Res(AccountStrings.itmo_web_file_open_failed).asString()
    val linkCopied = UiText.Res(AccountStrings.itmo_web_link_copied).asString()
    val openExternal: (String) -> Unit = remember(context, say, linkFailed) {
        { page -> openExternalPage(context, page) { say(linkFailed) } }
    }
    val downloader = remember(context) { KoinStarter.ensureStarted(context).get<WebFileDownloader>() }
    val download: (WebDownload) -> Unit = remember(context, scope, downloader, say) {
        { request ->
            say(downloadStarted)
            scope.launch {
                val file = downloader.download(request)
                when {
                    file == null -> say(downloadFailed)
                    !openDownloadedFile(context, file) -> say(fileOpenFailed)
                }
            }
        }
    }
    // The page's file field waits for exactly one answer: the picker's result, or none when it could not open.
    var chosen by remember { mutableStateOf<((Array<Uri>?) -> Unit)?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        chosen?.invoke(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        chosen = null
    }
    val chooseFiles: (Intent, (Array<Uri>?) -> Unit) -> Boolean = remember(picker) {
        { intent, onChosen ->
            chosen?.invoke(null)
            chosen = onChosen
            try {
                picker.launch(intent)
                true
            } catch (_: ActivityNotFoundException) {
                chosen = null
                false
            }
        }
    }
    val startUrl = remember(url) { ItmoWebPolicy.startUrl(url) }
    val saver = remember(openExternal, startUrl, download, chooseFiles) {
        Saver<ItmoBrowser, Bundle>(
            save = { it.save() },
            restore = { saved -> ItmoBrowser(openExternal, startUrl, download, chooseFiles).apply { restore(saved) } },
        )
    }
    val browser = rememberSaveable(saver = saver) {
        ItmoBrowser(openExternal, startUrl, download, chooseFiles).apply { restore(null) }
    }
    BackHandler(enabled = browser.canGoBack) { if (!browser.goBack()) onClose() }
    // «Версия для ПК» is remembered per site; the page follows the site it is on.
    val hints = remember(context) { KoinStarter.ensureStarted(context).get<DeviceHintPreferences>() }
    val desktopSites by hints.observeDesktopSites().collectAsStateWithLifecycle(initialValue = emptySet())
    val site = ItmoSites.of(browser.lastTrustedUrl.toUri().host)
    LaunchedEffect(site, desktopSites) { browser.applyDesktop(site?.id in desktopSites) }
    LifecycleResumeEffect(browser) {
        browser.onResume()
        onPauseOrDispose { browser.onPause() }
    }
    ItmoWebContent(
        browser = browser,
        onClose = onClose,
        onCopyLink = { page ->
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(null, page))
            // Android 13 and later show their own confirmation of a copy.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say(linkCopied)
        },
        onShare = { page -> sharePage(context, page) { say(linkFailed) } },
        snackbarHostState = snackbars,
        onToggleDesktop = site?.let { shown -> { scope.launch { hints.setDesktopSite(shown.id, !browser.desktop) } } },
    )
}

/**
 * The Wi-Fi sheet. `Открыть ИСУ` opens ISU's Wi-Fi page in the app's browser ([onOpenIsu], false when the shell
 * refuses it, as in the demo: the page then opens outside the app); `Войти через ITMO.ID` runs the BARS sign-in for
 * its ITMO.ID cookies and reads ISU again after it.
 */
@Composable
private fun WifiEntry(onClose: () -> Unit, onOpenIsu: () -> Boolean) {
    val viewModel: WifiViewModel = entryViewModel()
    val signIn = rememberBarsLogin(onSignedIn = viewModel::start, intent = ActivityRoutes::itmoIdLogin)
    WifiRoute(onClose = onClose, onSignIn = signIn, onOpenIsu = onOpenIsu, viewModel = viewModel)
}

/**
 * The sheet `Учётная запись ВТ`. `Войти через ITMO.ID` runs the BARS sign-in for its ITMO.ID cookies, as the Wi-Fi
 * sheet does, and reads se.ifmo.ru again after it.
 */
@Composable
private fun SeAccountEntry(onClose: () -> Unit) {
    val viewModel: SeAccountViewModel = entryViewModel()
    val signIn = rememberBarsLogin(onSignedIn = viewModel::start, intent = ActivityRoutes::itmoIdLogin)
    SeAccountRoute(onClose = onClose, onSignIn = signIn, viewModel = viewModel)
}

/**
 * `Мои контакты`. `Войти через ITMO.ID` runs the BARS sign-in for its ITMO.ID cookies, as the Wi-Fi sheet does, and
 * reads ISU again after it.
 */
@Composable
private fun MyContactsEntry(onBack: () -> Unit, onOpenRoute: (AppRoute) -> Unit) {
    val viewModel: MyContactsViewModel = entryViewModel()
    val signIn = rememberBarsLogin(onSignedIn = viewModel::start, intent = ActivityRoutes::itmoIdLogin)
    MyContactsRoute(onBack = onBack, onOpenRoute = onOpenRoute, onSignIn = signIn, viewModel = viewModel)
}

/** The editor of one contact of `Мои контакты`; a failure before ISU answered is a snackbar over the sheet. */
@Composable
private fun MyContactEditorEntry(id: String?, onClose: () -> Unit, onOpenRoute: (AppRoute) -> Unit) {
    val view = LocalView.current
    val viewModel: MyContactEditorViewModel = entryViewModel()
    MyContactEditorRoute(
        id = id,
        viewModel = viewModel,
        onClose = onClose,
        onOpenRoute = onOpenRoute,
        onFailure = { error -> Snackbar.make(view, error.messageRes(), Snackbar.LENGTH_SHORT).show() },
    )
}

/** The update offer in the distribution's wording: its update button runs the `UpdateAction` on this activity. */
@Composable
private fun AppUpdateEntry(onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val koin = remember(context) { KoinStarter.ensureStarted(context) }
    val updateAction = remember(koin) { koin.get<UpdateAction>() }
    AppUpdateRoute(
        onUpdate = { unsupported, onFailed ->
            if (activity != null) updateAction.start(activity, unsupported, onFailed) else onFailed()
        },
        onClose = onClose,
        copy = remember(koin) { koin.get<AppUpdateCopy>() },
    )
}

/** The debug tools, only ever registered in debug builds; overrides recreate the activity. */
@Composable
private fun DebugToolsEntry(onBack: () -> Unit) {
    val activity = LocalActivity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: DebugToolsViewModel = entryViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event -> activity?.handleDebugToolsEvent(event) }
        }
    }
    val actions = remember(viewModel, onBack) { debugToolsActions(viewModel, onBack) }
    DebugToolsScreen(state, actions)
}

/**
 * The system photo picker, then the square crop screen (`SpoilerCropActivity`); a device without a picker answers
 * [SpoilerCropResult.Failed]. The first-run flow and the QR widget's
 * settings page pick with it.
 */
@Composable
internal fun rememberSpoilerImagePicker(onResult: (SpoilerCropResult) -> Unit): () -> Unit {
    val currentOnResult by rememberUpdatedState(onResult)
    val crop = rememberLauncherForActivityResult(ActivityRoutes.spoilerCrop()) { currentOnResult(it) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) crop.launch(uri)
    }
    return remember(pick) {
        {
            try {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (_: ActivityNotFoundException) {
                currentOnResult(SpoilerCropResult.Failed)
            }
        }
    }
}

/**
 * Koin's definition of [VM] in this entry's own store, with the entry's `SavedStateHandle` (its arguments, seeded by
 * the shell) as Koin's `koinViewModel()` passes it.
 */
@Composable
private inline fun <reified VM : ViewModel> entryViewModel(): VM {
    val context = LocalContext.current
    return viewModel { KoinStarter.ensureStarted(context).get<VM> { parametersOf(createSavedStateHandle()) } }
}

/** `SettingsPage.SERVICES`: «Сервер ITMO.Widgets». */
private const val SERVICES_PAGE = "SERVICES"

/** Hands a file the browser saved to an app that views its type, with a one-off read grant; false when none does. */
private fun openDownloadedFile(context: Context, file: WebFile): Boolean {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file.file)
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, file.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        context.startActivity(view)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** The system's share sheet with the page's address; [onFailed] when nothing can take it. */
private fun sharePage(context: Context, url: String, onFailed: () -> Unit) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        onFailed()
    }
}
