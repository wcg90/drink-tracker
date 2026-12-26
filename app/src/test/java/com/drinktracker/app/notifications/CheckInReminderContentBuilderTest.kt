package com.drinktracker.app.notifications

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.domain.LastNightRecoverySummary
import com.drinktracker.app.domain.WeekSummary
import com.drinktracker.app.domain.WeekTargetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CheckInReminderContentBuilderTest {

    private fun weekSummary(
        totalPlanned: Int,
        totalActual: Int,
        plannedDryDays: Int,
        actualDryDays: Int,
        plannedDaysCount: Int = 7,
    ) = WeekSummary(
        weekStart = LocalDate.of(2026, 12, 7),
        weekEnd = LocalDate.of(2026, 12, 13),
        days = emptyList(),
        totalPlannedDrinks = totalPlanned,
        totalActualDrinks = totalActual,
        plannedDryDays = plannedDryDays,
        actualDryDays = actualDryDays,
        plannedDaysCount = plannedDaysCount,
        loggedDaysCount = 3,
        unloggedPlannedDaysCount = 4,
        targetStatus = WeekTargetStatus.INCOMPLETE,
    )

    @Test
    fun `planned dry day with elevated HR after drinking yesterday warns to protect recovery`() {
        val content = CheckInReminderContentBuilder.build(
            todayRecord = DailyRecordEntity("2026-12-10", plannedDrinks = 0, actualDrinks = null, updatedAt = 1L),
            yesterdayRecord = DailyRecordEntity("2026-12-09", plannedDrinks = 2, actualDrinks = 4, updatedAt = 1L),
            weekSummary = weekSummary(totalPlanned = 6, totalActual = 4, plannedDryDays = 4, actualDryDays = 2),
            currentDryStreak = 0,
            lastNightRecovery = LastNightRecoverySummary(
                date = LocalDate.of(2026, 12, 9),
                yesterdayActualDrinks = 4,
                sleepDurationMinutes = 360,
                sleepSegments = 1,
                sleepingHrAvgBpm = 76.0,
                sleepingHrDeltaVsDry = 5.2,
                hrvRmssdMs = 14.0,
                hrvDeltaVsDry = -3.0,
                isBackToBackWarning = true,
                isHighStrain = false,
            ),
            hasAnyPriorRecords = true,
        )

        assertEquals("Planned Dry Day", content.title)
        assertTrue(content.body.contains("+5 bpm"))
        assertTrue(content.body.contains("protect tonight's recovery"))
    }

    @Test
    fun `planned dry day with active streak encourages keeping streak`() {
        val content = CheckInReminderContentBuilder.build(
            todayRecord = DailyRecordEntity("2026-12-10", plannedDrinks = 0, actualDrinks = null, updatedAt = 1L),
            yesterdayRecord = DailyRecordEntity("2026-12-09", plannedDrinks = 0, actualDrinks = 0, updatedAt = 1L),
            weekSummary = weekSummary(totalPlanned = 6, totalActual = 0, plannedDryDays = 4, actualDryDays = 3),
            currentDryStreak = 4,
            lastNightRecovery = null,
            hasAnyPriorRecords = true,
        )

        assertEquals("Planned Dry Day", content.title)
        assertTrue(content.body.contains("4-day dry streak"))
    }

    @Test
    fun `planned drinking day shows remaining weekly budget and back-to-back heads up`() {
        val content = CheckInReminderContentBuilder.build(
            todayRecord = DailyRecordEntity("2026-12-10", plannedDrinks = 2, actualDrinks = null, updatedAt = 1L),
            yesterdayRecord = DailyRecordEntity("2026-12-09", plannedDrinks = 2, actualDrinks = 2, updatedAt = 1L),
            weekSummary = weekSummary(totalPlanned = 8, totalActual = 2, plannedDryDays = 3, actualDryDays = 1),
            currentDryStreak = 0,
            lastNightRecovery = LastNightRecoverySummary(
                date = LocalDate.of(2026, 12, 9),
                yesterdayActualDrinks = 2,
                sleepDurationMinutes = 400,
                sleepSegments = 1,
                sleepingHrAvgBpm = 72.0,
                sleepingHrDeltaVsDry = 1.0,
                hrvRmssdMs = 17.0,
                hrvDeltaVsDry = 0.0,
                isBackToBackWarning = true,
                isHighStrain = false,
            ),
            hasAnyPriorRecords = true,
        )

        assertEquals("Daily Check-In · Planned: 2", content.title)
        assertTrue(content.body.contains("6 of 8 weekly drinks remaining"))
        assertTrue(content.body.contains("drank yesterday"))
    }

    @Test
    fun `unplanned day with unlogged yesterday appends unlogged yesterday hint`() {
        val content = CheckInReminderContentBuilder.build(
            todayRecord = null,
            yesterdayRecord = null,
            weekSummary = null,
            currentDryStreak = 0,
            lastNightRecovery = null,
            hasAnyPriorRecords = true,
        )

        assertEquals("Daily Check-In", content.title)
        assertTrue(content.body.contains("Yesterday is still unlogged."))
    }

    @Test
    fun `new user with no prior records gets clean default prompt`() {
        val content = CheckInReminderContentBuilder.build(
            todayRecord = null,
            yesterdayRecord = null,
            weekSummary = null,
            currentDryStreak = 0,
            lastNightRecovery = null,
            hasAnyPriorRecords = false,
        )

        assertEquals("Daily Check-In", content.title)
        assertEquals("Take a moment to log today's drinks or mark a dry day.", content.body)
    }
}
