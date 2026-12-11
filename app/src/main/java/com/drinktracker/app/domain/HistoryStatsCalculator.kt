package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import java.time.LocalDate
import kotlin.math.roundToInt

object HistoryStatsCalculator {

    private const val ROLLING_WEEK_WINDOW = 4
    const val DEFAULT_RECENT_WEEKS_LIMIT = 8

    fun calculate(
        records: List<DailyRecordEntity>,
        completedWeeks: List<WeekSummary>,
        today: LocalDate,
        maxRecentWeeks: Int = DEFAULT_RECENT_WEEKS_LIMIT,
    ): HistoryStats {
        val actualByDate = records.mapNotNull { entity ->
            val actual = entity.actualDrinks ?: return@mapNotNull null
            val parsedDate = runCatching { LocalDate.parse(entity.date) }.getOrNull()
                ?: return@mapNotNull null
            if (parsedDate.isAfter(today)) {
                return@mapNotNull null
            }
            parsedDate to actual
        }.toMap()

        val totalDryDays = actualByDate.count { (_, actual) -> actual == 0 }
        val totalDrinkingDays = actualByDate.count { (_, actual) -> actual > 0 }
        val currentDryStreak = calculateCurrentDryStreak(actualByDate, today)
        val longestDryStreak = calculateLongestDryStreak(actualByDate)

        val sortedWeeksDesc = completedWeeks.sortedByDescending { it.weekStart }

        val recentLoggedWeeks = sortedWeeksDesc
            .filter { it.loggedDaysCount > 0 }
            .take(ROLLING_WEEK_WINDOW)
        val rollingFourWeekAverage = if (recentLoggedWeeks.isEmpty()) {
            null
        } else {
            recentLoggedWeeks.sumOf { it.totalActualDrinks }.toDouble() / recentLoggedWeeks.size
        }
        val rollingFourWeekAvgDrinkingDays = if (recentLoggedWeeks.isEmpty()) {
            null
        } else {
            recentLoggedWeeks.sumOf { week ->
                week.days.count { (it.actualDrinks ?: 0) > 0 }
            }.toDouble() / recentLoggedWeeks.size
        }

        val plannedCompletedWeeks = sortedWeeksDesc.filter {
            it.plannedDaysCount > 0 && it.loggedDaysCount > 0
        }
        val plannedWeeksTotal = plannedCompletedWeeks.size
        val plannedWeeksHit = plannedCompletedWeeks.count {
            it.totalActualDrinks <= it.totalPlannedDrinks
        }
        val planHitRatePercent = if (plannedWeeksTotal == 0) {
            null
        } else {
            (plannedWeeksHit * 100.0 / plannedWeeksTotal).roundToInt()
        }

        val recentWeeklyTotals = if (maxRecentWeeks <= 0) {
            emptyList()
        } else {
            sortedWeeksDesc
                .take(maxRecentWeeks)
                .reversed()
                .map { week ->
                    val hasPlan = week.plannedDaysCount > 0
                    val actualDrinkingDays = week.days.count { (it.actualDrinks ?: 0) > 0 }
                    val plannedDrinkingDays = week.days.count { (it.plannedDrinks ?: 0) > 0 }
                    WeeklyTrendPoint(
                        weekStart = week.weekStart,
                        weekEnd = week.weekEnd,
                        totalActualDrinks = week.totalActualDrinks,
                        totalPlannedDrinks = week.totalPlannedDrinks,
                        hasPlan = hasPlan,
                        isOverPlan = hasPlan && week.totalActualDrinks > week.totalPlannedDrinks,
                        actualDrinkingDays = actualDrinkingDays,
                        plannedDrinkingDays = plannedDrinkingDays,
                        isOverPlannedDrinkingDays = hasPlan && actualDrinkingDays > plannedDrinkingDays,
                    )
                }
        }

        return HistoryStats(
            totalDryDays = totalDryDays,
            totalDrinkingDays = totalDrinkingDays,
            currentDryStreak = currentDryStreak,
            longestDryStreak = longestDryStreak,
            rollingFourWeekAverage = rollingFourWeekAverage,
            rollingFourWeekAvgDrinkingDays = rollingFourWeekAvgDrinkingDays,
            planHitRatePercent = planHitRatePercent,
            plannedWeeksHit = plannedWeeksHit,
            plannedWeeksTotal = plannedWeeksTotal,
            recentWeeklyTotals = recentWeeklyTotals,
        )
    }

    private fun calculateCurrentDryStreak(
        actualByDate: Map<LocalDate, Int>,
        today: LocalDate,
    ): Int {
        val todayActual = actualByDate[today]
        var cursor = when {
            todayActual == 0 -> today
            todayActual != null -> return 0
            else -> today.minusDays(1)
        }

        var streak = 0
        while (actualByDate[cursor] == 0) {
            streak += 1
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private fun calculateLongestDryStreak(actualByDate: Map<LocalDate, Int>): Int {
        val dryDates = actualByDate
            .filterValues { it == 0 }
            .keys
            .sorted()
        if (dryDates.isEmpty()) return 0

        var longest = 1
        var current = 1
        for (i in 1 until dryDates.size) {
            if (dryDates[i] == dryDates[i - 1].plusDays(1)) {
                current += 1
                if (current > longest) {
                    longest = current
                }
            } else {
                current = 1
            }
        }
        return longest
    }
}
