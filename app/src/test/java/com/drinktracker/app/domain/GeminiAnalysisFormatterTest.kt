package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GeminiAnalysisFormatterTest {

    @Test
    fun `prepare formats overview prompt, dry day note, and base csv sorted ascending`() {
        val today = LocalDate.of(2026, 12, 12)
        val records = listOf(
            DailyRecordEntity("2026-12-12", plannedDrinks = 2, actualDrinks = 1, updatedAt = 30L),
            DailyRecordEntity("2026-12-10", plannedDrinks = null, actualDrinks = 0, updatedAt = 10L),
            DailyRecordEntity("2026-12-11", plannedDrinks = 4, actualDrinks = 5, updatedAt = 20L),
        )

        val summary = GeminiAnalysisFormatter.prepare(
            records = records,
            options = GeminiAnalysisOptions(range = GeminiAnalysisRange.LAST_90_DAYS),
            today = today,
        )

        val expectedPayload = GeminiAnalysisFormatter.OVERVIEW_PROMPT + "\n" +
            GeminiAnalysisFormatter.DRY_DAY_CLARIFICATION +
            " Where plannedDrinks is present, also compare actual vs. planned drinks.\n\n" +
            "date,dayOfWeek,plannedDrinks,actualDrinks\n" +
            "2026-12-10,Thu,,0\n" +
            "2026-12-11,Fri,4,5\n" +
            "2026-12-12,Sat,2,1"

        assertTrue(summary.isLoaded)
        assertEquals(3, summary.loggedDaysCount)
        assertEquals(0, summary.recoveryNightsAvailable)
        assertEquals(0, summary.recoveryNightsIncluded)
        assertEquals(LocalDate.of(2026, 12, 10), summary.startDate)
        assertEquals(LocalDate.of(2026, 12, 12), summary.endDate)
        assertEquals(GeminiAnalysisPreset.OVERVIEW, summary.effectivePreset)
        assertEquals(expectedPayload, summary.payload)
    }

    @Test
    fun `prepare appends recovery columns and correlation note when recovery data exists`() {
        val today = LocalDate.of(2026, 12, 12)
        val records = listOf(
            DailyRecordEntity("2026-12-10", plannedDrinks = 0, actualDrinks = 0, updatedAt = 10L),
            DailyRecordEntity("2026-12-11", plannedDrinks = 2, actualDrinks = 3, updatedAt = 20L),
        )
        val recovery = mapOf(
            "2026-12-11" to OvernightRecoveryEntity(
                date = "2026-12-11",
                sleepDurationMinutes = 405,
                deepSleepMinutes = 65,
                remSleepMinutes = 90,
                sleepSegments = 2,
                sleepingHrAvgBpm = 64.26,
                sleepingHrP10Bpm = 59.14,
                sleepingHrMinBpm = 54,
                restingHeartRateBpm = 58,
                hrvRmssdMs = 42.14,
                respiratoryRateBpm = 14.26,
                syncedAt = 100L,
            ),
            // Out-of-range recovery should not be counted
            "2026-01-01" to OvernightRecoveryEntity(
                date = "2026-01-01",
                sleepDurationMinutes = 420,
                syncedAt = 90L,
            ),
        )

        val summary = GeminiAnalysisFormatter.prepare(
            records = records,
            recoveryByDate = recovery,
            options = GeminiAnalysisOptions(range = GeminiAnalysisRange.LAST_90_DAYS),
            today = today,
        )

        val expectedPayload = GeminiAnalysisFormatter.OVERVIEW_PROMPT + "\n" +
            GeminiAnalysisFormatter.DRY_DAY_CLARIFICATION +
            " Where plannedDrinks is present, also compare actual vs. planned drinks.\n" +
            "Also note how drinking volume correlates with sleepDurationMinutes, deepSleepMinutes, " +
            "remSleepMinutes, sleepSegments, sleepingHrAvgBpm, sleepingHrP10Bpm, sleepingHrMinBpm, " +
            "restingHeartRateBpm, hrvRmssdMs, and respiratoryRateBpm.\n\n" +
            "date,dayOfWeek,plannedDrinks,actualDrinks,${GeminiAnalysisFormatter.RECOVERY_CSV_HEADER}\n" +
            "2026-12-10,Thu,0,0,,,,,,,,,,\n" +
            "2026-12-11,Fri,2,3,405,65,90,2,64.3,59.1,54,58,42.1,14.3"

        assertEquals(2, summary.loggedDaysCount)
        assertEquals(1, summary.recoveryNightsAvailable)
        assertEquals(1, summary.recoveryNightsIncluded)
        assertEquals(expectedPayload, summary.payload)
    }

    @Test
    fun `includeRecoveryMetrics false omits recovery columns and prompt note while reporting availability`() {
        val today = LocalDate.of(2026, 12, 12)
        val records = listOf(
            DailyRecordEntity("2026-12-11", plannedDrinks = null, actualDrinks = 3, updatedAt = 20L),
        )
        val recovery = mapOf(
            "2026-12-11" to OvernightRecoveryEntity(
                date = "2026-12-11",
                sleepDurationMinutes = 405,
                sleepingHrAvgBpm = 64.26,
                syncedAt = 100L,
            ),
        )

        val summary = GeminiAnalysisFormatter.prepare(
            records = records,
            recoveryByDate = recovery,
            options = GeminiAnalysisOptions(
                range = GeminiAnalysisRange.LAST_90_DAYS,
                preset = GeminiAnalysisPreset.RECOVERY_IMPACT,
                includeRecoveryMetrics = false,
            ),
            today = today,
        )

        assertEquals(1, summary.recoveryNightsAvailable)
        assertEquals(0, summary.recoveryNightsIncluded)
        assertEquals(GeminiAnalysisPreset.OVERVIEW, summary.effectivePreset)
        val payload = summary.payload!!
        assertFalse(payload.contains("sleepDurationMinutes"))
        assertFalse(payload.contains("sleepingHrAvgBpm"))
        assertFalse(payload.contains("Where plannedDrinks is present"))
        assertTrue(payload.startsWith(GeminiAnalysisFormatter.OVERVIEW_PROMPT))
    }

    @Test
    fun `plan coaching and recovery impact presets format appropriate prompts and fallback safely`() {
        val today = LocalDate.of(2026, 12, 12)
        val records = listOf(
            DailyRecordEntity("2026-12-11", plannedDrinks = 2, actualDrinks = 4, updatedAt = 20L),
        )
        val recovery = mapOf(
            "2026-12-11" to OvernightRecoveryEntity(
                date = "2026-12-11",
                hrvRmssdMs = 35.0,
                syncedAt = 100L,
            ),
        )

        val planWithRecovery = GeminiAnalysisFormatter.prepare(
            records = records,
            recoveryByDate = recovery,
            options = GeminiAnalysisOptions(
                preset = GeminiAnalysisPreset.PLAN_COACHING,
                includeRecoveryMetrics = true,
            ),
            today = today,
        )
        assertTrue(planWithRecovery.payload!!.startsWith(GeminiAnalysisFormatter.PLAN_COACHING_PROMPT))
        assertTrue(planWithRecovery.payload!!.contains("staying on vs. going over plan"))

        val planWithoutRecovery = GeminiAnalysisFormatter.prepare(
            records = records,
            recoveryByDate = emptyMap(),
            options = GeminiAnalysisOptions(preset = GeminiAnalysisPreset.PLAN_COACHING),
            today = today,
        )
        assertTrue(planWithoutRecovery.payload!!.startsWith(GeminiAnalysisFormatter.PLAN_COACHING_PROMPT))
        assertFalse(planWithoutRecovery.payload!!.contains("staying on vs. going over plan"))

        val recoveryImpact = GeminiAnalysisFormatter.prepare(
            records = records,
            recoveryByDate = recovery,
            options = GeminiAnalysisOptions(preset = GeminiAnalysisPreset.RECOVERY_IMPACT),
            today = today,
        )
        assertEquals(GeminiAnalysisPreset.RECOVERY_IMPACT, recoveryImpact.effectivePreset)
        assertTrue(recoveryImpact.payload!!.startsWith(GeminiAnalysisFormatter.RECOVERY_IMPACT_PROMPT))

        val recoveryFallback = GeminiAnalysisFormatter.prepare(
            records = records,
            recoveryByDate = emptyMap(),
            options = GeminiAnalysisOptions(preset = GeminiAnalysisPreset.RECOVERY_IMPACT),
            today = today,
        )
        assertEquals(GeminiAnalysisPreset.OVERVIEW, recoveryFallback.effectivePreset)
        assertTrue(recoveryFallback.payload!!.startsWith(GeminiAnalysisFormatter.OVERVIEW_PROMPT))
    }

    @Test
    fun `format filters inclusively by 90 day, 30 day, and all time ranges and excludes future or unlogged rows`() {
        val today = LocalDate.of(2026, 12, 12)
        val exactly90Start = today.minusDays(89)
        val before90 = today.minusDays(90)
        val exactly30Start = today.minusDays(29)
        val before30 = today.minusDays(30)

        val records = listOf(
            DailyRecordEntity(before90.toString(), plannedDrinks = 0, actualDrinks = 1, updatedAt = 1L),
            DailyRecordEntity(exactly90Start.toString(), plannedDrinks = 0, actualDrinks = 2, updatedAt = 2L),
            DailyRecordEntity(before30.toString(), plannedDrinks = 1, actualDrinks = 3, updatedAt = 3L),
            DailyRecordEntity(exactly30Start.toString(), plannedDrinks = 1, actualDrinks = 4, updatedAt = 4L),
            DailyRecordEntity(today.toString(), plannedDrinks = 2, actualDrinks = null, updatedAt = 5L),
            DailyRecordEntity(today.plusDays(1).toString(), plannedDrinks = 0, actualDrinks = 6, updatedAt = 6L),
        )

        val ninetyDay = GeminiAnalysisFormatter.format(records, range = GeminiAnalysisRange.LAST_90_DAYS, today = today)!!
        assertFalse(ninetyDay.contains(before90.toString()))
        assertTrue(ninetyDay.contains(exactly90Start.toString()))
        assertTrue(ninetyDay.contains(before30.toString()))
        assertTrue(ninetyDay.contains(exactly30Start.toString()))
        assertFalse(ninetyDay.contains("${today},"))
        assertFalse(ninetyDay.contains(today.plusDays(1).toString()))

        val thirtyDay = GeminiAnalysisFormatter.format(records, range = GeminiAnalysisRange.LAST_30_DAYS, today = today)!!
        assertFalse(thirtyDay.contains(before90.toString()))
        assertFalse(thirtyDay.contains(exactly90Start.toString()))
        assertFalse(thirtyDay.contains(before30.toString()))
        assertTrue(thirtyDay.contains(exactly30Start.toString()))

        val allTime = GeminiAnalysisFormatter.format(records, range = GeminiAnalysisRange.ALL_TIME, today = today)!!
        assertTrue(allTime.contains(before90.toString()))
        assertTrue(allTime.contains(exactly90Start.toString()))
        assertFalse(allTime.contains(today.plusDays(1).toString()))
    }

    @Test
    fun `prepare returns loaded empty summary with null payload when no logged records exist in range`() {
        val today = LocalDate.of(2026, 12, 12)

        val emptySummary = GeminiAnalysisFormatter.prepare(emptyList(), today = today)
        assertTrue(emptySummary.isLoaded)
        assertNull(emptySummary.payload)
        assertEquals(0, emptySummary.loggedDaysCount)

        val unloggedAndOldAndFuture = listOf(
            DailyRecordEntity(today.minusDays(100).toString(), plannedDrinks = 0, actualDrinks = 2, updatedAt = 1L),
            DailyRecordEntity(today.toString(), plannedDrinks = 2, actualDrinks = null, updatedAt = 2L),
            DailyRecordEntity(today.plusDays(1).toString(), plannedDrinks = 0, actualDrinks = 1, updatedAt = 3L),
        )
        val filteredEmpty = GeminiAnalysisFormatter.prepare(
            records = unloggedAndOldAndFuture,
            options = GeminiAnalysisOptions(range = GeminiAnalysisRange.LAST_90_DAYS),
            today = today,
        )
        assertTrue(filteredEmpty.isLoaded)
        assertNull(filteredEmpty.payload)
        assertEquals(0, filteredEmpty.loggedDaysCount)
    }
}
