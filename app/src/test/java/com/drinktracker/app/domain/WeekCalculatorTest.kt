package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.preferences.WeekStartDay
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class WeekCalculatorTest {

    private fun record(date: LocalDate, planned: Int?, actual: Int?): DailyRecordEntity {
        return DailyRecordEntity(
            date = date.toString(),
            plannedDrinks = planned,
            actualDrinks = actual,
            updatedAt = 0L,
        )
    }

    @Test
    fun `weekStartFor supports Monday and Sunday week start days`() {
        val wednesday = LocalDate.of(2026, 11, 25)
        assertEquals(LocalDate.of(2026, 11, 23), WeekCalculator.weekStartFor(wednesday, WeekStartDay.MONDAY))
        assertEquals(LocalDate.of(2026, 11, 22), WeekCalculator.weekStartFor(wednesday, WeekStartDay.SUNDAY))
    }

    @Test
    fun `summarizeWeek returns TARGET_MET when all planned days logged within limits`() {
        val weekStart = LocalDate.of(2026, 11, 16)
        val records = mapOf(
            weekStart to record(weekStart, planned = 0, actual = 0),
            weekStart.plusDays(1) to record(weekStart.plusDays(1), planned = 0, actual = 0),
            weekStart.plusDays(2) to record(weekStart.plusDays(2), planned = 2, actual = 1),
            weekStart.plusDays(3) to record(weekStart.plusDays(3), planned = 2, actual = 2),
        )

        val summary = WeekCalculator.summarizeWeek(weekStart, records)

        assertEquals(WeekTargetStatus.TARGET_MET, summary.targetStatus)
        assertEquals(4, summary.totalPlannedDrinks)
        assertEquals(3, summary.totalActualDrinks)
        assertEquals(2, summary.plannedDryDays)
        assertEquals(2, summary.actualDryDays)
        assertEquals(0, summary.unloggedPlannedDaysCount)
    }

    @Test
    fun `summarizeWeek returns INCOMPLETE when any planned day is unlogged even if it is a planned dry day`() {
        val weekStart = LocalDate.of(2026, 11, 16)
        val records = mapOf(
            weekStart to record(weekStart, planned = 0, actual = null),
            weekStart.plusDays(1) to record(weekStart.plusDays(1), planned = 2, actual = 1),
        )

        val summary = WeekCalculator.summarizeWeek(weekStart, records)

        assertEquals(WeekTargetStatus.INCOMPLETE, summary.targetStatus)
        assertEquals(1, summary.plannedDryDays)
        assertEquals(0, summary.actualDryDays)
        assertEquals(1, summary.unloggedPlannedDaysCount)
    }

    @Test
    fun `summarizeWeek returns MISSED when drinks exceed plan or dry days are missed`() {
        val weekStart = LocalDate.of(2026, 11, 16)
        val records = mapOf(
            weekStart to record(weekStart, planned = 0, actual = 1),
            weekStart.plusDays(1) to record(weekStart.plusDays(1), planned = 2, actual = 1),
        )

        val summary = WeekCalculator.summarizeWeek(weekStart, records)

        assertEquals(WeekTargetStatus.MISSED, summary.targetStatus)
        assertEquals(1, summary.plannedDryDays)
        assertEquals(0, summary.actualDryDays)
    }

    @Test
    fun `summarizeWeek returns UNPLANNED when no days are planned`() {
        val weekStart = LocalDate.of(2026, 11, 16)
        val records = mapOf(
            weekStart to record(weekStart, planned = null, actual = 1),
        )

        val summary = WeekCalculator.summarizeWeek(weekStart, records)

        assertEquals(WeekTargetStatus.UNPLANNED, summary.targetStatus)
    }

    @Test
    fun `buildCompletedWeeks excludes current week and sorts reverse chronologically`() {
        val today = LocalDate.of(2026, 11, 25) // Week starts Nov 23 (Monday)
        val olderWeekDay = LocalDate.of(2026, 11, 10) // Week starts Nov 9
        val recentWeekDay = LocalDate.of(2026, 11, 18) // Week starts Nov 16
        val currentWeekDay = LocalDate.of(2026, 11, 24) // Week starts Nov 23

        val records = listOf(
            record(olderWeekDay, planned = 2, actual = 2),
            record(currentWeekDay, planned = 1, actual = 0),
            record(recentWeekDay, planned = 0, actual = 0),
        )

        val completed = WeekCalculator.buildCompletedWeeks(
            records = records,
            today = today,
            weekStartDay = WeekStartDay.MONDAY,
        )

        assertEquals(2, completed.size)
        assertEquals(LocalDate.of(2026, 11, 16), completed[0].weekStart)
        assertEquals(LocalDate.of(2026, 11, 9), completed[1].weekStart)
    }

    @Test
    fun `computeAutoPopulatedPlan copies logged actuals including dry days from completed prior week`() {
        val priorWeekStart = LocalDate.of(2026, 11, 16)
        val targetWeekStart = LocalDate.of(2026, 11, 23)
        val today = LocalDate.of(2026, 11, 23)

        val priorRecords = listOf(
            record(priorWeekStart, planned = 1, actual = 0),
            record(priorWeekStart.plusDays(1), planned = 2, actual = 2),
            record(priorWeekStart.plusDays(4), planned = 3, actual = 4),
            record(priorWeekStart.plusDays(6), planned = 0, actual = 0),
        )

        val plan = WeekCalculator.computeAutoPopulatedPlan(
            weekStart = targetWeekStart,
            today = today,
            targetWeekRecords = emptyList(),
            priorWeekRecords = priorRecords,
        )

        assertEquals(
            mapOf(
                targetWeekStart to 0,
                targetWeekStart.plusDays(1) to 2,
                targetWeekStart.plusDays(4) to 4,
                targetWeekStart.plusDays(6) to 0,
            ),
            plan,
        )
    }

    @Test
    fun `computeAutoPopulatedPlan skips unlogged days without treating them as zero`() {
        val priorWeekStart = LocalDate.of(2026, 11, 16)
        val targetWeekStart = LocalDate.of(2026, 11, 23)
        val today = LocalDate.of(2026, 11, 25)

        val priorRecords = listOf(
            record(priorWeekStart, planned = 0, actual = null),
            record(priorWeekStart.plusDays(1), planned = 2, actual = 1),
            record(priorWeekStart.plusDays(2), planned = null, actual = null),
        )

        val plan = WeekCalculator.computeAutoPopulatedPlan(
            weekStart = targetWeekStart,
            today = today,
            targetWeekRecords = emptyList(),
            priorWeekRecords = priorRecords,
        )

        assertEquals(mapOf(targetWeekStart.plusDays(1) to 1), plan)
    }

    @Test
    fun `computeAutoPopulatedPlan returns empty when prior week has not ended yet`() {
        val priorWeekStart = LocalDate.of(2026, 11, 23)
        val targetWeekStart = LocalDate.of(2026, 11, 30)

        val priorRecords = listOf(
            record(priorWeekStart, planned = 1, actual = 1),
            record(priorWeekStart.plusDays(6), planned = 2, actual = 2),
        )

        // Mid-prior-week
        assertEquals(
            emptyMap<LocalDate, Int>(),
            WeekCalculator.computeAutoPopulatedPlan(
                weekStart = targetWeekStart,
                today = LocalDate.of(2026, 11, 27),
                targetWeekRecords = emptyList(),
                priorWeekRecords = priorRecords,
            ),
        )

        // Final day of prior week (still in progress)
        assertEquals(
            emptyMap<LocalDate, Int>(),
            WeekCalculator.computeAutoPopulatedPlan(
                weekStart = targetWeekStart,
                today = LocalDate.of(2026, 11, 29),
                targetWeekRecords = emptyList(),
                priorWeekRecords = priorRecords,
            ),
        )
    }

    @Test
    fun `computeAutoPopulatedPlan does not overwrite an already planned week`() {
        val priorWeekStart = LocalDate.of(2026, 11, 16)
        val targetWeekStart = LocalDate.of(2026, 11, 23)
        val today = LocalDate.of(2026, 11, 24)

        val priorRecords = listOf(
            record(priorWeekStart, planned = 2, actual = 2),
            record(priorWeekStart.plusDays(1), planned = 1, actual = 3),
        )
        val targetRecords = listOf(
            record(targetWeekStart.plusDays(2), planned = 0, actual = null),
        )

        val plan = WeekCalculator.computeAutoPopulatedPlan(
            weekStart = targetWeekStart,
            today = today,
            targetWeekRecords = targetRecords,
            priorWeekRecords = priorRecords,
        )

        assertEquals(emptyMap<LocalDate, Int>(), plan)
    }

    @Test
    fun `computeAutoPopulatedPlan still populates when target week has logged actuals but no planned days`() {
        val priorWeekStart = LocalDate.of(2026, 11, 16)
        val targetWeekStart = LocalDate.of(2026, 11, 23)
        val today = LocalDate.of(2026, 11, 24)

        val priorRecords = listOf(
            record(priorWeekStart, planned = 1, actual = 2),
        )
        val targetRecords = listOf(
            record(targetWeekStart, planned = null, actual = 1),
        )

        val plan = WeekCalculator.computeAutoPopulatedPlan(
            weekStart = targetWeekStart,
            today = today,
            targetWeekRecords = targetRecords,
            priorWeekRecords = priorRecords,
        )

        assertEquals(mapOf(targetWeekStart to 2), plan)
    }
}
