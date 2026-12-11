package com.drinktracker.app.data.preferences

import com.drinktracker.app.domain.LogicalClock

data class UserPreferences(
    val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val healthConnectSyncEnabled: Boolean = false,
    val dayCutoffHour: Int = LogicalClock.DEFAULT_CUTOFF_HOUR,
    val healthConnectRecoverySyncEnabled: Boolean = false,
    val lastRecoverySyncAt: Long? = null,
    val autoBackupEnabled: Boolean = false,
    val autoBackupUri: String? = null,
    val autoBackupDisplayName: String? = null,
    val autoBackupHour: Int = 10,
    val autoBackupMinute: Int = 0,
    val lastAutoBackupAt: Long? = null,
    val lastAutoBackupError: String? = null,
)
