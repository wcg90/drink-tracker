package com.drinktracker.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.drinktracker.app.domain.LogicalClock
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
        val DAY_CUTOFF_HOUR = intPreferencesKey("day_cutoff_hour")
        val HEALTH_CONNECT_RECOVERY_SYNC_ENABLED = booleanPreferencesKey("health_connect_recovery_sync_enabled")
        val LAST_RECOVERY_SYNC_AT = longPreferencesKey("last_recovery_sync_at")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_URI = stringPreferencesKey("auto_backup_uri")
        val AUTO_BACKUP_DISPLAY_NAME = stringPreferencesKey("auto_backup_display_name")
        val AUTO_BACKUP_HOUR = intPreferencesKey("auto_backup_hour")
        val AUTO_BACKUP_MINUTE = intPreferencesKey("auto_backup_minute")
        val LAST_AUTO_BACKUP_AT = longPreferencesKey("last_auto_backup_at")
        val LAST_AUTO_BACKUP_ERROR = stringPreferencesKey("last_auto_backup_error")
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
                dayCutoffHour = LogicalClock.sanitizeCutoffHour(
                    prefs[Keys.DAY_CUTOFF_HOUR] ?: LogicalClock.DEFAULT_CUTOFF_HOUR,
                ),
                healthConnectRecoverySyncEnabled = prefs[Keys.HEALTH_CONNECT_RECOVERY_SYNC_ENABLED] ?: false,
                lastRecoverySyncAt = prefs[Keys.LAST_RECOVERY_SYNC_AT],
                autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: false,
                autoBackupUri = prefs[Keys.AUTO_BACKUP_URI],
                autoBackupDisplayName = prefs[Keys.AUTO_BACKUP_DISPLAY_NAME],
                autoBackupHour = (prefs[Keys.AUTO_BACKUP_HOUR] ?: 10).coerceIn(0, 23),
                autoBackupMinute = (prefs[Keys.AUTO_BACKUP_MINUTE] ?: 0).coerceIn(0, 59),
                lastAutoBackupAt = prefs[Keys.LAST_AUTO_BACKUP_AT],
                lastAutoBackupError = prefs[Keys.LAST_AUTO_BACKUP_ERROR],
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

    suspend fun setDayCutoffHour(hour: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DAY_CUTOFF_HOUR] = LogicalClock.sanitizeCutoffHour(hour)
        }
    }

    suspend fun setHealthConnectRecoverySyncEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HEALTH_CONNECT_RECOVERY_SYNC_ENABLED] = enabled
        }
    }

    suspend fun setLastRecoverySyncAt(timestamp: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_RECOVERY_SYNC_AT] = timestamp
        }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_ENABLED] = enabled
        }
    }

    suspend fun setAutoBackupTarget(uri: String?, displayName: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(Keys.AUTO_BACKUP_URI)
                prefs.remove(Keys.AUTO_BACKUP_DISPLAY_NAME)
            } else {
                prefs[Keys.AUTO_BACKUP_URI] = uri
                if (displayName != null) {
                    prefs[Keys.AUTO_BACKUP_DISPLAY_NAME] = displayName
                } else {
                    prefs.remove(Keys.AUTO_BACKUP_DISPLAY_NAME)
                }
            }
            prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
        }
    }

    suspend fun setAutoBackupTime(hour: Int, minute: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.AUTO_BACKUP_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun recordAutoBackupResult(timestamp: Long?, error: String?) {
        context.dataStore.edit { prefs ->
            if (timestamp != null) {
                prefs[Keys.LAST_AUTO_BACKUP_AT] = timestamp
            }
            if (error != null) {
                prefs[Keys.LAST_AUTO_BACKUP_ERROR] = error
            } else {
                prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
            }
        }
    }

    suspend fun restoreBackupPreferences(
        weekStartDay: WeekStartDay,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        dayCutoffHour: Int = 0,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WEEK_START_DAY] = weekStartDay.name
            prefs[Keys.REMINDER_ENABLED] = reminderEnabled
            prefs[Keys.REMINDER_HOUR] = reminderHour.coerceIn(0, 23)
            prefs[Keys.REMINDER_MINUTE] = reminderMinute.coerceIn(0, 59)
            prefs[Keys.DAY_CUTOFF_HOUR] = LogicalClock.sanitizeCutoffHour(dayCutoffHour)
        }
    }
}
