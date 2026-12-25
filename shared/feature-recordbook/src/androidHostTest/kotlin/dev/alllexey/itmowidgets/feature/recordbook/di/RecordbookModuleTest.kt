package dev.alllexey.itmowidgets.feature.recordbook.di

import dev.alllexey.itmowidgets.core.testing.RecordingDiagnostics
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmoapi.bars.auth.BarsLogin
import dev.alllexey.itmoapi.itmoid.TokenSet
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.client.sheets.SheetRulesApi
import dev.alllexey.itmowidgets.core.bell.BellSource
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.lesson.LessonSubjectSource
import dev.alllexey.itmowidgets.core.navigation.RecordbookSubjectArgs
import dev.alllexey.itmowidgets.core.notification.AppNotifier
import dev.alllexey.itmowidgets.core.recordbook.MarkTracking
import dev.alllexey.itmowidgets.core.resources.SubjectLinksRepository
import dev.alllexey.itmowidgets.core.reviews.TeacherLevelsRepository
import dev.alllexey.itmowidgets.core.schedule.ScheduleRefreshGateway
import dev.alllexey.itmowidgets.core.schedule.SubjectLessonsGateway
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.core.social.PersonPhotosRepository
import dev.alllexey.itmowidgets.core.sport.SportScoreRepository
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.MarkSourcePreferences
import dev.alllexey.itmowidgets.core.storage.SecureStore
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FakeSessionTokenStore
import dev.alllexey.itmowidgets.core.testing.FakeSubjectLinksRepository
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.testing.InMemorySecureStore
import dev.alllexey.itmowidgets.core.testing.RecordingAppNotifier
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.core.today.TodayTodoSource
import dev.alllexey.itmowidgets.feature.recordbook.FakeMarksScheduler
import dev.alllexey.itmowidgets.feature.recordbook.RecordingMarksNotifier
import dev.alllexey.itmowidgets.feature.recordbook.data.BarsPreferenceRepositoryImpl
import dev.alllexey.itmowidgets.feature.recordbook.data.DataStoreRecordbookProgramStore
import dev.alllexey.itmowidgets.feature.recordbook.data.DataStoreSubjectBindingStore
import dev.alllexey.itmowidgets.feature.recordbook.data.RecordbookRepositoryImpl
import dev.alllexey.itmowidgets.feature.recordbook.data.bars.BarsClient
import dev.alllexey.itmowidgets.feature.recordbook.data.bars.BarsMarkReader
import dev.alllexey.itmowidgets.feature.recordbook.data.bars.BarsMarkSource
import dev.alllexey.itmowidgets.feature.recordbook.data.bars.BarsRecordbookRepositoryImpl
import dev.alllexey.itmowidgets.feature.recordbook.data.bars.BarsSessionListener
import dev.alllexey.itmowidgets.feature.recordbook.data.bars.BarsSilentLogin
import dev.alllexey.itmowidgets.feature.recordbook.data.bars.BarsTokenStore
import dev.alllexey.itmowidgets.feature.recordbook.data.bars.OwnerBoundBarsStorage
import dev.alllexey.itmowidgets.feature.recordbook.data.marks.BarsMarksActivation
import dev.alllexey.itmowidgets.feature.recordbook.data.marks.DefaultMarkTracking
import dev.alllexey.itmowidgets.feature.recordbook.data.marks.MarkTrackingRepositoryImpl
import dev.alllexey.itmowidgets.feature.recordbook.data.sheets.PublicSheetClient
import dev.alllexey.itmowidgets.feature.recordbook.data.sheets.SheetScoresRepositoryImpl
import dev.alllexey.itmowidgets.feature.recordbook.domain.BarsPreferenceRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.BarsRecordbookRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.RecordbookProgramStore
import dev.alllexey.itmowidgets.feature.recordbook.domain.RecordbookRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.SubjectBindingStore
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkTrackingRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarksNotifier
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarksScheduler
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetScoresRepository
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toPath
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.verify

class RecordbookModuleTest {

    private val koin = koinApplication { modules(recordbookModule, bridged()) }.koin

    @AfterTest
    fun closeKoin() = koin.close()

    /**
     * The Android side of BARS and the marks worker's scheduler and notifier come from the app's
     * `androidRecordbookModule`, the core contracts from the platform's Koin modules, links and levels from the
     * resources and reviews modules, the handle from the platform; all recordbook data, the resolvers, the loaders and
     * the ViewModels resolve inside the module.
     */
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun theRecordbookModuleResolvesWithThePlatformTypes() {
        recordbookModule.verify(
            extraTypes = listOf(
                SportScoreRepository::class,
                SubjectLessonsGateway::class,
                ScheduleRefreshGateway::class,
                SubjectLinksRepository::class,
                TeacherLevelsRepository::class,
                PersonPhotosRepository::class,
                AcademicTimeProvider::class,
                SavedStateHandle::class,
                RecordbookSubjectArgs::class,
                BackendGate::class,
                SheetRulesApi::class,
                MyItmoClient::class,
                DataStore::class,
                MarkSourcePreferences::class,
                SecureStore::class,
                CurrentUserProvider::class,
                DemoMode::class,
                AppDispatchers::class,
                AppDirectories::class,
                AppNotifier::class,
                SessionTokenStore::class,
                Clock::class,
                BarsSilentLogin::class,
                ItmoIdCookies::class,
                BarsLogin::class,
                HttpClientEngine::class,
                MarksScheduler::class,
                MarksNotifier::class,
                AppDiagnostics::class,
            )
        )
    }

