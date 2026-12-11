package com.drinktracker.app.data.healthconnect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class HealthConnectRecoveryAggregatorTest {

    private val est = ZoneOffset.ofHours(-5)

    private fun inst(isoLocal: String): Instant {
        return java.time.LocalDateTime.parse(isoLocal).toInstant(est)
    }

    @Test
    fun `aggregates split fitbit sleep, excludes google fit duplicate and evening nap`() {
        val drinkDate = LocalDate.of(2026, 12, 5)
        val sleepSessions = listOf(
            // Evening nap on Dec 5 (should be excluded because end hour >= 15)
            SleepSessionInput(
                startTime = inst("2026-12-05T16:00:00"),
                startOffset = est,
                endTime = inst("2026-12-05T16:45:00"),
                endOffset = est,
                sourcePackage = "com.fitbit.FitbitMobile",
            ),
            // Split segment 1 (Fitbit)
            SleepSessionInput(
                startTime = inst("2026-12-06T01:59:00"),
                startOffset = est,
                endTime = inst("2026-12-06T06:16:00"),
                endOffset = est,
                sourcePackage = "com.fitbit.FitbitMobile",
                stages = listOf(
                    SleepStageInput(inst("2026-12-06T01:59:00"), inst("2026-12-06T02:17:00"), HealthConnectRecoveryAggregator.STAGE_TYPE_OTHER),
                    SleepStageInput(inst("2026-12-06T02:17:00"), inst("2026-12-06T04:40:00"), HealthConnectRecoveryAggregator.STAGE_TYPE_SLEEPING_LIGHT),
                    SleepStageInput(inst("2026-12-06T04:40:00"), inst("2026-12-06T05:57:00"), HealthConnectRecoveryAggregator.STAGE_TYPE_SLEEPING_DEEP),
                    SleepStageInput(inst("2026-12-06T05:57:00"), inst("2026-12-06T06:16:00"), HealthConnectRecoveryAggregator.STAGE_TYPE_SLEEPING_REM),
                ),
            ),
            // Split segment 2 (Fitbit)
            SleepSessionInput(
                startTime = inst("2026-12-06T08:09:00"),
                startOffset = est,
                endTime = inst("2026-12-06T09:05:00"),
                endOffset = est,
                sourcePackage = "com.fitbit.FitbitMobile",
                stages = listOf(
                    SleepStageInput(inst("2026-12-06T08:09:00"), inst("2026-12-06T08:40:00"), HealthConnectRecoveryAggregator.STAGE_TYPE_OTHER),
                    SleepStageInput(inst("2026-12-06T08:40:00"), inst("2026-12-06T09:05:00"), HealthConnectRecoveryAggregator.STAGE_TYPE_SLEEPING_LIGHT),
                ),
            ),
            // Duplicate Google Fit session (should be ignored when Fitbit is present)
            SleepSessionInput(
                startTime = inst("2026-12-06T02:00:00"),
                startOffset = est,
                endTime = inst("2026-12-06T06:30:00"),
                endOffset = est,
                sourcePackage = "com.google.android.apps.fitness",
            ),
        )

        val hrSamples = listOf(
            // Daytime sample before sleep (excluded)
            HeartRateSampleInput(inst("2026-12-06T01:30:00"), 102L, "com.fitbit.FitbitMobile"),
            // Awake gap between segments (excluded)
            HeartRateSampleInput(inst("2026-12-06T07:00:00"), 99L, "com.fitbit.FitbitMobile"),
            // In-sleep samples
            HeartRateSampleInput(inst("2026-12-06T02:30:00"), 75L, "com.fitbit.FitbitMobile"),
            HeartRateSampleInput(inst("2026-12-06T03:30:00"), 80L, "com.fitbit.FitbitMobile"),
            HeartRateSampleInput(inst("2026-12-06T04:30:00"), 85L, "com.fitbit.FitbitMobile"),
            HeartRateSampleInput(inst("2026-12-06T08:45:00"), 90L, "com.fitbit.FitbitMobile"),
        )

        val rhrRecords = listOf(
            // Google Fit lagged RHR (should not override Fitbit)
            InstantMetricInput(inst("2026-12-06T00:00:00"), est, 65.0, "com.google.android.apps.fitness"),
            InstantMetricInput(inst("2026-12-06T06:16:00"), est, 73.0, "com.fitbit.FitbitMobile"),
        )
        val hrvRecords = listOf(
            InstantMetricInput(inst("2026-12-06T06:16:00"), est, 11.95, "com.fitbit.FitbitMobile"),
        )
        val respRecords = listOf(
            InstantMetricInput(inst("2026-12-06T06:16:00"), est, 17.0, "com.fitbit.FitbitMobile"),
        )

        val result = HealthConnectRecoveryAggregator.aggregateForDate(
            drinkDate = drinkDate,
            sleepSessions = sleepSessions,
            hrSamples = hrSamples,
            rhrRecords = rhrRecords,
            hrvRecords = hrvRecords,
            respRecords = respRecords,
            syncedAt = 123456L,
        )

        assertNotNull(result)
        result!!
        assertEquals("2026-12-05", result.date)
        assertEquals(2, result.sleepSegments)
        assertEquals(264, result.sleepDurationMinutes) // 143 + 77 + 19 + 25 = 264 min (4.4h)
        assertEquals(77, result.deepSleepMinutes)
        assertEquals(19, result.remSleepMinutes)
        assertEquals(82.5, result.sleepingHrAvgBpm!!, 0.01)
        assertEquals(76.5, result.sleepingHrP10Bpm!!, 0.01)
        assertEquals(75, result.sleepingHrMinBpm)
        assertEquals(73, result.restingHeartRateBpm)
        assertEquals(11.95, result.hrvRmssdMs!!, 0.01)
        assertEquals(17.0, result.respiratoryRateBpm!!, 0.01)
        assertEquals("com.fitbit.FitbitMobile", result.sourcePackage)
        assertEquals(123456L, result.syncedAt)
    }

    @Test
    fun `returns null when no overnight data exists for target date`() {
        val result = HealthConnectRecoveryAggregator.aggregateForDate(
            drinkDate = LocalDate.of(2026, 12, 6),
            sleepSessions = emptyList(),
            hrSamples = emptyList(),
            rhrRecords = emptyList(),
            hrvRecords = emptyList(),
            respRecords = emptyList(),
            syncedAt = 100L,
        )
        assertNull(result)
    }
}
