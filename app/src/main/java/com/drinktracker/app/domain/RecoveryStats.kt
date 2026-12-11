package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import java.time.LocalDate

data class RecoveryCohortSummary(
    val nightsCount: Int = 0,
    val avgSleepHours: Double? = null,
    val avgSleepingHrBpm: Double? = null,
    val avgHrvMs: Double? = null,
)

data class RecoveryTierSummary(
    val label: String,
    val minDrinks: Int,
    val maxDrinks: Int?,
    val summary: RecoveryCohortSummary,
    val sleepHoursDeltaVsDry: Double? = null,
    val sleepingHrDeltaVsDry: Double? = null,
    val hrvDeltaVsDry: Double? = null,
)

data class RecoverySummaryStats(
    val totalRecoveryNights: Int = 0,
    val dryNights: RecoveryCohortSummary = RecoveryCohortSummary(),
    val drinkingNights: RecoveryCohortSummary = RecoveryCohortSummary(),
    val volumeTiers: List<RecoveryTierSummary> = emptyList(),
)

data class WeekRecoverySummary(
    val nightsCount: Int,
    val avgSleepHours: Double? = null,
    val avgSleepingHrBpm: Double? = null,
    val avgHrvMs: Double? = null,
)

data class LastNightRecoverySummary(
    val date: LocalDate,
    val yesterdayActualDrinks: Int?,
    val sleepDurationMinutes: Int?,
    val sleepSegments: Int?,
    val sleepingHrAvgBpm: Double?,
    val sleepingHrDeltaVsDry: Double?,
    val hrvRmssdMs: Double?,
    val hrvDeltaVsDry: Double?,
    val isBackToBackWarning: Boolean,
    val isHighStrain: Boolean,
)

enum class RecoveryChartMetric(val label: String, val unit: String) {
    SLEEP_HR("Sleep HR", "bpm"),
    HRV("HRV", "ms"),
    SLEEP_HOURS("Sleep", "h"),
}

data class RecoveryTimelinePoint(
    val date: LocalDate,
    val actualDrinks: Int?,
    val plannedDrinks: Int?,
    val sleepHours: Double?,
    val sleepingHrAvgBpm: Double?,
    val hrvRmssdMs: Double?,
    val sleepSegments: Int?,
    val isHighStrain: Boolean,
) {
    fun metricValue(metric: RecoveryChartMetric): Double? = when (metric) {
        RecoveryChartMetric.SLEEP_HR -> sleepingHrAvgBpm
        RecoveryChartMetric.HRV -> hrvRmssdMs
        RecoveryChartMetric.SLEEP_HOURS -> sleepHours
    }
}

object RecoveryStatsCalculator {

    const val HIGH_STRAIN_HR_DELTA_BPM = 8.0

    fun calculate(
        records: List<DailyRecordEntity>,
        recoveryByDate: Map<String, OvernightRecoveryEntity>,
    ): RecoverySummaryStats {
        if (recoveryByDate.isEmpty()) {
            return RecoverySummaryStats()
        }
        val actualByDate = records.associate { it.date to it.actualDrinks }
        val paired = recoveryByDate.entries.mapNotNull { (date, recovery) ->
            val actual = actualByDate[date] ?: return@mapNotNull null
            actual to recovery
        }

        val dryRecoveries = paired.filter { (actual, _) -> actual == 0 }.map { it.second }
        val drinkingRecoveries = paired.filter { (actual, _) -> actual > 0 }.map { it.second }
        val drySummary = summarizeCohort(dryRecoveries)

        val tierSpecs = listOf(
            Triple("Dry (0)", 0, 0),
            Triple("1–6 drinks", 1, 6),
            Triple("7–9 drinks", 7, 9),
            Triple("10+ drinks", 10, null),
        )
        val volumeTiers = tierSpecs.mapNotNull { (label, minDrinks, maxDrinks) ->
            val matching = paired
                .filter { (actual, _) ->
                    actual >= minDrinks && (maxDrinks == null || actual <= maxDrinks)
                }
                .map { it.second }
            if (matching.isEmpty()) {
                null
            } else {
                val tierSummary = summarizeCohort(matching)
                val isDrinkingTier = minDrinks > 0
                RecoveryTierSummary(
                    label = label,
                    minDrinks = minDrinks,
                    maxDrinks = maxDrinks,
                    summary = tierSummary,
                    sleepHoursDeltaVsDry = if (isDrinkingTier && tierSummary.avgSleepHours != null && drySummary.avgSleepHours != null) {
                        tierSummary.avgSleepHours - drySummary.avgSleepHours
                    } else {
                        null
                    },
                    sleepingHrDeltaVsDry = if (isDrinkingTier && tierSummary.avgSleepingHrBpm != null && drySummary.avgSleepingHrBpm != null) {
                        tierSummary.avgSleepingHrBpm - drySummary.avgSleepingHrBpm
                    } else {
                        null
                    },
                    hrvDeltaVsDry = if (isDrinkingTier && tierSummary.avgHrvMs != null && drySummary.avgHrvMs != null) {
                        tierSummary.avgHrvMs - drySummary.avgHrvMs
                    } else {
                        null
                    },
                )
            }
        }

        return RecoverySummaryStats(
            totalRecoveryNights = recoveryByDate.size,
            dryNights = drySummary,
            drinkingNights = summarizeCohort(drinkingRecoveries),
            volumeTiers = volumeTiers,
        )
    }

