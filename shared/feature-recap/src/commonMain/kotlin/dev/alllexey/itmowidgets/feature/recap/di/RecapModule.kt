package dev.alllexey.itmowidgets.feature.recap.di

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.client.BackendClient
import dev.alllexey.itmowidgets.client.recap.RecapApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.feature.recap.data.RecapFileCache
import dev.alllexey.itmowidgets.feature.recap.data.RecapPreferences
import dev.alllexey.itmowidgets.feature.recap.data.YearRecapRepository
import dev.alllexey.itmowidgets.feature.recap.data.backend.BackendRecapSource
import dev.alllexey.itmowidgets.feature.recap.data.official.OfficialRecapClient
import dev.alllexey.itmowidgets.feature.recap.data.official.OfficialRecapSource
import dev.alllexey.itmowidgets.feature.recap.data.official.OfficialRecapStore
import dev.alllexey.itmowidgets.feature.recap.data.page.RecapPageBuilder
import dev.alllexey.itmowidgets.feature.recap.data.year.RecapYearReader
import dev.alllexey.itmowidgets.feature.recap.domain.RecapCardStore
import dev.alllexey.itmowidgets.feature.recap.domain.RecapFiles
import dev.alllexey.itmowidgets.feature.recap.domain.RecapRepository
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapCardViewModel
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapProfileEntrySource
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapViewModel
import kotlinx.coroutines.CoroutineScope
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * The year recap. The platform provides the core types (`MyItmoClient`, `BackendClient`, `BackendGate`, `DemoMode`,
 * `DebugBuild`, `CurrentUserProvider`, `Clock`, `DataStore`, `AppDirectories`, `AppDispatchers`, the app's scope);
 * everything else is defined here, so the feature leaves the app with this one module.
 */
val recapModule = module {
    singleOf<OfficialRecapClient, MyItmoClient, DemoMode, AppDispatchers>(::OfficialRecapClient)
    singleOf<OfficialRecapStore, AppDirectories>(::OfficialRecapStore)
    // Asked once: the instance and its file are shared, and sign-out clears them.
    single { OfficialRecapSource(get(), get(), get(), get()) }
    single<SessionDataCleaner>(named("recap-official")) { get<OfficialRecapSource>() }
    singleOf(::RecapYearReader)
    single<RecapApi> { get<BackendClient>().recap }
    // Whether the recap is shown at all, and ITMO.Widgets' part of the year, in one answer.
    single { BackendRecapSource(get<RecapApi>(), get(), get(), get<AppDirectories>(), get(), get()) }
    single<SessionDataCleaner>(named("recap-backend")) { get<BackendRecapSource>() }
    single { RecapPageBuilder(get(), get(), get<BackendRecapSource>(), get()) }
    single<SessionDataCleaner>(named("recap-page")) { get<RecapPageBuilder>() }
    single { YearRecapRepository(get(), get(), get(), get(), get()) } bind RecapRepository::class

    singleOf(::RecapPreferences) { bind<RecapCardStore>() }
    single { RecapFileCache(get<AppDirectories>(), get<AppDispatchers>(), get<CoroutineScope>()) } bind RecapFiles::class
    single<SessionDataCleaner>(named("recap-file")) { get<RecapFileCache>() }
    single<ProfileEntrySource>(named("recap")) { RecapProfileEntrySource(get()) }
    viewModelOf(::RecapViewModel)
    viewModelOf(::RecapCardViewModel)
}
