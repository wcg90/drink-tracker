package com.drinktracker.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_records")
data class DailyRecordEntity(
    @PrimaryKey
    val date: String,
    val plannedDrinks: Int? = null,
    val actualDrinks: Int? = null,
    val updatedAt: Long,
)
