package com.krish.pawcoach.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

// Single top-level delegate: one DataStore instance for the file, however many
// PawStore objects get created. Creating a second DataStore for the same file throws.
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pawcoach_user")

/**
 * On-device persistence for [UserState]: one JSON string in DataStore preferences.
 * The stored format is exactly the backup format ([Logic.encodeBackup] /
 * [Logic.decodeBackup]), so stored state gets the same strict validation and
 * null-sanitising as an imported backup. No network, no account.
 *
 * [userFlow] emits null when nothing is stored yet (first run) or the stored
 * value is unreadable/corrupt; the caller treats null as a fresh [UserState].
 */
class PawStore(context: Context) {

    private val appContext: Context = context.applicationContext

    val userFlow: Flow<UserState?> = appContext.dataStore.data
        .catch { e ->
            // Corrupt/unreadable preferences file: behave like a first run.
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[KEY_USER]?.let { Logic.decodeBackup(it) } }

    suspend fun save(user: UserState) {
        appContext.dataStore.edit { prefs ->
            prefs[KEY_USER] = Logic.encodeBackup(user)
        }
    }

    private companion object {
        val KEY_USER = stringPreferencesKey("user_state_json")
    }
}
