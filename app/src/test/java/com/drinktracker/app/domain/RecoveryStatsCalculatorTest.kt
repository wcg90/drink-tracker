package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecoveryStatsCalculatorTest {

    @Test
    fun `calculates dry vs drinking recovery averages, refined volume tiers, REM Deep RHR, and weekly summary`() {
        val records = listOf(
            DailyRecordEntity("2026-12-01", plannedDrinks = 0, actualDrinks = 2, updatedAt = 1L),
            DailyRecordEntity("2026-12-02", plannedDrinks = 0, actualDrinks = 4, updatedAt = 1L),
            DailyRecordEntity("2026-12-03", plannedDrinks = 0, actualDrinks = 0, updatedAt = 1L),
            DailyRecordEntity("2026-12-04", plannedDrinks = 0, actualDrinks = 0, updatedAt = 2L),
            DailyRecordEntity("2026-12-05", plannedDrinks = 12, actualDrinks = 20, updatedAt = 3L),
            DailyRecordEntity("2026-12-06", plannedDrinks = 0, actualDrinks = null, updatedAt = 4L),
        )
        val recoveries = listOf(
            OvernightRecoveryEntity(
                date = "2026-12-01",
                sleepDurationMinutes = 400,
                deepSleepMinutes = 60,
                remSleepMinutes = 80,
                sleepingHrAvgBpm = 72.0,
                restingHeartRateBpm = 58,
                hrvRmssdMs = 16.0,
                syncedAt = 8L,
            ),
            OvernightRecoveryEntity(
                date = "2026-12-02",
                sleepDurationMinutes = 390,
                deepSleepMinutes = 50,
                remSleepMinutes = 60,
                sleepingHrAvgBpm = 75.0,
                restingHeartRateBpm = 60,
                hrvRmssdMs = 15.0,
                syncedAt = 9L,
            ),
            OvernightRecoveryEntity(
                date = "2026-12-03",
                sleepDurationMinutes = 360,
                deepSleepMinutes = 72,
                remSleepMinutes = 90,
                sleepingHrAvgBpm = 70.0,
                restingHeartRateBpm = 56,
                hrvRmssdMs = 18.0,
                syncedAt = 10L,
            ),
            OvernightRecoveryEntity(
                date = "2026-12-04",
                sleepDurationMinutes = 420,
                deepSleepMinutes = 84,
                remSleepMinutes = 105,
                sleepingHrAvgBpm = 72.0,
                restingHeartRateBpm = 54,
                hrvRmssdMs = 16.0,
                syncedAt = 11L,
            ),
            OvernightRecoveryEntity(
                date = "2026-12-05",
                sleepDurationMinutes = 264,
                deepSleepMinutes = 26,
                remSleepMinutes = 26,
                sleepSegments = 2,
                sleepingHrAvgBpm = 84.7,
                restingHeartRateBpm = 66,
                hrvRmssdMs = 11.95,
                syncedAt = 12L,
            ),
            // Unlogged actualDrinks -> excluded from dry/drinking cohorts, included in total
            OvernightRecoveryEntity(
                date = "2026-12-06",
                sleepDurationMinutes = 480,
                sleepingHrAvgBpm = 68.0,
                hrvRmssdMs = 20.0,
                syncedAt = 13L,
            ),
        )

        val stats = RecoveryStatsCalculator.calculate(
            records = records,
            recoveryByDate = recoveries.associateBy { it.date },
        )

        assertEquals(6, stats.totalRecoveryNights)
        assertEquals(2, stats.dryNights.nightsCount)
        assertEquals(6.5, stats.dryNights.avgSleepHours!!, 0.01)
        assertEquals(71.0, stats.dryNights.avgSleepingHrBpm!!, 0.01)
        assertEquals(17.0, stats.dryNights.avgHrvMs!!, 0.01)
        assertEquals(25.0, stats.dryNights.avgRemSleepPct!!, 0.01)
        assertEquals(20.0, stats.dryNights.avgDeepSleepPct!!, 0.01)
        assertEquals(55.0, stats.dryNights.avgRestingHrBpm!!, 0.01)

        assertEquals(3, stats.drinkingNights.nightsCount)

        // Volume tiers: Dry (0), 1-2 drinks, 3-5 drinks, 10+ drinks (6-9 omitted when empty)
        assertEquals(listOf("Dry (0)", "1–2 drinks", "3–5 drinks", "10+ drinks"), stats.volumeTiers.map { it.label })
        assertNull(stats.volumeTiers[0].remPctDeltaVsDry)
        assertEquals(-5.0, stats.volumeTiers[1].remPctDeltaVsDry!!, 0.01)
        assertEquals(3.0, stats.volumeTiers[1].restingHrDeltaVsDry!!, 0.01)
        assertEquals(4.0, stats.volumeTiers[2].sleepingHrDeltaVsDry!!, 0.01)
        assertEquals(-2.0, stats.volumeTiers[2].hrvDeltaVsDry!!, 0.01)
        assertEquals(13.7, stats.volumeTiers[3].sleepingHrDeltaVsDry!!, 0.01)
        assertEquals(11.0, stats.volumeTiers[3].restingHrDeltaVsDry!!, 0.01)

        // Consecutive drinking buckets: Dec 1 (1st), Dec 2 (2nd), Dec 5 (1st)
        assertEquals(
            listOf("1st night", "2nd in a row"),
            stats.consecutiveStats.consecutiveDrinkingBuckets.map { it.label },
        )
        assertEquals(2, stats.consecutiveStats.consecutiveDrinkingBuckets[0].summary.nightsCount)
        assertEquals(1, stats.consecutiveStats.consecutiveDrinkingBuckets[1].summary.nightsCount)

        // Bounce-back buckets: Dec 3 (Day 1 Dry after Dec 2), Dec 4 (Day 2 Dry)
        assertEquals(
            listOf("Day 1 Dry", "Day 2 Dry"),
            stats.consecutiveStats.dryBounceBackBuckets.map { it.label },
        )
        assertEquals(1, stats.consecutiveStats.dryBounceBackBuckets[0].summary.nightsCount)
        assertEquals(1, stats.consecutiveStats.dryBounceBackBuckets[1].summary.nightsCount)

        val weekSummary = RecoveryStatsCalculator.summarizeWeek(
            weekStart = LocalDate.of(2026, 11, 30),
            recoveryByDate = recoveries.associateBy { LocalDate.parse(it.date) },
        )
        assertNotNull(weekSummary)
        assertEquals(6, weekSummary!!.nightsCount)

        val emptyWeek = RecoveryStatsCalculator.summarizeWeek(
            weekStart = LocalDate.of(2026, 11, 2),
            recoveryByDate = recoveries.associateBy { LocalDate.parse(it.date) },
        )
        assertNull(emptyWeek)
    }

    @Test
    fun `calculate scopes recovery nights by timeframe while keeping lookbacks intact`() {
        val today = LocalDate.of(2026, 12, 10)
        val oldDate = today.minusDays(45)
        val dayBeforeRecent = today.minusDays(2)
        val recentDate = today.minusDays(1)
        val records = listOf(
            DailyRecordEntity(oldDate.toString(), actualDrinks = 0, updatedAt = 1L),
            DailyRecordEntity(dayBeforeRecent.toString(), actualDrinks = 3, updatedAt = 2L),
            DailyRecordEntity(recentDate.toString(), actualDrinks = 4, updatedAt = 3L),
        )
        val recoveries = mapOf(
            oldDate.toString() to OvernightRecoveryEntity(oldDate.toString(), sleepDurationMinutes = 420, syncedAt = 1L),
            recentDate.toString() to OvernightRecoveryEntity(recentDate.toString(), sleepDurationMinutes = 360, syncedAt = 2L),
        )

        val last30 = RecoveryStatsCalculator.calculate(
            records = records,
            recoveryByDate = recoveries,
            timeframe = HistoryTimeframe.DAYS_30,
            today = today,
        )
        assertEquals(1, last30.totalRecoveryNights)
        assertEquals(
            listOf("2nd in a row"),
            last30.consecutiveStats.consecutiveDrinkingBuckets.map { it.label },
        )
    }

    @Test
    fun `buildLastNightSummary populates consecutive nights, bounce-back day, and stage percentages`() {
        val dryBaseline = RecoveryCohortSummary(
            nightsCount = 10,
            avgSleepHours = 6.5,
            avgSleepingHrBpm = 72.0,
            avgHrvMs = 17.0,
        )

        val recordsByDate = mapOf(
            LocalDate.of(2026, 12, 3) to DailyRecordEntity("2026-12-03", actualDrinks = 3, updatedAt = 1L),
            LocalDate.of(2026, 12, 4) to DailyRecordEntity("2026-12-04", actualDrinks = 4, updatedAt = 2L),
            LocalDate.of(2026, 12, 5) to DailyRecordEntity("2026-12-05", plannedDrinks = 12, actualDrinks = 20, updatedAt = 3L),
            LocalDate.of(2026, 12, 6) to DailyRecordEntity("2026-12-06", actualDrinks = 0, updatedAt = 4L),
        )

        val highHrOnly = OvernightRecoveryEntity(
            date = "2026-12-05",
            sleepDurationMinutes = 400,
            deepSleepMinutes = 60,
            remSleepMinutes = 80,
            sleepSegments = 1,
            sleepingHrAvgBpm = 80.5,
            restingHeartRateBpm = 62,
            hrvRmssdMs = 12.0,
            syncedAt = 11L,
        )
        assertTrue(RecoveryStatsCalculator.isHighStrainNight(highHrOnly, dryBaseline))
        assertTrue(RecoveryStatsCalculator.isElevatedStrainNight(highHrOnly, dryBaseline))

        val normalDry = OvernightRecoveryEntity(
            date = "2026-12-04",
            sleepDurationMinutes = 400,
            sleepSegments = 1,
            sleepingHrAvgBpm = 71.5,
            hrvRmssdMs = 18.0,
            syncedAt = 10L,
        )
        assertFalse(RecoveryStatsCalculator.isHighStrainNight(normalDry, dryBaseline))
        assertFalse(RecoveryStatsCalculator.isElevatedStrainNight(normalDry, dryBaseline))

        val drinkingSummary = RecoveryStatsCalculator.buildLastNightSummary(
            yesterdayDate = LocalDate.of(2026, 12, 5),
            yesterdayRecord = recordsByDate[LocalDate.of(2026, 12, 5)],
            yesterdayRecovery = highHrOnly,
            dryBaseline = dryBaseline,
            recordsByDate = recordsByDate,
        )!!
        assertEquals(3, drinkingSummary.consecutiveDrinkingNights)
        assertNull(drinkingSummary.dryRecoveryDayNumber)
        assertEquals(20.0, drinkingSummary.remSleepPct!!, 0.01)
        assertEquals(15.0, drinkingSummary.deepSleepPct!!, 0.01)
        assertEquals(62, drinkingSummary.restingHeartRateBpm)
        assertTrue(drinkingSummary.isBackToBackWarning)
        assertTrue(drinkingSummary.isHighStrain)

        val bounceBackSummary = RecoveryStatsCalculator.buildLastNightSummary(
            yesterdayDate = LocalDate.of(2026, 12, 6),
            yesterdayRecord = recordsByDate[LocalDate.of(2026, 12, 6)],
            yesterdayRecovery = normalDry.copy(date = "2026-12-06"),
            dryBaseline = dryBaseline,
            recordsByDate = recordsByDate,
        )!!
        assertEquals(0, bounceBackSummary.consecutiveDrinkingNights)
        assertEquals(1, bounceBackSummary.dryRecoveryDayNumber)
        assertFalse(bounceBackSummary.isBackToBackWarning)
    }

    @Test
    fun `buildTimelinePoints exposes REM pct, Deep pct, and RHR metrics`() {
        val records = listOf(
            DailyRecordEntity("2026-12-05", plannedDrinks = 12, actualDrinks = 20, updatedAt = 3L),
        )
        val recoveries = mapOf(
            "2026-12-05" to OvernightRecoveryEntity(
                date = "2026-12-05",
                sleepDurationMinutes = 300,
                deepSleepMinutes = 45,
                remSleepMinutes = 60,
                sleepSegments = 2,
                sleepingHrAvgBpm = 84.7,
                restingHeartRateBpm = 64,
                hrvRmssdMs = 11.95,
                syncedAt = 12L,
            ),
        )

        val timeline = RecoveryStatsCalculator.buildTimelinePoints(
            records = records,
            recoveryByDate = recoveries,
            endDate = LocalDate.of(2026, 12, 6),
            days = 30,
        )
        val dec5 = timeline[28]
        assertEquals(20.0, dec5.metricValue(RecoveryChartMetric.REM_PCT)!!, 0.01)
        assertEquals(15.0, dec5.metricValue(RecoveryChartMetric.DEEP_PCT)!!, 0.01)
        assertEquals(64.0, dec5.metricValue(RecoveryChartMetric.RHR)!!, 0.01)
        assertTrue(dec5.isHighStrain)
    }
}
