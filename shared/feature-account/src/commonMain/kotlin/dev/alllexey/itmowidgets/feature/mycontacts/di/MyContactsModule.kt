package dev.alllexey.itmowidgets.feature.mycontacts.di

import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.mycontacts.data.MyContactsRepositoryImpl
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRepository
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactEditorViewModel
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsViewModel
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * `Мои контакты` (docs/features/my-contacts.md). The platform provides the core types (`IsuWebClient`,
 * `CurrentUserProvider`, `DemoMode`, `AppDispatchers`).
 */
val myContactsModule = module {
    // One instance holds the ISU session and the last read, shared by the list and the editor; sign-out drops both.
    singleOf(::MyContactsRepositoryImpl) { bind<MyContactsRepository>() }
    single<SessionDataCleaner>(named("my-contacts")) { get<MyContactsRepositoryImpl>() }
    viewModelOf(::MyContactsViewModel)
    viewModelOf(::MyContactEditorViewModel)
}
