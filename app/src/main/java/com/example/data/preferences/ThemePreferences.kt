package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "iraq_jobs_user_prefs"
)

class ThemePreferences(context: Context) {

    private val appContext = context.applicationContext

    val isDarkModeFlow: Flow<Boolean> = appContext.userPreferencesDataStore.data
        .map { prefs -> prefs[KEY_DARK_MODE] ?: false }

    suspend fun setDarkMode(enabled: Boolean) {
        appContext.userPreferencesDataStore.edit { prefs ->
            prefs[KEY_DARK_MODE] = enabled
        }
    }

    companion object {
        private val KEY_DARK_MODE = booleanPreferencesKey("dark_mode_enabled")
    }
}
