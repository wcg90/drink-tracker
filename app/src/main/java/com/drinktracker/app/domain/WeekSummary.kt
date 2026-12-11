package com.drinktracker.app.domain

import com.drinktracker.app.data.local.OvernightRecoveryEntity
import java.time.LocalDate

enum class WeekTargetStatus {
    UNPLANNED,
    INCOMPLETE,
    TARGET_MET,
    MISSED,
}

data class DayRecordItem(
    val date: LocalDate,
    val plannedDrinks: Int?,
    val actualDrinks: Int?,
    val overnightRecovery: OvernightRecoveryEntity? = null,
)

data class WeekSummary(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val days: List<DayRecordItem>,
    val totalPlannedDrinks: Int,
    val totalActualDrinks: Int,
    val plannedDryDays: Int,
    val actualDryDays: Int,
    val plannedDaysCount: Int,
    val loggedDaysCount: Int,
    val unloggedPlannedDaysCount: Int,
    val targetStatus: WeekTargetStatus,
)
