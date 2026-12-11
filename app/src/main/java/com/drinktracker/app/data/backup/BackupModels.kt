package com.drinktracker.app.data.backup

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import com.drinktracker.app.data.preferences.WeekStartDay

data class BackupPreferences(
    val weekStartDay: WeekStartDay,
    val reminderEnabled: Boolean,
    val reminderHour: Int,
    val reminderMinute: Int,
    val dayCutoffHour: Int = 0,
)

data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long,
    val preferences: BackupPreferences,
    val dailyRecords: List<DailyRecordEntity>,
    val overnightRecovery: Map<String, OvernightRecoveryEntity> = emptyMap(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

class BackupValidationException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
