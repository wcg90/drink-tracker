package com.drinktracker.app.domain

import java.time.DayOfWeek
import java.time.LocalDate

enum class HistoryTimeframe(val label: String, val days: Long?) {
    DAYS_30("30d", 30L),
    DAYS_90("90d", 90L),
    ALL_TIME("All", null),
}

data class DayOfWeekStat(
    val dayOfWeek: DayOfWeek,
    val loggedDays: Int,
    val dryDays: Int,
    val avgDrinks: Double?,
    val plannedDays: Int,
    val planHitDays: Int,
) {
    val dryPercent: Int?
        get() = if (loggedDays > 0) ((dryDays * 100.0) / loggedDays).toInt() else null
}

data class WeeklyTrendPoint(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val totalActualDrinks: Int,
    val totalPlannedDrinks: Int,
    val hasPlan: Boolean,
    val isOverPlan: Boolean,
    val actualDrinkingDays: Int = 0,
    val plannedDrinkingDays: Int = 0,
    val isOverPlannedDrinkingDays: Boolean = false,
)

data class HistoryStats(
    val totalDryDays: Int = 0,
    val totalDrinkingDays: Int = 0,
    val currentDryStreak: Int = 0,
    val longestDryStreak: Int = 0,
    val rollingFourWeekAverage: Double? = null,
    val rollingFourWeekAvgDrinkingDays: Double? = null,
    val planHitRatePercent: Int? = null,
    val plannedWeeksHit: Int = 0,
    val plannedWeeksTotal: Int = 0,
    val recentWeeklyTotals: List<WeeklyTrendPoint> = emptyList(),
)
