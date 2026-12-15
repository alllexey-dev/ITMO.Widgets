package dev.alllexey.itmowidgets.feature.requests.di

import dev.alllexey.itmowidgets.core.bell.BellSource
import dev.alllexey.itmowidgets.core.payments.check.PaymentsCheckPart
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.feature.requests.data.RequestFormRepositoryImpl
import dev.alllexey.itmowidgets.feature.requests.data.RequestsFileStore
import dev.alllexey.itmowidgets.feature.requests.data.RequestsRepositoryImpl
import dev.alllexey.itmowidgets.feature.requests.data.bell.RequestsBellEvents
import dev.alllexey.itmowidgets.feature.requests.data.bell.RequestsBellSource
import dev.alllexey.itmowidgets.feature.requests.data.check.RequestsCheckPart
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormRepository
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsRepository
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogViewModel
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormViewModel
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetViewModel
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsProfileEntrySource
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsViewModel
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * Requests: the student's own Заявки. The platform provides the core types (`MyItmoClient`, `DemoMode`,
 * `CurrentUserProvider`, `Clock`, `AppDirectories`, `AppDispatchers`, `AcademicTimeProvider`, `AttachmentFolders`);
 * the module adds its row to Профиль, its events to the bell, its part to the check `Общежитие и оплата` and its
 * files to sign-out.
 */
val requestsModule = module {
    singleOf<RequestsFileStore, AppDirectories>(::RequestsFileStore)
    single { RequestsBellEvents(get<AppDirectories>(), get(), get()) }
    // One instance keeps the answers in memory for the screen, the sheet and Профиль; sign-out removes its files.
    singleOf(::RequestsRepositoryImpl) { bind<RequestsRepository>() }
    single<SessionDataCleaner>(named("requests")) { get<RequestsRepositoryImpl>() }
    single<SessionDataCleaner>(named("requests-bell")) { get<RequestsBellEvents>() }
    single<BellSource>(named("requests")) { RequestsBellSource(get()) }
    single<PaymentsCheckPart>(named("requests")) { RequestsCheckPart(get(), get()) }
    single<ProfileEntrySource>(named("requests")) { RequestsProfileEntrySource(get(), get()) }
    viewModelOf(::RequestsViewModel)
    viewModelOf(::RequestSheetViewModel)
    // The native form: the catalog, a template's form and the one submit; it reads the list through the repository above.
    singleOf(::RequestFormRepositoryImpl) { bind<RequestFormRepository>() }
    viewModelOf(::RequestCatalogViewModel)
    viewModelOf(::RequestFormViewModel)
}
