package dev.alllexey.itmowidgets.feature.recordbook.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.recordbook.domain.RecordbookProgramStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** `recordbook_program` of the one `app_preferences` DataStore; an unreadable file reads as no choice. */
class DataStoreRecordbookProgramStore(
    private val preferences: DataStore<Preferences>,
    private val dispatchers: AppDispatchers,
) : RecordbookProgramStore, SessionDataCleaner {

    override suspend fun get(): Long? = withContext(dispatchers.io) {
        try {
            preferences.data.first()[KEY]
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
    }

    /** A choice that cannot be written still holds on the open screen. */
    override suspend fun put(programId: Long): Unit = withContext(dispatchers.io) {
        try {
            preferences.edit { it[KEY] = programId }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Nothing to undo: the next fresh screen opens the default programme.
        }
    }

    override suspend fun clearSessionData(): Unit = withContext(dispatchers.io) {
        preferences.edit { it.remove(KEY) }
    }

    private companion object {
        val KEY = longPreferencesKey("recordbook_program")
    }
}
