package com.drinktracker.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val WEEK_START_DAY = stringPreferencesKey("week_start_day")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val HEALTH_CONNECT_SYNC_ENABLED = booleanPreferencesKey("health_connect_sync_enabled")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val weekStartName = prefs[Keys.WEEK_START_DAY]
            val weekStartDay = runCatching {
                weekStartName?.let(WeekStartDay::valueOf)
            }.getOrNull() ?: WeekStartDay.MONDAY

            UserPreferences(
                weekStartDay = weekStartDay,
                reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: true,
                reminderHour = (prefs[Keys.REMINDER_HOUR] ?: 20).coerceIn(0, 23),
                reminderMinute = (prefs[Keys.REMINDER_MINUTE] ?: 0).coerceIn(0, 59),
                healthConnectSyncEnabled = prefs[Keys.HEALTH_CONNECT_SYNC_ENABLED] ?: false,
            )
        }

    suspend fun setWeekStartDay(weekStartDay: WeekStartDay) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WEEK_START_DAY] = weekStartDay.name
        }
    }

    suspend fun setReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMINDER_ENABLED] = enabled
        }
    }

    suspend fun setReminderTime(hour: Int, minute: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setHealthConnectSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HEALTH_CONNECT_SYNC_ENABLED] = enabled
        }
    }

    suspend fun restoreBackupPreferences(
        weekStartDay: WeekStartDay,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WEEK_START_DAY] = weekStartDay.name
            prefs[Keys.REMINDER_ENABLED] = reminderEnabled
            prefs[Keys.REMINDER_HOUR] = reminderHour.coerceIn(0, 23)
            prefs[Keys.REMINDER_MINUTE] = reminderMinute.coerceIn(0, 59)
        }
    }
}
