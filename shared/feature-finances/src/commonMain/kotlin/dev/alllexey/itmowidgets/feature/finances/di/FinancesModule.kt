package dev.alllexey.itmowidgets.feature.finances.di

import dev.alllexey.itmowidgets.core.bell.BellSource
import dev.alllexey.itmowidgets.core.payments.check.PaymentsCheckPart
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.today.TodayTodoSource
import dev.alllexey.itmowidgets.feature.finances.data.ScholarshipFileStore
import dev.alllexey.itmowidgets.feature.finances.data.ScholarshipRepositoryImpl
import dev.alllexey.itmowidgets.feature.finances.data.TuitionFileStore
import dev.alllexey.itmowidgets.feature.finances.data.TuitionRepositoryImpl
import dev.alllexey.itmowidgets.feature.finances.data.bell.ScholarshipBellEvents
import dev.alllexey.itmowidgets.feature.finances.data.bell.ScholarshipBellSource
import dev.alllexey.itmowidgets.feature.finances.data.bell.TuitionBellEvents
import dev.alllexey.itmowidgets.feature.finances.data.bell.TuitionBellSource
import dev.alllexey.itmowidgets.feature.finances.data.check.ScholarshipCheckPart
import dev.alllexey.itmowidgets.feature.finances.data.check.TuitionCheckPart
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipRepository
import dev.alllexey.itmowidgets.feature.finances.domain.TuitionRepository
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipProfileEntrySource
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipViewModel
import dev.alllexey.itmowidgets.feature.finances.presentation.TuitionProfileEntrySource
import dev.alllexey.itmowidgets.feature.finances.presentation.TuitionTodoSource
import dev.alllexey.itmowidgets.feature.finances.presentation.TuitionViewModel
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * Finances: the Договоры об обучении and the scholarship. The platform provides the core types (`MyItmoClient`,
 * `DemoMode`, `CurrentUserProvider`, `Clock`, `AppDirectories`, `AppDispatchers`, `AcademicTimeProvider`); the module
 * adds its rows to Профиль, the tuition's items to `Нужно сделать`, its events to the bell, its parts to the check
 * `Общежитие и оплата` and its files to sign-out.
 */
val financesModule = module {
    singleOf<TuitionFileStore, AppDirectories>(::TuitionFileStore)
    single { TuitionBellEvents(get<AppDirectories>(), get(), get()) }
    // One instance keeps the answer in memory for the screen and Профиль; sign-out removes its file.
    singleOf(::TuitionRepositoryImpl) { bind<TuitionRepository>() }
    single<SessionDataCleaner>(named("tuition")) { get<TuitionRepositoryImpl>() }
    single<SessionDataCleaner>(named("tuition-bell")) { get<TuitionBellEvents>() }
    single<BellSource>(named("tuition")) { TuitionBellSource(get()) }
    single<PaymentsCheckPart>(named("tuition")) { TuitionCheckPart(get()) }
    single<ProfileEntrySource>(named("tuition")) { TuitionProfileEntrySource(get(), get()) }
    single<TodayTodoSource>(named("tuition")) { TuitionTodoSource(get(), get()) }
    viewModelOf(::TuitionViewModel)

    singleOf<ScholarshipFileStore, AppDirectories>(::ScholarshipFileStore)
    single { ScholarshipBellEvents(get<AppDirectories>(), get(), get()) }
    singleOf(::ScholarshipRepositoryImpl) { bind<ScholarshipRepository>() }
    single<SessionDataCleaner>(named("scholarship")) { get<ScholarshipRepositoryImpl>() }
    single<SessionDataCleaner>(named("scholarship-bell")) { get<ScholarshipBellEvents>() }
    single<BellSource>(named("scholarship")) { ScholarshipBellSource(get()) }
    single<PaymentsCheckPart>(named("scholarship")) { ScholarshipCheckPart(get(), get()) }
    single<ProfileEntrySource>(named("scholarship")) { ScholarshipProfileEntrySource(get(), get()) }
    viewModelOf(::ScholarshipViewModel)
}
