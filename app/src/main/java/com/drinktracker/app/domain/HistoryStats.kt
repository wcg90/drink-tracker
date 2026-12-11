package com.drinktracker.app.domain

import java.time.LocalDate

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
