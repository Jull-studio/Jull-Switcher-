package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sessionPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "session_switcher_prefs",
)

/**
 * Local DataStore preferences for client-only settings (never stores passwords or cookies).
 */
class AppPreferences(private val context: Context) {

    val appLockEnabled: Flow<Boolean> = context.sessionPrefsDataStore.data.map { prefs ->
        prefs[KEY_APP_LOCK_ENABLED] ?: false
    }

    val keepAliveEnabled: Flow<Boolean> = context.sessionPrefsDataStore.data.map { prefs ->
        prefs[KEY_KEEP_ALIVE_ENABLED] ?: false
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setKeepAliveEnabled(enabled: Boolean) {
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[KEY_KEEP_ALIVE_ENABLED] = enabled
        }
    }

    companion object {
        private val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        private val KEY_KEEP_ALIVE_ENABLED = booleanPreferencesKey("keep_alive_enabled")
    }
}
