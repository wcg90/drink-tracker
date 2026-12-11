package com.drinktracker.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "overnight_recovery")
data class OvernightRecoveryEntity(
    @PrimaryKey
    val date: String,
    val sleepDurationMinutes: Int? = null,
    val deepSleepMinutes: Int? = null,
    val remSleepMinutes: Int? = null,
    val sleepSegments: Int? = null,
    val sleepingHrAvgBpm: Double? = null,
    val sleepingHrP10Bpm: Double? = null,
    val sleepingHrMinBpm: Int? = null,
    val restingHeartRateBpm: Int? = null,
    val hrvRmssdMs: Double? = null,
    val respiratoryRateBpm: Double? = null,
    val sourcePackage: String? = null,
    val syncedAt: Long,
)
