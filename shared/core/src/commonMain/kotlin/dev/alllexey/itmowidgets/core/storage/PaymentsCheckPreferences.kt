package dev.alllexey.itmowidgets.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import kotlinx.coroutines.flow.Flow

/**
 * The switches of the check `Общежитие и оплата`, each on unless the user turned it off: `Общежитие и оплата` for the
 * dormitory's, the tuition's and the scholarship's notifications, `Заявки и справки` for a status change of an own request.
 */
class PaymentsCheckPreferences(dataStore: DataStore<Preferences>) : DataStorePreferences(dataStore) {

    suspend fun getNotificationsEnabled(): Boolean = read()[NOTIFICATIONS_ENABLED] ?: true

    fun observeNotificationsEnabled(): Flow<Boolean> = observe { it[NOTIFICATIONS_ENABLED] ?: true }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        write(NOTIFICATIONS_ENABLED, enabled)
    }

    suspend fun getRequestsNotificationsEnabled(): Boolean = read()[REQUESTS_NOTIFICATIONS_ENABLED] ?: true

    fun observeRequestsNotificationsEnabled(): Flow<Boolean> = observe { it[REQUESTS_NOTIFICATIONS_ENABLED] ?: true }

    suspend fun setRequestsNotificationsEnabled(enabled: Boolean) {
        write(REQUESTS_NOTIFICATIONS_ENABLED, enabled)
    }

    private companion object {
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("dormitory_payments_notifications_enabled")
        val REQUESTS_NOTIFICATIONS_ENABLED = booleanPreferencesKey("requests_notifications_enabled")
    }
}
