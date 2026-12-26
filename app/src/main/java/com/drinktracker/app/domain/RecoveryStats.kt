package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import java.time.LocalDate

data class RecoveryCohortSummary(
    val nightsCount: Int = 0,
    val avgSleepHours: Double? = null,
    val avgSleepingHrBpm: Double? = null,
    val avgHrvMs: Double? = null,
    val avgDeepSleepMinutes: Double? = null,
    val avgRemSleepMinutes: Double? = null,
    val avgDeepSleepPct: Double? = null,
    val avgRemSleepPct: Double? = null,
    val avgRestingHrBpm: Double? = null,
)

data class RecoveryTierSummary(
    val label: String,
    val minDrinks: Int,
    val maxDrinks: Int?,
    val summary: RecoveryCohortSummary,
    val sleepHoursDeltaVsDry: Double? = null,
    val sleepingHrDeltaVsDry: Double? = null,
    val hrvDeltaVsDry: Double? = null,
    val remPctDeltaVsDry: Double? = null,
    val deepPctDeltaVsDry: Double? = null,
    val restingHrDeltaVsDry: Double? = null,
)

data class RecoveryStreakBucket(
    val label: String,
    val summary: RecoveryCohortSummary,
    val sleepHoursDeltaVsDry: Double? = null,
    val sleepingHrDeltaVsDry: Double? = null,
    val hrvDeltaVsDry: Double? = null,
    val remPctDeltaVsDry: Double? = null,
)

data class ConsecutiveRecoveryStats(
    val consecutiveDrinkingBuckets: List<RecoveryStreakBucket> = emptyList(),
    val dryBounceBackBuckets: List<RecoveryStreakBucket> = emptyList(),
)

data class RecoverySummaryStats(
    val totalRecoveryNights: Int = 0,
    val dryNights: RecoveryCohortSummary = RecoveryCohortSummary(),
    val drinkingNights: RecoveryCohortSummary = RecoveryCohortSummary(),
    val volumeTiers: List<RecoveryTierSummary> = emptyList(),
    val consecutiveStats: ConsecutiveRecoveryStats = ConsecutiveRecoveryStats(),
)

data class WeekRecoverySummary(
    val nightsCount: Int,
    val avgSleepHours: Double? = null,
    val avgSleepingHrBpm: Double? = null,
    val avgHrvMs: Double? = null,
    val avgRemSleepPct: Double? = null,
    val avgRestingHrBpm: Double? = null,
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
    val remSleepMinutes: Int? = null,
    val deepSleepMinutes: Int? = null,
    val remSleepPct: Double? = null,
    val deepSleepPct: Double? = null,
    val restingHeartRateBpm: Int? = null,
    val consecutiveDrinkingNights: Int = 0,
    val dryRecoveryDayNumber: Int? = null,
)

enum class RecoveryChartMetric(val label: String, val unit: String) {
    SLEEP_HR("Sleep HR", "bpm"),
    HRV("HRV", "ms"),
    SLEEP_HOURS("Sleep", "h"),
    REM_PCT("REM %", "%"),
    DEEP_PCT("Deep %", "%"),
    RHR("RHR", "bpm"),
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
    val remSleepPct: Double? = null,
    val deepSleepPct: Double? = null,
    val restingHeartRateBpm: Int? = null,
) {
    fun metricValue(metric: RecoveryChartMetric): Double? = when (metric) {
        RecoveryChartMetric.SLEEP_HR -> sleepingHrAvgBpm
        RecoveryChartMetric.HRV -> hrvRmssdMs
        RecoveryChartMetric.SLEEP_HOURS -> sleepHours
        RecoveryChartMetric.REM_PCT -> remSleepPct
        RecoveryChartMetric.DEEP_PCT -> deepSleepPct
        RecoveryChartMetric.RHR -> restingHeartRateBpm?.toDouble()
    }
}

object RecoveryStatsCalculator {

    const val HIGH_STRAIN_HR_DELTA_BPM = 8.0
    const val ELEVATED_HR_DELTA_BPM = 3.0