    fun isHighStrainNight(
        recovery: OvernightRecoveryEntity,
        dryBaseline: RecoveryCohortSummary,
    ): Boolean {
        val elevatedHr = recovery.sleepingHrAvgBpm != null &&
            dryBaseline.avgSleepingHrBpm != null &&
            (recovery.sleepingHrAvgBpm - dryBaseline.avgSleepingHrBpm) >= HIGH_STRAIN_HR_DELTA_BPM
        val splitSleep = (recovery.sleepSegments ?: 1) > 1
        return elevatedHr || splitSleep
    }

    fun buildLastNightSummary(
        yesterdayDate: LocalDate,
        yesterdayRecord: DailyRecordEntity?,
        yesterdayRecovery: OvernightRecoveryEntity?,
        dryBaseline: RecoveryCohortSummary,
    ): LastNightRecoverySummary? {
        if (yesterdayRecovery == null) return null

        val hrDelta = if (yesterdayRecovery.sleepingHrAvgBpm != null &&
            dryBaseline.avgSleepingHrBpm != null
        ) {
            yesterdayRecovery.sleepingHrAvgBpm - dryBaseline.avgSleepingHrBpm
        } else {
            null
        }
        val hrvDelta = if (yesterdayRecovery.hrvRmssdMs != null &&
            dryBaseline.avgHrvMs != null
        ) {
            yesterdayRecovery.hrvRmssdMs - dryBaseline.avgHrvMs
        } else {
            null
        }
        val yesterdayActual = yesterdayRecord?.actualDrinks

        return LastNightRecoverySummary(
            date = yesterdayDate,
            yesterdayActualDrinks = yesterdayActual,
            sleepDurationMinutes = yesterdayRecovery.sleepDurationMinutes,
            sleepSegments = yesterdayRecovery.sleepSegments,
            sleepingHrAvgBpm = yesterdayRecovery.sleepingHrAvgBpm,
            sleepingHrDeltaVsDry = hrDelta,
            hrvRmssdMs = yesterdayRecovery.hrvRmssdMs,
            hrvDeltaVsDry = hrvDelta,
            isBackToBackWarning = (yesterdayActual ?: 0) > 0,
            isHighStrain = isHighStrainNight(yesterdayRecovery, dryBaseline),
        )
    }

    fun summarizeWeek(
        weekStart: LocalDate,
        recoveryByDate: Map<LocalDate, OvernightRecoveryEntity>,
    ): WeekRecoverySummary? {
        val weekRecoveries = (0L..6L).mapNotNull { offset ->
            recoveryByDate[weekStart.plusDays(offset)]
        }
        return summarizePeriod(weekRecoveries)
    }

    fun summarizePeriod(recoveries: List<OvernightRecoveryEntity>): WeekRecoverySummary? {
        if (recoveries.isEmpty()) return null
        val cohort = summarizeCohort(recoveries)
        return WeekRecoverySummary(
            nightsCount = cohort.nightsCount,
            avgSleepHours = cohort.avgSleepHours,
            avgSleepingHrBpm = cohort.avgSleepingHrBpm,
            avgHrvMs = cohort.avgHrvMs,
        )
    }

    fun buildTimelinePoints(
        records: List<DailyRecordEntity>,
        recoveryByDate: Map<String, OvernightRecoveryEntity>,
        endDate: LocalDate,
        days: Int = 30,
    ): List<RecoveryTimelinePoint> {
        if (days <= 0) return emptyList()
        val dryBaseline = calculate(records, recoveryByDate).dryNights
        val recordsByIso = records.associateBy { it.date }
        val startDate = endDate.minusDays((days - 1).toLong())
        return (0 until days).map { offset ->
            val date = startDate.plusDays(offset.toLong())
            val iso = date.toString()
            toTimelinePoint(
                date = date,
                record = recordsByIso[iso],
                recovery = recoveryByDate[iso],
                dryBaseline = dryBaseline,
            )
        }
    }

    private fun toTimelinePoint(
        date: LocalDate,
        record: DailyRecordEntity?,
        recovery: OvernightRecoveryEntity?,
        dryBaseline: RecoveryCohortSummary,
    ): RecoveryTimelinePoint {
        return RecoveryTimelinePoint(
            date = date,
            actualDrinks = record?.actualDrinks,
            plannedDrinks = record?.plannedDrinks,
            sleepHours = recovery?.sleepDurationMinutes?.div(60.0),
            sleepingHrAvgBpm = recovery?.sleepingHrAvgBpm,
            hrvRmssdMs = recovery?.hrvRmssdMs,
            sleepSegments = recovery?.sleepSegments,
            isHighStrain = recovery != null && isHighStrainNight(recovery, dryBaseline),
        )
    }

    private fun summarizeCohort(recoveries: List<OvernightRecoveryEntity>): RecoveryCohortSummary {
        if (recoveries.isEmpty()) return RecoveryCohortSummary()
        val sleepHours = recoveries.mapNotNull { it.sleepDurationMinutes?.div(60.0) }
        val sleepingHr = recoveries.mapNotNull { it.sleepingHrAvgBpm }
        val hrv = recoveries.mapNotNull { it.hrvRmssdMs }
        return RecoveryCohortSummary(
            nightsCount = recoveries.size,
            avgSleepHours = sleepHours.takeIf { it.isNotEmpty() }?.average(),
            avgSleepingHrBpm = sleepingHr.takeIf { it.isNotEmpty() }?.average(),
            avgHrvMs = hrv.takeIf { it.isNotEmpty() }?.average(),
        )
    }
}