    @Test
    fun theBarsSessionHasOneClientAndOneStore() {
        assertSame(koin.get<BarsClient>(), koin.get<BarsClient>())
        assertSame(koin.get<OwnerBoundBarsStorage>(), koin.get<OwnerBoundBarsStorage>())
        assertSame(koin.get<BarsTokenStore>(), koin.get<BarsTokenStore>())
    }

    @Test
    fun eachDomainTypeIsTheOneRepositoryInstance() {
        assertSame(koin.get<RecordbookRepositoryImpl>(), koin.get<RecordbookRepository>())
        assertSame(koin.get<BarsRecordbookRepositoryImpl>(), koin.get<BarsRecordbookRepository>())
        assertSame(koin.get<BarsPreferenceRepositoryImpl>(), koin.get<BarsPreferenceRepository>())
        assertSame(koin.get<BarsMarkReader>(), koin.get<BarsMarkSource>())
        assertSame(koin.get<MarkTrackingRepositoryImpl>(), koin.get<MarkTrackingRepository>())
        assertSame(koin.get<SheetScoresRepositoryImpl>(), koin.get<SheetScoresRepository>())
        assertSame(koin.get<DataStoreRecordbookProgramStore>(), koin.get<RecordbookProgramStore>())
        assertSame(koin.get<DataStoreSubjectBindingStore>(), koin.get<SubjectBindingStore>())
        assertSame(koin.get<DefaultMarkTracking>(), koin.get<MarkTracking>())
        assertSame(koin.get<BarsMarksActivation>(), koin.get<BarsSessionListener>())
        assertSame(koin.get<PublicSheetClient>(), koin.get<PublicSheetClient>())
    }

    @Test
    fun theSevenRecordbookStoresAreTheCleaners() {
        val cleaners = koin.getAll<SessionDataCleaner>()

        assertEquals(7, cleaners.size)
        assertEquals(1, cleaners.count { it === koin.get<DataStoreRecordbookProgramStore>() })
        assertEquals(1, cleaners.count { it === koin.get<RecordbookRepositoryImpl>() })
        assertEquals(1, cleaners.count { it === koin.get<BarsRecordbookRepositoryImpl>() })
        assertEquals(1, cleaners.count { it === koin.get<BarsPreferenceRepositoryImpl>() })
        assertEquals(1, cleaners.count { it === koin.get<DataStoreSubjectBindingStore>() })
        assertEquals(1, cleaners.count { it === koin.get<MarkTrackingRepositoryImpl>() })
        assertEquals(1, cleaners.count { it === koin.get<SheetScoresRepositoryImpl>() })
    }

    /**
     * Сегодня reads every `BellSource` and `TodayTodoSource` once: the marks and the BARS sign-in; the lesson sheet its
     * one `LessonSubjectSource`.
     */
    @Test
    fun theMarksAreOneBellSourceAndTheBarsSignInOneTodoSource() {
        assertEquals(1, koin.getAll<BellSource>().size)
        assertEquals(1, koin.getAll<TodayTodoSource>().size)
        assertEquals(1, koin.getAll<LessonSubjectSource>().size)
    }

    /** What the app's bridges supply, as fakes; no request leaves the test. */
    private fun bridged() = module {
        single<MyItmoClient> {
            MyItmoClient(
                MyItmoConfiguration.DEFAULT,
                storage = object : TokenStorage {
                    override suspend fun read(): TokenSet? = null
                    override suspend fun write(tokens: TokenSet?) = Unit
                },
                engine = MockEngine { error("MyITMO is not requested here") },
                clock = Clock.System
            )
        }
        single<DataStore<Preferences>> { InMemoryPreferencesDataStore() }
        single { MarkSourcePreferences(InMemoryPreferencesDataStore()) }
        single<SecureStore> { InMemorySecureStore() }
        single<CurrentUserProvider> {
            object : CurrentUserProvider {
                override suspend fun getCurrentUser(): CurrentUser? = null
            }
        }
        single<DemoMode> { FakeDemoMode() }
        single<SubjectLinksRepository> { FakeSubjectLinksRepository() }
        single<BackendGate> { FakeBackendGate(optedIn = false) }
        single<SheetRulesApi> {
            object : SheetRulesApi {
                override suspend fun sheetRule(linkId: Uuid) = error("Backend is not requested here")
                override suspend fun requestSheetRule(linkId: Uuid) = error("Backend is not requested here")
            }
        }
        single { Dispatchers.Unconfined.let { AppDispatchers(io = it, default = it, main = it) } }
        single<AcademicTimeProvider> { FixedAcademicTime() }
        single<BarsSilentLogin> {
            object : BarsSilentLogin {
                override suspend fun authorizationCode(state: String): String? = null
            }
        }
        single<ItmoIdCookies> {
            object : ItmoIdCookies {
                override suspend fun cookieHeader(url: String): String? = null
                override suspend fun store(url: String, setCookies: List<String>) = Unit
            }
        }
        single<AppDirectories> {
            object : AppDirectories {
                override val files = "/unused/files".toPath()
                override val cache = "/unused/cache".toPath()
                override val noBackup = "/unused/no_backup".toPath()
            }
        }
        single<AppNotifier> { RecordingAppNotifier() }
        single<AppDiagnostics> { RecordingDiagnostics() }
        single<SessionTokenStore> { FakeSessionTokenStore() }
        single<Clock> { Clock.System }
        single<MarksScheduler> { FakeMarksScheduler() }
        single<MarksNotifier> { RecordingMarksNotifier() }
        single<HttpClientEngine>(barsEngineQualifier) { MockEngine { error("BARS is not requested here") } }
        single { BarsLogin(get(barsEngineQualifier)) }
    }
}
