package dev.alllexey.itmowidgets.feature.recap.di

import androidx.datastore.core.DataStore
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.client.BackendClient
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.debug.DebugBuild
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import kotlin.test.Test
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify

class RecapModuleTest {

    /** Everything resolves inside the module but the platform's core types. */
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun theRecapModuleResolvesWithThePlatformTypes() {
        recapModule.verify(
            extraTypes = listOf(
                MyItmoClient::class,
                BackendClient::class,
                BackendGate::class,
                Clock::class,
                DemoMode::class,
                DebugBuild::class,
                DataStore::class,
                CurrentUserProvider::class,
                AppDirectories::class,
                AppDispatchers::class,
                CoroutineScope::class,
            ),
        )
    }
}
