package dev.alllexey.itmowidgets.core.storage

import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScheduleCheckPreferencesTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `sport auto sign, room bookings and schedule changes start on`() = runTest {
        val preferences = ScheduleCheckPreferences(InMemoryPreferencesDataStore())

        assertTrue(preferences.getScheduleRoomBookingsEnabled())
        assertTrue(preferences.observeScheduleRoomBookingsEnabled().first())

        assertTrue(preferences.getScheduleSportAutoSignEnabled())
        assertTrue(preferences.observeScheduleSportAutoSignEnabled().first())
        assertTrue(preferences.getScheduleChangesEnabled())
        assertTrue(preferences.observeScheduleChangesEnabled().first())
    }

    @Test
    fun `persists the switches`() = runTest {
        val preferences = ScheduleCheckPreferences(InMemoryPreferencesDataStore())

        preferences.setScheduleSportAutoSignEnabled(false)
        preferences.setScheduleChangesEnabled(false)
        preferences.setScheduleRoomBookingsEnabled(false)

        assertFalse(preferences.getScheduleRoomBookingsEnabled())
        assertFalse(preferences.observeScheduleRoomBookingsEnabled().first())

        assertFalse(preferences.getScheduleSportAutoSignEnabled())
        assertFalse(preferences.observeScheduleSportAutoSignEnabled().first())
        assertFalse(preferences.getScheduleChangesEnabled())
        assertFalse(preferences.observeScheduleChangesEnabled().first())
    }

    @Test
    fun `schedule sport auto sign emits both toggle values and survives storage recreation`() = runTest {
        val file = temporaryFolder.preferencesFile()
        val storageJob = Job()
        val preferences = ScheduleCheckPreferences(
            fileDataStore(file, CoroutineScope(backgroundScope.coroutineContext + storageJob))
        )
        try {
            assertTrue(preferences.observeScheduleSportAutoSignEnabled().first())
            val disabled = async(start = CoroutineStart.UNDISPATCHED) {
                preferences.observeScheduleSportAutoSignEnabled().first { !it }
            }
            preferences.setScheduleSportAutoSignEnabled(false)
            assertFalse(disabled.await())

            val enabled = async(start = CoroutineStart.UNDISPATCHED) {
                preferences.observeScheduleSportAutoSignEnabled().first { it }
            }
            preferences.setScheduleSportAutoSignEnabled(true)
            assertTrue(enabled.await())
            preferences.setScheduleSportAutoSignEnabled(false)
        } finally {
            storageJob.cancelAndJoin()
        }

        val restoredFile = fileDataStore(file, backgroundScope)
        val restored = ScheduleCheckPreferences(restoredFile)
        assertFalse(restored.getScheduleSportAutoSignEnabled())
        assertFalse(restored.observeScheduleSportAutoSignEnabled().first())
        assertFalse(ServicesOptInPreferences(restoredFile).getCustomServicesEnabled())
    }
}
