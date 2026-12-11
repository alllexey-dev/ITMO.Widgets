package dev.alllexey.itmowidgets.feature.mycontacts.di

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.IsuWebClient
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import kotlin.test.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify

class MyContactsModuleTest {

    /** The ISU client, the user, the demo switch and the dispatchers come from the platform. */
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun theModuleResolvesWithThePlatformTypes() {
        myContactsModule.verify(
            extraTypes = listOf(
                IsuWebClient::class,
                CurrentUserProvider::class,
                DemoMode::class,
                AppDispatchers::class,
            ),
        )
    }
}
