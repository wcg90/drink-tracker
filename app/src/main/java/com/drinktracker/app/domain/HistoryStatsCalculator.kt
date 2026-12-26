package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.preferences.WeekStartDay
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

object HistoryStatsCalculator {

    private const val ROLLING_WEEK_WINDOW = 4
    const val DEFAULT_RECENT_WEEKS_LIMIT = 8

    fun maxRecentWeeksFor(timeframe: HistoryTimeframe): Int = when (timeframe) {
        HistoryTimeframe.DAYS_30 -> 5
        HistoryTimeframe.DAYS_90 -> 13
        HistoryTimeframe.ALL_TIME -> 20
    }

    fun startDateFor(today: LocalDate, timeframe: HistoryTimeframe): LocalDate? {
        return timeframe.days?.let { today.minusDays(it - 1) }
    }

    fun filterRecordsByTimeframe(
        records: List<DailyRecordEntity>,
        today: LocalDate,
        timeframe: HistoryTimeframe,
    ): List<DailyRecordEntity> {
        val startDate = startDateFor(today, timeframe) ?: return records.filter { entity ->
            val parsedDate = runCatching { LocalDate.parse(entity.date) }.getOrNull()
                ?: return@filter false
            !parsedDate.isAfter(today)
        }
        return records.filter { entity ->
            val parsedDate = runCatching { LocalDate.parse(entity.date) }.getOrNull()
                ?: return@filter false
            !parsedDate.isBefore(startDate) && !parsedDate.isAfter(today)
        }
    }

    fun filterWeeksByTimeframe(
        completedWeeks: List<WeekSummary>,
        today: LocalDate,
        timeframe: HistoryTimeframe,
    ): List<WeekSummary> {
        val startDate = startDateFor(today, timeframe) ?: return completedWeeks
        return completedWeeks.filter { week -> !week.weekEnd.isBefore(startDate) }
    }

    fun calculate(
        records: List<DailyRecordEntity>,
        completedWeeks: List<WeekSummary>,
        today: LocalDate,
        maxRecentWeeks: Int = DEFAULT_RECENT_WEEKS_LIMIT,
        timeframe: HistoryTimeframe = HistoryTimeframe.ALL_TIME,
    ): HistoryStats {
        val allActualByDate = records.mapNotNull { entity ->
            val actual = entity.actualDrinks ?: return@mapNotNull null
            val parsedDate = runCatching { LocalDate.parse(entity.date) }.getOrNull()
                ?: return@mapNotNull null
            if (parsedDate.isAfter(today)) {
                return@mapNotNull null
            }
            parsedDate to actual
        }.toMap()

        val startDate = startDateFor(today, timeframe)
        val scopedActualByDate = if (startDate != null) {
            allActualByDate.filterKeys { date -> !date.isBefore(startDate) }
        } else {
            allActualByDate
        }
        val scopedWeeks = if (startDate != null) {
            completedWeeks.filter { week -> !week.weekEnd.isBefore(startDate) }
        } else {
            completedWeeks
        }

        val totalDryDays = scopedActualByDate.count { (_, actual) -> actual == 0 }
        val totalDrinkingDays = scopedActualByDate.count { (_, actual) -> actual > 0 }
        // Streaks always use the full history up to today so they aren't artificially truncated.
        val currentDryStreak = calculateCurrentDryStreak(allActualByDate, today)
        val longestDryStreak = calculateLongestDryStreak(allActualByDate)

        val sortedWeeksDesc = scopedWeeks.sortedByDescending { it.weekStart }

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

    fun calculateDayOfWeekStats(
        records: List<DailyRecordEntity>,
        today: LocalDate,
        timeframe: HistoryTimeframe,
        weekStartDay: WeekStartDay,
    ): List<DayOfWeekStat> {
        val scopedRecords = filterRecordsByTimeframe(records, today, timeframe)
        val byDayOfWeek = mutableMapOf<DayOfWeek, MutableList<DailyRecordEntity>>()
        for (entity in scopedRecords) {
            if (entity.actualDrinks == null) continue
            val parsedDate = runCatching { LocalDate.parse(entity.date) }.getOrNull() ?: continue
            byDayOfWeek.getOrPut(parsedDate.dayOfWeek) { mutableListOf() }.add(entity)
        }

        val orderedDays = (0L..6L).map { offset ->
            weekStartDay.dayOfWeek.plus(offset)
        }

        return orderedDays.map { day ->
            val matching = byDayOfWeek[day].orEmpty()
            val loggedDays = matching.size
            val dryDays = matching.count { it.actualDrinks == 0 }
            val avgDrinks = if (loggedDays > 0) {
                matching.sumOf { it.actualDrinks ?: 0 }.toDouble() / loggedDays
            } else {
                null
            }
            val plannedEntries = matching.filter { it.plannedDrinks != null }
            val plannedDays = plannedEntries.size
            val planHitDays = plannedEntries.count { (it.actualDrinks ?: 0) <= (it.plannedDrinks ?: 0) }
            DayOfWeekStat(
                dayOfWeek = day,
                loggedDays = loggedDays,
                dryDays = dryDays,
                avgDrinks = avgDrinks,
                plannedDays = plannedDays,
                planHitDays = planHitDays,
            )
        }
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
