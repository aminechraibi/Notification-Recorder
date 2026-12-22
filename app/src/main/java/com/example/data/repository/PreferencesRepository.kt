package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.RecordingPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val title: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System Default");

    companion object {
        fun fromString(value: String?): ThemeMode {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: LIGHT
        }
    }
}

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "recorder_preferences")

class PreferencesRepository(private val context: Context) {

    private val dataStore = context.dataStore

    companion object {
        val KEY_DEFAULT_POLICY = stringPreferencesKey("default_policy")
        val KEY_DEFAULT_RETENTION_HOURS = longPreferencesKey("default_retention_hours")
        val KEY_SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val KEY_LAST_DISCONNECT_TIMESTAMP = longPreferencesKey("last_disconnect_timestamp")
        val KEY_LAST_NOTIFICATION_TIMESTAMP = longPreferencesKey("last_notification_timestamp")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_FAVORITE_APPS = stringSetPreferencesKey("favorite_apps")
    }

    val themeModeFlow: Flow<ThemeMode> = dataStore.data.map { preferences ->
        ThemeMode.fromString(preferences[KEY_THEME_MODE])
    }

    val defaultPolicyFlow: Flow<RecordingPolicy> = dataStore.data.map { preferences ->
        preferences[KEY_DEFAULT_POLICY]?.let { RecordingPolicy.fromString(it) } ?: RecordingPolicy.TEMPORARY
    }

    val favoriteAppsFlow: Flow<Set<String>> = dataStore.data.map { preferences ->
        preferences[KEY_FAVORITE_APPS] ?: emptySet()
    }

    val defaultRetentionHoursFlow: Flow<Long> = dataStore.data.map { preferences ->
        preferences[KEY_DEFAULT_RETENTION_HOURS] ?: 168L // Default 7 days
    }

    val isSetupCompletedFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[KEY_SETUP_COMPLETED] ?: false
    }

    val lastDisconnectTimestampFlow: Flow<Long?> = dataStore.data.map { preferences ->
        preferences[KEY_LAST_DISCONNECT_TIMESTAMP]
    }

    val lastNotificationTimestampFlow: Flow<Long?> = dataStore.data.map { preferences ->
        preferences[KEY_LAST_NOTIFICATION_TIMESTAMP]
    }

    suspend fun setDefaultPolicy(policy: RecordingPolicy) {
        dataStore.edit { preferences ->
            preferences[KEY_DEFAULT_POLICY] = policy.name
        }
    }

    suspend fun setDefaultRetentionHours(hours: Long) {
        dataStore.edit { preferences ->
            preferences[KEY_DEFAULT_RETENTION_HOURS] = hours
        }
    }

    suspend fun setSetupCompleted(completed: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_SETUP_COMPLETED] = completed
        }
    }

    suspend fun setLastDisconnectTimestamp(timestamp: Long?) {
        dataStore.edit { preferences ->
            if (timestamp != null) {
                preferences[KEY_LAST_DISCONNECT_TIMESTAMP] = timestamp
            } else {
                preferences.remove(KEY_LAST_DISCONNECT_TIMESTAMP)
            }
        }
    }

    suspend fun setLastNotificationTimestamp(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[KEY_LAST_NOTIFICATION_TIMESTAMP] = timestamp
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun toggleFavoriteApp(packageName: String) {
        dataStore.edit { preferences ->
            val current = preferences[KEY_FAVORITE_APPS]?.toMutableSet() ?: mutableSetOf()
            if (current.contains(packageName)) {
                current.remove(packageName)
            } else {
                current.add(packageName)
            }
            preferences[KEY_FAVORITE_APPS] = current
        }
    }

    suspend fun setFavoriteApp(packageName: String, isFavorite: Boolean) {
        dataStore.edit { preferences ->
            val current = preferences[KEY_FAVORITE_APPS]?.toMutableSet() ?: mutableSetOf()
            if (isFavorite) {
                current.add(packageName)
            } else {
                current.remove(packageName)
            }
            preferences[KEY_FAVORITE_APPS] = current
        }
    }

    suspend fun replaceFavoriteApps(apps: Set<String>) {
        dataStore.edit { preferences ->
            preferences[KEY_FAVORITE_APPS] = apps
        }
    }
}
