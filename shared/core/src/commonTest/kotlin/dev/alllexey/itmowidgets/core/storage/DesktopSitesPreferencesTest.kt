package dev.alllexey.itmowidgets.core.storage

import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/** «Версия для ПК» of the app's browser is remembered per site and survives a new instance of the store. */
class DesktopSitesPreferencesTest {

    private val dataStore = InMemoryPreferencesDataStore()
    private val preferences = DeviceHintPreferences(dataStore)

    @Test
    fun eachSiteIsTurnedOnAndOffOnItsOwn() = runTest {
        assertEquals(emptySet(), preferences.observeDesktopSites().first())

        preferences.setDesktopSite("bars", true)
        preferences.setDesktopSite("se", true)
        preferences.setDesktopSite("bars", false)

        assertEquals(setOf("se"), preferences.observeDesktopSites().first())
        assertEquals(setOf("se"), DeviceHintPreferences(dataStore).observeDesktopSites().first())
    }
}
