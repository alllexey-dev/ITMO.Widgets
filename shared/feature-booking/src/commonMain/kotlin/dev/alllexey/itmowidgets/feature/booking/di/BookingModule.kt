package dev.alllexey.itmowidgets.feature.booking.di

import dev.alllexey.itmowidgets.core.booking.RoomBookingGateway
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.feature.booking.data.RoomBookingFileStore
import dev.alllexey.itmowidgets.feature.booking.data.RoomBookingGatewayImpl
import dev.alllexey.itmowidgets.feature.booking.data.RoomBookingRepositoryImpl
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingRepository
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsProfileEntrySource
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsViewModel
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * Room booking: the student's own bookings and the writes of the campus map ([RoomBookingGateway]). The platform
 * provides the core types (`MyItmoClient`, `DemoMode`, `CurrentUserProvider`, `Clock`, `AppDirectories`,
 * `AppDispatchers`, `AcademicTimeProvider`, the application's `CoroutineScope`, the `ScheduleWidgetRefreshRequester`
 * that redraws the schedule widgets after a write); the module adds its row to Профиль and
 * its file to sign-out.
 */
val bookingModule = module {
    singleOf<RoomBookingFileStore, AppDirectories>(::RoomBookingFileStore)
    // One instance keeps the answer in memory for the screen and Профиль; sign-out removes its file.
    singleOf(::RoomBookingRepositoryImpl) { bind<RoomBookingRepository>() }
    single<SessionDataCleaner>(named("booking")) { get<RoomBookingRepositoryImpl>() }
    // The follow-up read after a write runs in the application's scope: the screen may be gone by then.
    single<RoomBookingGateway> { RoomBookingGatewayImpl(get(), get(), get(), get(), get(), get(), widgets = get()) }
    single<ProfileEntrySource>(named("booking")) { RoomBookingsProfileEntrySource(get(), get(), get()) }
    viewModelOf(::RoomBookingsViewModel)
}
