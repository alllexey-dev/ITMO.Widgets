package dev.alllexey.itmowidgets.core.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import dev.alllexey.itmoapi.core.MOSCOW
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.client.BackendClient
import dev.alllexey.itmowidgets.client.ClientVersion
import dev.alllexey.itmowidgets.client.connections.ConnectionsApi
import dev.alllexey.itmowidgets.client.moderation.ModerationNoticesApi
import dev.alllexey.itmowidgets.client.users.UsersApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.coroutines.systemAppDispatchers
import dev.alllexey.itmowidgets.core.debug.DebugBuild
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.diagnostics.IosAppDiagnostics
import dev.alllexey.itmowidgets.core.diagnostics.OsLogAppLog
import dev.alllexey.itmowidgets.core.files.AttachmentFolders
import dev.alllexey.itmowidgets.core.files.IosAttachmentFiles
import dev.alllexey.itmowidgets.core.navigation.ShareLinkFactory
import dev.alllexey.itmowidgets.core.network.BackendOrigin
import dev.alllexey.itmowidgets.core.network.asBackendTokenSource
import dev.alllexey.itmowidgets.core.network.darwinHttpEngine
import dev.alllexey.itmowidgets.core.platform.AppBundleVersion
import dev.alllexey.itmowidgets.core.platform.AppForeground
import dev.alllexey.itmowidgets.core.platform.BundleIdentifiers
import dev.alllexey.itmowidgets.core.platform.IosAppForeground
import dev.alllexey.itmowidgets.core.platform.IosClientVersion
import dev.alllexey.itmowidgets.core.platform.IosCoreHost
import dev.alllexey.itmowidgets.core.platform.IosPlatformActions
import dev.alllexey.itmowidgets.core.platform.IosPlatformCapabilities
import dev.alllexey.itmowidgets.core.platform.PlatformActions
import dev.alllexey.itmowidgets.core.platform.PlatformCapabilities
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.services.IosBackendGate
import dev.alllexey.itmowidgets.core.session.AppGroupSessionDataCleaner
import dev.alllexey.itmowidgets.core.session.KeychainSessionDataCleaner
import dev.alllexey.itmowidgets.core.session.KeychainTokenStorage
import dev.alllexey.itmowidgets.core.session.RefreshRejections
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.session.SessionSnapshotWriter
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.core.session.WebsiteDataSessionDataCleaner
import dev.alllexey.itmowidgets.core.session.myItmoRefreshGuard
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.AppGroupDirectory
import dev.alllexey.itmowidgets.core.storage.AppGroupSnapshotWriter
import dev.alllexey.itmowidgets.core.storage.AppearancePreferences
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.storage.CrossProcessLock
import dev.alllexey.itmowidgets.core.storage.DeviceHintPreferences
import dev.alllexey.itmowidgets.core.storage.SignInLabelPreferences
import dev.alllexey.itmowidgets.core.connections.SignInLabel
import dev.alllexey.itmowidgets.core.text.AppLanguage
import dev.alllexey.itmowidgets.core.storage.ExpiringSuspensionGuard
import dev.alllexey.itmowidgets.core.storage.FileCrossProcessLock
import dev.alllexey.itmowidgets.core.storage.SuspensionGuard
import dev.alllexey.itmowidgets.core.storage.UiBackgroundTime
import dev.alllexey.itmowidgets.core.storage.BackendUploadPreferences
import dev.alllexey.itmowidgets.core.storage.InstallIdPreferences
import dev.alllexey.itmowidgets.core.storage.BellPreferences
import dev.alllexey.itmowidgets.core.storage.IosAppDirectories
import dev.alllexey.itmowidgets.core.storage.KeychainSecureStore
import dev.alllexey.itmowidgets.core.storage.MarkSourcePreferences
import dev.alllexey.itmowidgets.core.settings.HomePassVisibility
import dev.alllexey.itmowidgets.core.storage.PushCategoryPreferences
import dev.alllexey.itmowidgets.core.storage.QrSettingsPreferences
import dev.alllexey.itmowidgets.core.storage.RetiredPreferenceKeys
import dev.alllexey.itmowidgets.core.storage.PaymentsCheckPreferences
import dev.alllexey.itmowidgets.core.storage.ScheduleCheckPreferences
import dev.alllexey.itmowidgets.core.storage.SecureStore
import dev.alllexey.itmowidgets.core.storage.ServicesOptInPreferences
import dev.alllexey.itmowidgets.core.storage.SportSignSelectorPreferences
import dev.alllexey.itmowidgets.core.storage.UtilityStorage
import dev.alllexey.itmowidgets.core.storage.WidgetReloader
import dev.alllexey.itmowidgets.core.storage.WidgetSettingsPreferences
import dev.alllexey.itmowidgets.core.storage.preferencesDataStoreFile
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.core.time.DefaultAcademicTimeProvider
import dev.alllexey.itmowidgets.core.time.LaunchAcademicDate
import io.ktor.client.engine.HttpClientEngine
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.LocalDate
import org.koin.core.module.Module
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.qualifier.named
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * The core bindings of the iOS app process, what `:app`'s Koin modules give Android: storage, the
 * session, both network clients over one Darwin engine and Core 2.0's users API, time, dispatchers, the application
 * scope, logs with the crash journal, the Backend gate, platform actions and capabilities, the app's foreground, the share links and the
 * session cleaners. Each type is defined here once.
 *
 * Not here (one graph per binding): `DemoMode` and `SessionRepository` come from `authDataModule`, `FcmTokenSync`
 * from `accountIosModule`, `AppNotifier` from [iosBackgroundModule].
 *
 * [backendOrigin] is the build's Backend, from the app's Info.plist ([BackendOrigin]), and the site the share links
 * name, as Android's `WIDGETS_BASE_URL` is both; [appVersion] its marketing version ([AppBundleVersion]);
 * [clientVersion] the build every Backend request names in `X-App-Version` ([IosClientVersion]; `X-Client` comes
 * from the same bundle with [InstallIdPreferences]); [academicDate] the academic date a Debug build's launch argument
 * pins ([LaunchAcademicDate]), null for the real one.
 */
