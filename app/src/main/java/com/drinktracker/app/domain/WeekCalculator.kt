package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import com.drinktracker.app.data.preferences.WeekStartDay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object WeekCalculator {

    private val monthDayFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val dayOnlyFormatter = DateTimeFormatter.ofPattern("d", Locale.getDefault())
    private val yearFormatter = DateTimeFormatter.ofPattern("yyyy", Locale.getDefault())

    fun weekStartFor(date: LocalDate, weekStartDay: WeekStartDay): LocalDate {
        return date.with(TemporalAdjusters.previousOrSame(weekStartDay.dayOfWeek))
    }

    fun weekEndFor(weekStart: LocalDate): LocalDate {
        return weekStart.plusDays(6)
    }

    fun summarizeWeek(
        weekStart: LocalDate,
        recordsByDate: Map<LocalDate, DailyRecordEntity>,
        recoveryByDate: Map<LocalDate, OvernightRecoveryEntity> = emptyMap(),
    ): WeekSummary {
        val days = (0L..6L).map { offset ->
            val dayDate = weekStart.plusDays(offset)
            val record = recordsByDate[dayDate]
            DayRecordItem(
                date = dayDate,
                plannedDrinks = record?.plannedDrinks,
                actualDrinks = record?.actualDrinks,
                overnightRecovery = recoveryByDate[dayDate],
            )
        }

        val totalPlannedDrinks = days.sumOf { it.plannedDrinks ?: 0 }
        val totalActualDrinks = days.sumOf { it.actualDrinks ?: 0 }
        val plannedDryDays = days.count { it.plannedDrinks == 0 }
        val actualDryDays = days.count { it.actualDrinks == 0 }
        val plannedDaysCount = days.count { it.plannedDrinks != null }
        val loggedDaysCount = days.count { it.actualDrinks != null }
        val unloggedPlannedDaysCount = days.count {
            it.plannedDrinks != null && it.actualDrinks == null
        }

        val targetStatus = when {
            plannedDaysCount == 0 -> WeekTargetStatus.UNPLANNED
            unloggedPlannedDaysCount > 0 -> WeekTargetStatus.INCOMPLETE
            totalActualDrinks <= totalPlannedDrinks && actualDryDays >= plannedDryDays ->
                WeekTargetStatus.TARGET_MET
            else -> WeekTargetStatus.MISSED
        }

        return WeekSummary(
            weekStart = weekStart,
            weekEnd = weekEndFor(weekStart),
            days = days,
            totalPlannedDrinks = totalPlannedDrinks,
            totalActualDrinks = totalActualDrinks,
            plannedDryDays = plannedDryDays,
            actualDryDays = actualDryDays,
            plannedDaysCount = plannedDaysCount,
            loggedDaysCount = loggedDaysCount,
            unloggedPlannedDaysCount = unloggedPlannedDaysCount,
            targetStatus = targetStatus,
        )
    }

    fun buildCompletedWeeks(
        records: List<DailyRecordEntity>,
        today: LocalDate,
        weekStartDay: WeekStartDay,
    ): List<WeekSummary> {
        val currentWeekStart = weekStartFor(today, weekStartDay)

        val recordsByDate = records.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsedDate ->
                parsedDate to entity
            }
        }.toMap()

        val completedWeekStarts = recordsByDate.entries
            .filter { (_, entity) -> entity.plannedDrinks != null || entity.actualDrinks != null }
            .map { (date, _) -> weekStartFor(date, weekStartDay) }
            .filter { weekStart -> weekStart.isBefore(currentWeekStart) }
            .distinct()
            .sortedDescending()

        return completedWeekStarts.map { weekStart ->
            summarizeWeek(weekStart = weekStart, recordsByDate = recordsByDate)
        }
    }

    fun formatDateRange(
        weekStart: LocalDate,
        weekEnd: LocalDate,
        includeYear: Boolean = false,
    ): String {
        val startText = weekStart.format(monthDayFormatter)
        val endText = if (weekStart.month == weekEnd.month && weekStart.year == weekEnd.year) {
            weekEnd.format(dayOnlyFormatter)
        } else {
            weekEnd.format(monthDayFormatter)
        }
        return if (includeYear) {
            "$startText – $endText, ${weekEnd.format(yearFormatter)}"
        } else {
            "$startText – $endText"
        }
    }

    fun computeAutoPopulatedPlan(
        weekStart: LocalDate,
        today: LocalDate,
        targetWeekRecords: List<DailyRecordEntity>,
        priorWeekRecords: List<DailyRecordEntity>,
    ): Map<LocalDate, Int> {
        val previousWeekEnd = weekStart.minusDays(1)
        if (!previousWeekEnd.isBefore(today)) {
            return emptyMap()
        }

        val targetByDate = targetWeekRecords.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsed ->
                parsed to entity
            }
        }.toMap()

        val weekEnd = weekEndFor(weekStart)
        val hasAnyPlannedDay = (0L..6L).any { offset ->
            val dayDate = weekStart.plusDays(offset)
            !dayDate.isAfter(weekEnd) && targetByDate[dayDate]?.plannedDrinks != null
        }
        if (hasAnyPlannedDay) {
            return emptyMap()
        }

        val priorByDate = priorWeekRecords.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsed ->
                parsed to entity
            }
        }.toMap()

        val result = linkedMapOf<LocalDate, Int>()
        for (offset in 0L..6L) {
            val targetDate = weekStart.plusDays(offset)
            val priorActual = priorByDate[targetDate.minusDays(7)]?.actualDrinks
            if (priorActual != null) {
                result[targetDate] = priorActual.coerceAtLeast(0)
            }
        }
        return result
    }
}
