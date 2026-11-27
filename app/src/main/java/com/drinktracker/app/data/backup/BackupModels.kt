package com.drinktracker.app.data.backup

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.preferences.WeekStartDay

data class BackupPreferences(
    val weekStartDay: WeekStartDay,
    val reminderEnabled: Boolean,
    val reminderHour: Int,
    val reminderMinute: Int,
)

data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long,
    val preferences: BackupPreferences,
    val dailyRecords: List<DailyRecordEntity>,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

class BackupValidationException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
