package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecoveryReportFormatterTest {

    @Test
    fun `formatThirtyDaySummary formats window counts, recovery deltas, and tiers`() {
        val records = listOf(
            DailyRecordEntity("2026-12-03", plannedDrinks = 0, actualDrinks = 0, updatedAt = 1L),
            DailyRecordEntity("2026-12-04", plannedDrinks = 0, actualDrinks = 0, updatedAt = 2L),
            DailyRecordEntity("2026-12-05", plannedDrinks = 12, actualDrinks = 20, updatedAt = 3L),
        )
        val recoveryByDate = mapOf(
            "2026-12-03" to OvernightRecoveryEntity(
                date = "2026-12-03",
                sleepDurationMinutes = 360,
                sleepingHrAvgBpm = 70.0,
                hrvRmssdMs = 18.0,
                syncedAt = 10L,
            ),
            "2026-12-04" to OvernightRecoveryEntity(
                date = "2026-12-04",
                sleepDurationMinutes = 420,
                sleepingHrAvgBpm = 72.0,
                hrvRmssdMs = 16.0,
                syncedAt = 11L,
            ),
            "2026-12-05" to OvernightRecoveryEntity(
                date = "2026-12-05",
                sleepDurationMinutes = 264,
                sleepingHrAvgBpm = 84.7,
                hrvRmssdMs = 11.95,
                syncedAt = 12L,
            ),
        )
        val today = LocalDate.of(2026, 12, 6)
        val timeline = RecoveryStatsCalculator.buildTimelinePoints(
            records = records,
            recoveryByDate = recoveryByDate,
            endDate = today,
            days = 30,
        )
        val recoveryStats = RecoveryStatsCalculator.calculate(records, recoveryByDate)
        val historyStats = HistoryStats(
            totalDryDays = 2,
            currentDryStreak = 0,
            longestDryStreak = 2,
        )

        val report = RecoveryReportFormatter.formatThirtyDaySummary(
            timeline = timeline,
            stats = recoveryStats,
            historyStats = historyStats,
            today = today,
        )

        assertTrue(report.contains("Nov 7 – Dec 6, 2026"))
        assertTrue(report.contains("Total drinks: 20 across 3 logged days"))
        assertTrue(report.contains("Dry days: 2 (67%) | Drinking days: 1 | 10+ drink nights: 1"))
        assertTrue(report.contains("Dry nights (2): 6.5h sleep · 71 bpm HR · 17 ms HRV"))
        assertTrue(report.contains("Drinking nights (1): 4.4h sleep · 85 bpm HR · 12 ms HRV [+14 bpm HR, -5 ms HRV vs dry]"))
        assertTrue(report.contains("- Dry (0) (2):"))
        assertTrue(report.contains("- 10+ drinks (1):"))
        assertTrue(report.contains("Consecutive Drinking Nights:"))
    }
}
