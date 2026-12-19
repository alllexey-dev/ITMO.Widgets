package dev.alllexey.itmowidgets.feature.connections.presentation

import dev.alllexey.itmowidgets.core.connections.AgentChanges
import dev.alllexey.itmowidgets.feature.connections.di.connectionsDataModule
import dev.alllexey.itmowidgets.feature.connections.domain.Devices
import dev.alllexey.itmowidgets.feature.connections.domain.DevicesRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class AgentChangesTest {
    @Test fun onlyAChangeToLiveAgentMembershipWakesObserversWithoutAnotherRefresh() = runTest {
        val devices = FakeDevicesRepository()
        val app = koinApplication {
            modules(connectionsDataModule, module { single<DevicesRepository> { devices } })
        }
        try {
            val changes = app.koin.get<AgentChanges>().changes()
            var wakes = 0
            backgroundScope.launch { changes.collect { wakes++ } }
            testScheduler.runCurrent()
            val instance = Samples.agent()
            val replaced = Samples.agent(id = Samples.revokedId)
            val web = Samples.web()
            for ((connections, expected) in listOf(
                listOf(web) to 0,
                listOf(web, instance) to 1,
                listOf(instance.copy(version = "2"), web) to 1,
                listOf(replaced) to 2,
                listOf(replaced.copy(revokedAt = Samples.now)) to 3,
                listOf(web) to 3,
            )) {
                devices.state.value = Devices(connections, emptyList())
                testScheduler.runCurrent()
                assertEquals(expected, wakes)
            }
            assertTrue(devices.calls.isEmpty())
        } finally {
            app.close()
        }
    }
}
