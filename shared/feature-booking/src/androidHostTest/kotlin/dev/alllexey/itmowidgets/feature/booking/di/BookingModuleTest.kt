package dev.alllexey.itmowidgets.feature.booking.di

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.schedule.ScheduleWidgetRefreshRequester
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import kotlin.test.Test
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify

class BookingModuleTest {

    /** Everything resolves inside the module but the platform's core types. */
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun theBookingModuleResolvesWithThePlatformTypes() {
        bookingModule.verify(
            extraTypes = listOf(
                MyItmoClient::class,
                DemoMode::class,
                CurrentUserProvider::class,
                Clock::class,
                AcademicTimeProvider::class,
                AppDirectories::class,
                AppDispatchers::class,
                CoroutineScope::class,
                ScheduleWidgetRefreshRequester::class,
            ),
        )
    }
}
