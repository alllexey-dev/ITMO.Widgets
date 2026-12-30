package dev.alllexey.itmowidgets.core.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow

/**
 * The stored ITMO.Widgets Backend opt-in; off until the user turns it on. `BackendGate` is its reader. Next to it is
 * the ISU number whose consent Backend has confirmed: the switch is on before Backend hears of it, and the request
 * may be lost.
 */
class ServicesOptInPreferences(dataStore: DataStore<Preferences>) : DataStorePreferences(dataStore) {

    suspend fun getCustomServicesEnabled(): Boolean = read()[CUSTOM_SERVICES_ENABLED] ?: false

    fun observeCustomServicesEnabled(): Flow<Boolean> = observe { it[CUSTOM_SERVICES_ENABLED] ?: false }

    /** Every choice starts anew: Backend has confirmed nothing of it yet. */
    suspend fun setCustomServicesEnabled(enabled: Boolean) {
        dataStore.edit {
            it[CUSTOM_SERVICES_ENABLED] = enabled
            it.remove(CONSENT_ISU)
        }
    }

    suspend fun isConsentConfirmed(isu: Int): Boolean = read()[CONSENT_ISU] == isu

    /** Keeps nothing when the switch went off while the consent was on its way. */
    suspend fun confirmConsent(isu: Int) {
        dataStore.edit { if (it[CUSTOM_SERVICES_ENABLED] == true) it[CONSENT_ISU] = isu }
    }

    private companion object {
        val CUSTOM_SERVICES_ENABLED = booleanPreferencesKey("custom_services_enabled")
        val CONSENT_ISU = intPreferencesKey("custom_services_consent_isu")
    }
}
