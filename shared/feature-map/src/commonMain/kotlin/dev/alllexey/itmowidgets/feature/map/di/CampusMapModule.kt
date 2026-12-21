package dev.alllexey.itmowidgets.feature.map.di

import dev.alllexey.itmowidgets.feature.map.data.CampusMapRepositoryImpl
import dev.alllexey.itmowidgets.feature.map.data.booking.RoomAvailabilityRepositoryImpl
import dev.alllexey.itmowidgets.feature.map.data.mirror.CampusMapApi
import dev.alllexey.itmowidgets.feature.map.data.mirror.CampusMapEndpoint
import dev.alllexey.itmowidgets.feature.map.domain.CampusMapRepository
import dev.alllexey.itmowidgets.feature.map.domain.booking.RoomAvailabilityRepository
import dev.alllexey.itmowidgets.feature.map.presentation.CampusMapViewModel
import dev.alllexey.itmowidgets.feature.map.presentation.RoomBookingFormViewModel
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * The campus map. The platform modules provide the mirror's [CampusMapEndpoint] and the core types (`AppDirectories`,
 * `DemoMode`, `AppDispatchers`, `BuildingDirectory`, the schedule's `DayLessonsGateway`, `MyItmoClient` and
 * `AcademicTimeProvider` for the booking service), and `:shared:feature-booking` the `RoomBookingGateway` that writes
 * bookings. The form reads the optional `FriendRepository` list behind `BackendGate` for the
 * current `SessionRepository` account. The `SavedStateHandle` carries the route arguments, never the friends.
 */
val campusMapModule = module {
    // Two constructors each (the internal ones are the tests' seams), so the public ones' types are named.
    singleOf<CampusMapApi, CampusMapEndpoint, dev.alllexey.itmowidgets.core.demo.DemoMode>(::CampusMapApi)
    singleOf<CampusMapRepositoryImpl, CampusMapApi, dev.alllexey.itmowidgets.core.storage.AppDirectories, dev.alllexey.itmowidgets.core.coroutines.AppDispatchers>(
        ::CampusMapRepositoryImpl,
    ) { bind<CampusMapRepository>() }
    // One instance keeps the catalog of bookable rooms for the process; the busy time is never kept.
    singleOf(::RoomAvailabilityRepositoryImpl) { bind<RoomAvailabilityRepository>() }
    single<SessionDataCleaner>(named("room-availability")) { get<RoomAvailabilityRepositoryImpl>() }
    viewModelOf(::CampusMapViewModel)
    viewModelOf(::RoomBookingFormViewModel)
}