    fun calculate(
        records: List<DailyRecordEntity>,
        recoveryByDate: Map<String, OvernightRecoveryEntity>,
        timeframe: HistoryTimeframe = HistoryTimeframe.ALL_TIME,
        today: LocalDate? = null,
    ): RecoverySummaryStats {
        if (recoveryByDate.isEmpty()) {
            return RecoverySummaryStats()
        }
        val startDate = if (today != null) HistoryStatsCalculator.startDateFor(today, timeframe) else null
        val scopedRecoveryByDate = if (startDate != null && today != null) {
            recoveryByDate.filterKeys { iso ->
                val parsed = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return@filterKeys false
                !parsed.isBefore(startDate) && !parsed.isAfter(today)
            }
        } else {
            recoveryByDate
        }
        if (scopedRecoveryByDate.isEmpty()) {
            return RecoverySummaryStats()
        }

        // Keep full map for day-by-day consecutive/bounce-back lookbacks.
        val allActualByLocalDate = records.mapNotNull { entity ->
            val actual = entity.actualDrinks ?: return@mapNotNull null
            val parsed = runCatching { LocalDate.parse(entity.date) }.getOrNull() ?: return@mapNotNull null
            parsed to actual
        }.toMap()

        val actualByIso = records.associate { it.date to it.actualDrinks }
        val paired = scopedRecoveryByDate.entries.mapNotNull { (dateIso, recovery) ->
            val actual = actualByIso[dateIso] ?: return@mapNotNull null
            val localDate = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return@mapNotNull null
            Triple(localDate, actual, recovery)
        }

        val dryRecoveries = paired.filter { (_, actual, _) -> actual == 0 }.map { it.third }
        val drinkingRecoveries = paired.filter { (_, actual, _) -> actual > 0 }.map { it.third }
        val drySummary = summarizeCohort(dryRecoveries)

        val tierSpecs = listOf(
            Triple("Dry (0)", 0, 0),
            Triple("1–2 drinks", 1, 2),
            Triple("3–5 drinks", 3, 5),
            Triple("6–9 drinks", 6, 9),
            Triple("10+ drinks", 10, null),
        )
        val volumeTiers = tierSpecs.mapNotNull { (label, minDrinks, maxDrinks) ->
            val matching = paired
                .filter { (_, actual, _) ->
                    actual >= minDrinks && (maxDrinks == null || actual <= maxDrinks)
                }
                .map { it.third }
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
                    sleepHoursDeltaVsDry = deltaIfDrinking(isDrinkingTier, tierSummary.avgSleepHours, drySummary.avgSleepHours),
                    sleepingHrDeltaVsDry = deltaIfDrinking(isDrinkingTier, tierSummary.avgSleepingHrBpm, drySummary.avgSleepingHrBpm),
                    hrvDeltaVsDry = deltaIfDrinking(isDrinkingTier, tierSummary.avgHrvMs, drySummary.avgHrvMs),
                    remPctDeltaVsDry = deltaIfDrinking(isDrinkingTier, tierSummary.avgRemSleepPct, drySummary.avgRemSleepPct),
                    deepPctDeltaVsDry = deltaIfDrinking(isDrinkingTier, tierSummary.avgDeepSleepPct, drySummary.avgDeepSleepPct),
                    restingHrDeltaVsDry = deltaIfDrinking(isDrinkingTier, tierSummary.avgRestingHrBpm, drySummary.avgRestingHrBpm),
                )
            }
        }

        val consecutiveStats = calculateConsecutiveStats(
            paired = paired,
            allActualByDate = allActualByLocalDate,
            dryBaseline = drySummary,
        )

        return RecoverySummaryStats(
            totalRecoveryNights = scopedRecoveryByDate.size,
            dryNights = drySummary,
            drinkingNights = summarizeCohort(drinkingRecoveries),
            volumeTiers = volumeTiers,
            consecutiveStats = consecutiveStats,
        )
    }

    private fun calculateConsecutiveStats(
        paired: List<Triple<LocalDate, Int, OvernightRecoveryEntity>>,
        allActualByDate: Map<LocalDate, Int>,
        dryBaseline: RecoveryCohortSummary,
    ): ConsecutiveRecoveryStats {
        val drinkingByStreak = mutableMapOf<Int, MutableList<OvernightRecoveryEntity>>()
        val dryByRecoveryDay = mutableMapOf<Int, MutableList<OvernightRecoveryEntity>>()

        for ((date, actual, recovery) in paired) {
            if (actual > 0) {
                val streak = countConsecutiveDrinkingDaysEndingAt(date, allActualByDate)
                val bucketKey = streak.coerceAtMost(3)
                drinkingByStreak.getOrPut(bucketKey) { mutableListOf() }.add(recovery)
            } else {
                val recoveryDay = classifyDryRecoveryDay(date, allActualByDate)
                if (recoveryDay != null) {
                    val bucketKey = recoveryDay.coerceAtMost(3)
                    dryByRecoveryDay.getOrPut(bucketKey) { mutableListOf() }.add(recovery)
                }
            }
        }

        val drinkingSpecs = listOf(
            1 to "1st night",
            2 to "2nd in a row",
            3 to "3+ in a row",
        )
        val drinkingBuckets = drinkingSpecs.mapNotNull { (key, label) ->
            val list = drinkingByStreak[key].orEmpty()
            if (list.isEmpty()) return@mapNotNull null
            val summary = summarizeCohort(list)
            RecoveryStreakBucket(
                label = label,
                summary = summary,
                sleepHoursDeltaVsDry = diffOrNull(summary.avgSleepHours, dryBaseline.avgSleepHours),
                sleepingHrDeltaVsDry = diffOrNull(summary.avgSleepingHrBpm, dryBaseline.avgSleepingHrBpm),
                hrvDeltaVsDry = diffOrNull(summary.avgHrvMs, dryBaseline.avgHrvMs),
                remPctDeltaVsDry = diffOrNull(summary.avgRemSleepPct, dryBaseline.avgRemSleepPct),
            )
        }

        val drySpecs = listOf(
            1 to "Day 1 Dry",
            2 to "Day 2 Dry",
            3 to "Day 3+ Dry",
        )
        val dryBuckets = drySpecs.mapNotNull { (key, label) ->
            val list = dryByRecoveryDay[key].orEmpty()
            if (list.isEmpty()) return@mapNotNull null
            val summary = summarizeCohort(list)
            RecoveryStreakBucket(
                label = label,
                summary = summary,
                sleepHoursDeltaVsDry = diffOrNull(summary.avgSleepHours, dryBaseline.avgSleepHours),
                sleepingHrDeltaVsDry = diffOrNull(summary.avgSleepingHrBpm, dryBaseline.avgSleepingHrBpm),
                hrvDeltaVsDry = diffOrNull(summary.avgHrvMs, dryBaseline.avgHrvMs),
                remPctDeltaVsDry = diffOrNull(summary.avgRemSleepPct, dryBaseline.avgRemSleepPct),
            )
        }

        return ConsecutiveRecoveryStats(
            consecutiveDrinkingBuckets = drinkingBuckets,
            dryBounceBackBuckets = dryBuckets,
        )
    }

    internal fun countConsecutiveDrinkingDaysEndingAt(
        date: LocalDate,
        actualByDate: Map<LocalDate, Int>,
    ): Int {
        var count = 0
        var cursor = date
        while ((actualByDate[cursor] ?: 0) > 0) {
            count += 1
            cursor = cursor.minusDays(1)
        }
        return count
    }

    /**
     * For a dry date (`actual == 0`), determines how many consecutive dry days it has been since the
     * previous drinking day:
     * - 1: drank yesterday (`date - 1` > 0)
     * - 2: dry yesterday, drank 2 days ago
     * - 3: 3+ consecutive dry days
     * Returns null if prior day is unlogged (unless part of an unbroken dry run of 3+ days? No, if
     * `date - 1` is unlogged we cannot be sure of bounce-back day number, so return null).
     */
    internal fun classifyDryRecoveryDay(
        date: LocalDate,
        actualByDate: Map<LocalDate, Int>,
    ): Int? {
        val day1 = actualByDate[date.minusDays(1)] ?: return null
        if (day1 > 0) return 1
        // day1 == 0
        val day2 = actualByDate[date.minusDays(2)] ?: return null
        if (day2 > 0) return 2
        // day1 == 0 && day2 == 0
        return 3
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

    fun isElevatedStrainNight(
        recovery: OvernightRecoveryEntity,
        dryBaseline: RecoveryCohortSummary,
    ): Boolean {
        val elevatedHr = recovery.sleepingHrAvgBpm != null &&
            dryBaseline.avgSleepingHrBpm != null &&
            (recovery.sleepingHrAvgBpm - dryBaseline.avgSleepingHrBpm) >= ELEVATED_HR_DELTA_BPM
        return elevatedHr || isHighStrainNight(recovery, dryBaseline)
    }

    fun buildLastNightSummary(
        yesterdayDate: LocalDate,
        yesterdayRecord: DailyRecordEntity?,
        yesterdayRecovery: OvernightRecoveryEntity?,
        dryBaseline: RecoveryCohortSummary,
        recordsByDate: Map<LocalDate, DailyRecordEntity> = emptyMap(),
    ): LastNightRecoverySummary? {
        if (yesterdayRecovery == null) return null

        val hrDelta = diffOrNull(yesterdayRecovery.sleepingHrAvgBpm, dryBaseline.avgSleepingHrBpm)
        val hrvDelta = diffOrNull(yesterdayRecovery.hrvRmssdMs, dryBaseline.avgHrvMs)
        val yesterdayActual = yesterdayRecord?.actualDrinks

        val actualByDate = recordsByDate.entries.mapNotNull { (date, entity) ->
            val actual = entity.actualDrinks ?: return@mapNotNull null
            date to actual
        }.toMap().toMutableMap()
        if (yesterdayActual != null) {
            actualByDate[yesterdayDate] = yesterdayActual
        }

        val consecutiveDrinking = if ((yesterdayActual ?: 0) > 0) {
            countConsecutiveDrinkingDaysEndingAt(yesterdayDate, actualByDate)
        } else {
            0
        }
        val dryRecoveryDay = if (yesterdayActual == 0) {
            classifyDryRecoveryDay(yesterdayDate, actualByDate)
        } else {
            null
        }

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
            remSleepMinutes = yesterdayRecovery.remSleepMinutes,
            deepSleepMinutes = yesterdayRecovery.deepSleepMinutes,
            remSleepPct = computeStagePct(yesterdayRecovery.remSleepMinutes, yesterdayRecovery.sleepDurationMinutes),
            deepSleepPct = computeStagePct(yesterdayRecovery.deepSleepMinutes, yesterdayRecovery.sleepDurationMinutes),
            restingHeartRateBpm = yesterdayRecovery.restingHeartRateBpm,
            consecutiveDrinkingNights = consecutiveDrinking,
            dryRecoveryDayNumber = dryRecoveryDay,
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
            avgRemSleepPct = cohort.avgRemSleepPct,
            avgRestingHrBpm = cohort.avgRestingHrBpm,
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

    fun computeStagePct(stageMinutes: Int?, totalSleepMinutes: Int?): Double? {
        if (stageMinutes == null || totalSleepMinutes == null || totalSleepMinutes <= 0) return null
        return (stageMinutes.toDouble() / totalSleepMinutes.toDouble()) * 100.0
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
            remSleepPct = computeStagePct(recovery?.remSleepMinutes, recovery?.sleepDurationMinutes),
            deepSleepPct = computeStagePct(recovery?.deepSleepMinutes, recovery?.sleepDurationMinutes),
            restingHeartRateBpm = recovery?.restingHeartRateBpm,
        )
    }

    private fun summarizeCohort(recoveries: List<OvernightRecoveryEntity>): RecoveryCohortSummary {
        if (recoveries.isEmpty()) return RecoveryCohortSummary()
        val sleepHours = recoveries.mapNotNull { it.sleepDurationMinutes?.div(60.0) }
        val sleepingHr = recoveries.mapNotNull { it.sleepingHrAvgBpm }
        val hrv = recoveries.mapNotNull { it.hrvRmssdMs }
        val deepMinutes = recoveries.mapNotNull { it.deepSleepMinutes?.toDouble() }
        val remMinutes = recoveries.mapNotNull { it.remSleepMinutes?.toDouble() }
        val deepPct = recoveries.mapNotNull { computeStagePct(it.deepSleepMinutes, it.sleepDurationMinutes) }
        val remPct = recoveries.mapNotNull { computeStagePct(it.remSleepMinutes, it.sleepDurationMinutes) }
        val rhr = recoveries.mapNotNull { it.restingHeartRateBpm?.toDouble() }
        return RecoveryCohortSummary(
            nightsCount = recoveries.size,
            avgSleepHours = sleepHours.takeIf { it.isNotEmpty() }?.average(),
            avgSleepingHrBpm = sleepingHr.takeIf { it.isNotEmpty() }?.average(),
            avgHrvMs = hrv.takeIf { it.isNotEmpty() }?.average(),
            avgDeepSleepMinutes = deepMinutes.takeIf { it.isNotEmpty() }?.average(),
            avgRemSleepMinutes = remMinutes.takeIf { it.isNotEmpty() }?.average(),
            avgDeepSleepPct = deepPct.takeIf { it.isNotEmpty() }?.average(),
            avgRemSleepPct = remPct.takeIf { it.isNotEmpty() }?.average(),
            avgRestingHrBpm = rhr.takeIf { it.isNotEmpty() }?.average(),
        )
    }

    private fun diffOrNull(value: Double?, baseline: Double?): Double? {
        if (value == null || baseline == null) return null
        return value - baseline
    }

    private fun deltaIfDrinking(isDrinkingTier: Boolean, value: Double?, baseline: Double?): Double? {
        return if (isDrinkingTier) diffOrNull(value, baseline) else null
    }
}
