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
    fun `calculates dry vs drinking recovery averages, volume tiers, and weekly summary`() {
        val records = listOf(
            DailyRecordEntity("2026-12-02", plannedDrinks = 0, actualDrinks = 4, updatedAt = 1L),
            DailyRecordEntity("2026-12-03", plannedDrinks = 0, actualDrinks = 0, updatedAt = 1L),
            DailyRecordEntity("2026-12-04", plannedDrinks = 0, actualDrinks = 0, updatedAt = 2L),
            DailyRecordEntity("2026-12-05", plannedDrinks = 12, actualDrinks = 20, updatedAt = 3L),
            DailyRecordEntity("2026-12-06", plannedDrinks = 0, actualDrinks = null, updatedAt = 4L),
        )
        val recoveries = listOf(
            OvernightRecoveryEntity(
                date = "2026-12-02",
                sleepDurationMinutes = 390,
                sleepingHrAvgBpm = 75.0,
                hrvRmssdMs = 15.0,
                syncedAt = 9L,
            ),
            OvernightRecoveryEntity(
                date = "2026-12-03",
                sleepDurationMinutes = 360,
                sleepingHrAvgBpm = 70.0,
                hrvRmssdMs = 18.0,
                syncedAt = 10L,
            ),
            OvernightRecoveryEntity(
                date = "2026-12-04",
                sleepDurationMinutes = 420,
                sleepingHrAvgBpm = 72.0,
                hrvRmssdMs = 16.0,
                syncedAt = 11L,
            ),
            OvernightRecoveryEntity(
                date = "2026-12-05",
                sleepDurationMinutes = 264,
                sleepSegments = 2,
                sleepingHrAvgBpm = 84.7,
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

        assertEquals(5, stats.totalRecoveryNights)
        assertEquals(2, stats.dryNights.nightsCount)
        assertEquals(6.5, stats.dryNights.avgSleepHours!!, 0.01)
        assertEquals(71.0, stats.dryNights.avgSleepingHrBpm!!, 0.01)
        assertEquals(17.0, stats.dryNights.avgHrvMs!!, 0.01)

        assertEquals(2, stats.drinkingNights.nightsCount)
        assertEquals(5.45, stats.drinkingNights.avgSleepHours!!, 0.01)
        assertEquals(79.85, stats.drinkingNights.avgSleepingHrBpm!!, 0.01)
        assertEquals(13.48, stats.drinkingNights.avgHrvMs!!, 0.01)

        // Volume tiers: Dry (0), 1-6 drinks, 10+ drinks (7-9 omitted when empty)
        assertEquals(3, stats.volumeTiers.size)
        assertEquals("Dry (0)", stats.volumeTiers[0].label)
        assertEquals(2, stats.volumeTiers[0].summary.nightsCount)
        assertNull(stats.volumeTiers[0].sleepHoursDeltaVsDry)
        assertNull(stats.volumeTiers[0].sleepingHrDeltaVsDry)
        assertNull(stats.volumeTiers[0].hrvDeltaVsDry)

        assertEquals("1–6 drinks", stats.volumeTiers[1].label)
        assertEquals(1, stats.volumeTiers[1].summary.nightsCount)
        assertEquals(0.0, stats.volumeTiers[1].sleepHoursDeltaVsDry!!, 0.01)
        assertEquals(4.0, stats.volumeTiers[1].sleepingHrDeltaVsDry!!, 0.01)
        assertEquals(-2.0, stats.volumeTiers[1].hrvDeltaVsDry!!, 0.01)

        assertEquals("10+ drinks", stats.volumeTiers[2].label)
        assertEquals(1, stats.volumeTiers[2].summary.nightsCount)
        assertEquals(-2.1, stats.volumeTiers[2].sleepHoursDeltaVsDry!!, 0.01)
        assertEquals(13.7, stats.volumeTiers[2].sleepingHrDeltaVsDry!!, 0.01)
        assertEquals(-5.05, stats.volumeTiers[2].hrvDeltaVsDry!!, 0.01)

        val weekSummary = RecoveryStatsCalculator.summarizeWeek(
            weekStart = LocalDate.of(2026, 11, 30),
            recoveryByDate = recoveries.associateBy { LocalDate.parse(it.date) },
        )
        assertNotNull(weekSummary)
        assertEquals(5, weekSummary!!.nightsCount)
        assertEquals(73.94, weekSummary.avgSleepingHrBpm!!, 0.01)

        val emptyWeek = RecoveryStatsCalculator.summarizeWeek(
            weekStart = LocalDate.of(2026, 11, 2),
            recoveryByDate = recoveries.associateBy { LocalDate.parse(it.date) },
        )
        assertNull(emptyWeek)
    }

    @Test
    fun `buildLastNightSummary and isHighStrainNight flag elevated HR and split sleep`() {
        val dryBaseline = RecoveryCohortSummary(
            nightsCount = 10,
            avgSleepHours = 6.5,
            avgSleepingHrBpm = 72.0,
            avgHrvMs = 17.0,
        )

        val normalDry = OvernightRecoveryEntity(
            date = "2026-12-04",
            sleepDurationMinutes = 400,
            sleepSegments = 1,
            sleepingHrAvgBpm = 71.5,
            hrvRmssdMs = 18.0,
            syncedAt = 10L,
        )
        assertFalse(RecoveryStatsCalculator.isHighStrainNight(normalDry, dryBaseline))

        val highHrOnly = OvernightRecoveryEntity(
            date = "2026-12-05",
            sleepDurationMinutes = 410,
            sleepSegments = 1,
            sleepingHrAvgBpm = 80.5,
            hrvRmssdMs = 12.0,
            syncedAt = 11L,
        )
        assertTrue(RecoveryStatsCalculator.isHighStrainNight(highHrOnly, dryBaseline))

        val splitSleepOnly = OvernightRecoveryEntity(
            date = "2026-12-05",
            sleepDurationMinutes = 300,
            sleepSegments = 2,
            sleepingHrAvgBpm = 73.0,
            hrvRmssdMs = 16.0,
            syncedAt = 12L,
        )
        assertTrue(RecoveryStatsCalculator.isHighStrainNight(splitSleepOnly, dryBaseline))

        val summary = RecoveryStatsCalculator.buildLastNightSummary(
            yesterdayDate = LocalDate.of(2026, 12, 5),
            yesterdayRecord = DailyRecordEntity("2026-12-05", plannedDrinks = 12, actualDrinks = 20, updatedAt = 10L),
            yesterdayRecovery = highHrOnly,
            dryBaseline = dryBaseline,
        )
        assertNotNull(summary)
        summary!!
        assertEquals(20, summary.yesterdayActualDrinks)
        assertEquals(8.5, summary.sleepingHrDeltaVsDry!!, 0.01)
        assertEquals(-5.0, summary.hrvDeltaVsDry!!, 0.01)
        assertTrue(summary.isBackToBackWarning)
        assertTrue(summary.isHighStrain)

        assertNull(
            RecoveryStatsCalculator.buildLastNightSummary(
                yesterdayDate = LocalDate.of(2026, 12, 6),
                yesterdayRecord = null,
                yesterdayRecovery = null,
                dryBaseline = dryBaseline,
            ),
        )
    }

    @Test
    fun `buildTimelinePoints handles gaps and high strain`() {
        val records = listOf(
            DailyRecordEntity("2026-12-03", plannedDrinks = 0, actualDrinks = 0, updatedAt = 1L),
            DailyRecordEntity("2026-12-04", plannedDrinks = 0, actualDrinks = 0, updatedAt = 2L),
            DailyRecordEntity("2026-12-05", plannedDrinks = 12, actualDrinks = 20, updatedAt = 3L),
            DailyRecordEntity("2026-12-06", plannedDrinks = 0, actualDrinks = null, updatedAt = 4L),
        )
        val recoveries = mapOf(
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
                sleepSegments = 2,
                sleepingHrAvgBpm = 84.7,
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
        assertEquals(30, timeline.size)
        assertEquals(LocalDate.of(2026, 11, 7), timeline.first().date)
        assertEquals(LocalDate.of(2026, 12, 6), timeline.last().date)
        assertNull(timeline.first().actualDrinks)
        assertNull(timeline.first().metricValue(RecoveryChartMetric.SLEEP_HR))

        val dec5 = timeline[28]
        assertEquals(LocalDate.of(2026, 12, 5), dec5.date)
        assertEquals(20, dec5.actualDrinks)
        assertTrue(dec5.isHighStrain)
        assertEquals(4.4, dec5.metricValue(RecoveryChartMetric.SLEEP_HOURS)!!, 0.01)
    }
}
