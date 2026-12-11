package dev.alllexey.itmowidgets.feature.social.di

import dev.alllexey.itmowidgets.core.bell.BellSource
import dev.alllexey.itmowidgets.core.friend.FriendRepository
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.social.PersonContactsRepository
import dev.alllexey.itmowidgets.core.social.PersonPhotosRepository
import dev.alllexey.itmowidgets.core.social.PeopleSearchRepository
import dev.alllexey.itmowidgets.core.social.SocialRepository
import dev.alllexey.itmowidgets.feature.social.data.FriendRepositoryImpl
import dev.alllexey.itmowidgets.feature.social.data.PeopleSearchRepositoryImpl
import dev.alllexey.itmowidgets.feature.social.data.PersonContactsRepositoryImpl
import dev.alllexey.itmowidgets.feature.social.data.PersonPhotosRepositoryImpl
import dev.alllexey.itmowidgets.feature.social.data.PersonRepositoryImpl
import dev.alllexey.itmowidgets.feature.social.data.SocialRepositoryImpl
import dev.alllexey.itmowidgets.feature.social.data.bell.FriendRequestsBellSource
import dev.alllexey.itmowidgets.feature.social.domain.PersonRepository
import dev.alllexey.itmowidgets.feature.social.presentation.FriendsViewModel
import dev.alllexey.itmowidgets.feature.social.presentation.UserFriendsViewModel
import dev.alllexey.itmowidgets.feature.social.presentation.UserProfileViewModel
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** The friend requests' place in the open set of `BellSource`s. */
val socialBellQualifier: Qualifier = named("social")

/**
 * The social data and screens. Koin is the only graph for these types: one `SocialRepositoryImpl` serves the
 * screens, the bell, the session cleaners and the schedule's friend picker (through `FriendRepository`). The core types
 * (`BackendGate`, Core 2.0's `UsersApi` and `FriendsApi`, `MyItmoClient`, the application `CoroutineScope`,
 * `DemoMode`, `AppDispatchers`, the services opt-in, the current user, the academic time) come from the platform's Koin
 * modules, the teacher reviews from `reviewsModule`, the viewer's lessons with a teacher (`TeacherLessonsGateway`) from
 * the schedule's data module. The `SavedStateHandle` holds the host's arguments
 * (`user_isu`, `user_name`) under the same keys.
 */
val socialModule = module {
    // One instance each; the cleaner contributions are qualified forwards (an open set).
    singleOf(::SocialRepositoryImpl) { bind<SocialRepository>() }
    single<SessionDataCleaner>(named("social")) { get<SocialRepositoryImpl>() }
    singleOf(::PersonRepositoryImpl) { bind<PersonRepository>() }
    singleOf(::PersonPhotosRepositoryImpl) { bind<PersonPhotosRepository>() }
    // The kinds of the own contacts for the Profile tab (`MeViewModel` takes the port when it is bound).
    singleOf(::PersonContactsRepositoryImpl) { bind<PersonContactsRepository>() }
    single<SessionDataCleaner>(named("person")) { get<PersonRepositoryImpl>() }
    singleOf(::PeopleSearchRepositoryImpl) { bind<PeopleSearchRepository>() }
    singleOf(::FriendRepositoryImpl) { bind<FriendRepository>() }
    single<BellSource>(socialBellQualifier) { FriendRequestsBellSource(get(), get()) }

    viewModelOf(::FriendsViewModel)
    viewModelOf(::UserFriendsViewModel)
    // The teacher timetable (`TeacherNowGateway`) is optional: without its binding the card shows no `Сейчас ведёт`.
    viewModel {
        UserProfileViewModel(get(), get(), get(), get(), get(), get(), getOrNull())
    }
}
