package dev.alllexey.itmowidgets.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow

/**
 * The QR tile and background work hints, the widget picker's previews and the sites the app's browser shows as on a
 * computer; flags of the device that sign-out keeps.
 */
class DeviceHintPreferences(dataStore: DataStore<Preferences>) : DataStorePreferences(dataStore) {

    /** Whether the one-time dialog about background work was offered. */
    fun observeBackgroundWorkHintShown(): Flow<Boolean> = observe { it[BACKGROUND_WORK_HINT_SHOWN] ?: false }

    suspend fun setBackgroundWorkHintShown() {
        write(BACKGROUND_WORK_HINT_SHOWN, true)
    }

    /** Whether the QR pass tile is in the quick settings, as far as the app saw. */
    fun observeQrTileAdded(): Flow<Boolean> = observe { it[QR_TILE_ADDED] ?: false }

    suspend fun setQrTileAdded(added: Boolean) {
        write(QR_TILE_ADDED, added)
    }

    /** The inputs of the widget picker's previews the system last took (Android 15+), null before the first. */
    suspend fun widgetPickerPreviews(): String? = read()[WIDGET_PICKER_PREVIEWS]

    suspend fun setWidgetPickerPreviews(inputs: String) {
        write(WIDGET_PICKER_PREVIEWS, inputs)
    }

    /** The ids of the ITMO sites (`ItmoSite.id`) the app's browser opens in their desktop version. */
    fun observeDesktopSites(): Flow<Set<String>> = observe { it[DESKTOP_SITES].orEmpty() }

    suspend fun setDesktopSite(siteId: String, desktop: Boolean) {
        val sites = read()[DESKTOP_SITES].orEmpty()
        write(DESKTOP_SITES, if (desktop) sites + siteId else sites - siteId)
    }

    private companion object {
        val BACKGROUND_WORK_HINT_SHOWN = booleanPreferencesKey("background_work_hint_shown")
        val QR_TILE_ADDED = booleanPreferencesKey("qr_tile_added")
        val WIDGET_PICKER_PREVIEWS = stringPreferencesKey("widget_picker_previews")
        val DESKTOP_SITES = stringSetPreferencesKey("browser_desktop_sites")
    }
}
