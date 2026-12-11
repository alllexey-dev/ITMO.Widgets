package dev.alllexey.itmowidgets.feature.seaccount.di

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import io.ktor.client.engine.HttpClientEngine
import kotlin.test.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify

class SeAccountModuleTest {

    /** The Ktor engine, the ITMO.ID cookies, the user, the demo switch and the dispatchers come from the platform. */
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun theModuleResolvesWithThePlatformTypes() {
        seAccountModule.verify(
            extraTypes = listOf(
                HttpClientEngine::class,
                ItmoIdCookies::class,
                CurrentUserProvider::class,
                DemoMode::class,
                AppDispatchers::class,
            ),
        )
    }
}