@OptIn(ExperimentalNativeApi::class)
fun iosCoreModule(
    host: IosCoreHost,
    backendOrigin: String = BackendOrigin.fromMainBundle(),
    appVersion: String = AppBundleVersion.fromMainBundle(),
    clientVersion: ClientVersion = IosClientVersion.fromMainBundle(),
    academicDate: LocalDate? = null
): Module = module {
    single<WidgetReloader> { host }
    single { clientVersion }
    single { DebugBuild(Platform.isDebugBinary) }
    single { ShareLinkFactory(backendOrigin) }
    single<PlatformActions> { IosPlatformActions(host) }
    single<PlatformCapabilities> { IosPlatformCapabilities }
    single<AppForeground> { IosAppForeground }

    single<AppLog> { OsLogAppLog() }
    // The crash journal file: the app's own, never backed up (IosCrashHook writes it as the process ends).
    single {
        val crashFile = get<AppDirectories>().noBackup / IosAppDiagnostics.CRASH_FILE
        IosAppDiagnostics(get(), get(), AtomicTextFile(crashFile))
    } binds arrayOf(AppDiagnostics::class)
    single<Clock> { Clock.System }
    single<AppDispatchers> { systemAppDispatchers() }
    // The application scope, as Android's `CoroutinesModule`: work a screen starts that must outlive it.
    single<CoroutineScope> { CoroutineScope(SupervisorJob() + get<AppDispatchers>().default) }
    single<AcademicTimeProvider> {
        DefaultAcademicTimeProvider(get(), MOSCOW, LaunchAcademicDate(academicDate))
    }

    single { BundleIdentifiers.fromMainBundle() }
    single<AppDirectories> { IosAppDirectories.create(get()) }
    // Downloaded files for Quick Look, one folder of the temporary directory per feature.
    single<AttachmentFolders> {
        val dispatchers = get<AppDispatchers>()
        AttachmentFolders { folder -> IosAttachmentFiles(dispatchers, folder) }
    }
    single { AppGroupDirectory.resolve(get(), get(), get()) }
    single { AppGroupSnapshotWriter(get(), get()) }
    singleOf(::SessionSnapshotWriter)
    // The file lock is held only under a background task, so iOS never suspends the app with it taken (0xdead10cc).
    single<SuspensionGuard> { ExpiringSuspensionGuard(UiBackgroundTime()) }
    single<CrossProcessLock> { FileCrossProcessLock(get<AppGroupDirectory>().locks, suspension = get()) }
    single { KeychainSecureStore(get<BundleIdentifiers>().keychainGroup, get()) } binds arrayOf(SecureStore::class)
    // DataStore is single-process: only the app opens `app_preferences`; extensions read App Group files.
    single<DataStore<Preferences>> {
        val directories = get<AppDirectories>()
        PreferenceDataStoreFactory.createWithPath(
            migrations = listOf(RetiredPreferenceKeys),
            scope = CoroutineScope(SupervisorJob() + get<AppDispatchers>().io),
            produceFile = { directories.preferencesDataStoreFile(APP_PREFERENCES) }
        )
    }
    singleOf(::ServicesOptInPreferences)
    singleOf(::QrSettingsPreferences) { bind<HomePassVisibility>() }
    singleOf(::DeviceHintPreferences)
    singleOf(::SignInLabelPreferences) { bind<SignInLabel>() }
    singleOf(::AppearancePreferences)
    singleOf(::BellPreferences)
    singleOf(::ScheduleCheckPreferences)
    singleOf(::PaymentsCheckPreferences)
    singleOf(::WidgetSettingsPreferences)
    singleOf(::SportSignSelectorPreferences)
    singleOf(::MarkSourcePreferences)
    singleOf(::PushCategoryPreferences)
    singleOf(::InstallIdPreferences)
    singleOf(::BackendUploadPreferences)
    single { UtilityStorage(get(), appVersion) }
    singleOf(::IosBackendGate) { bind<BackendGate>() }

    // The session: one Keychain item that both MyItmoApi and the session read; the client's TokenManager is its
    // only refresher, under the cross-process lock the notification service takes too.
    single { KeychainTokenStorage(get(), get()) } binds arrayOf(TokenStorage::class, SessionTokenStore::class)
    single<HttpClientEngine> { darwinHttpEngine() }
    single { RefreshRejections() }
    single<MyItmoClient> {
        MyItmoClient(
            MyItmoConfiguration.DEFAULT,
            storage = get(),
            engine = get(),
            clock = get(),
            refreshGuard = get<RefreshRejections>().guard(get<CrossProcessLock>().myItmoRefreshGuard())
        )
    }
    single<BackendClient> {
        val installIds = get<InstallIdPreferences>()
        BackendClient(
            backendOrigin,
            get<MyItmoClient>().tokens.asBackendTokenSource(),
            get(),
            clientVersion,
            IosClientVersion.headerFromMainBundle(installIds::installId),
            { AppLanguage.current.backendTag },
        )
    }
    single<UsersApi> { get<BackendClient>().users }
    single<ConnectionsApi> { get<BackendClient>().connections }
    single<ModerationNoticesApi> { get<BackendClient>().moderationNotices }

    // An open set: each contribution is qualified.
    single<SessionDataCleaner>(named("keychain")) { KeychainSessionDataCleaner(get(), get()) }
    single<SessionDataCleaner>(named("app-group")) { AppGroupSessionDataCleaner(get(), get()) }
    single<SessionDataCleaner>(named("website-data")) { WebsiteDataSessionDataCleaner(host, get()) }
}

/** As Android's `StorageModule`: the one preferences DataStore of the app. */
private const val APP_PREFERENCES = "app_preferences"
