package dev.alllexey.itmowidgets.feature.recap.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import dev.alllexey.itmowidgets.core.storage.DataStorePreferences
import dev.alllexey.itmowidgets.feature.recap.domain.RecapCardStore
import kotlinx.coroutines.flow.Flow

/** The closed card in the app's preferences; a flag of the device that sign-out keeps. */
class RecapPreferences(dataStore: DataStore<Preferences>) : DataStorePreferences(dataStore), RecapCardStore {

    override fun observeHidden(): Flow<Boolean> = observe { it[CARD_HIDDEN] ?: false }

    override suspend fun hide() {
        write(CARD_HIDDEN, true)
    }

    private companion object {
        val CARD_HIDDEN = booleanPreferencesKey("recap_2026_card_hidden")
    }
}
