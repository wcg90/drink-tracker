package com.drinktracker.app.data.healthconnect

import com.drinktracker.app.data.local.OvernightRecoveryEntity
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class SleepStageInput(
    val startTime: Instant,
    val endTime: Instant,
    val type: Int,
)

data class SleepSessionInput(
    val startTime: Instant,
    val startOffset: ZoneOffset,
    val endTime: Instant,
    val endOffset: ZoneOffset,
    val sourcePackage: String,
    val stages: List<SleepStageInput> = emptyList(),
)

data class HeartRateSampleInput(
    val time: Instant,
    val bpm: Long,
    val sourcePackage: String,
)

data class InstantMetricInput(
    val time: Instant,
    val offset: ZoneOffset,
    val value: Double,
    val sourcePackage: String,
)

object HealthConnectRecoveryAggregator {
    const val PREFERRED_SOURCE_PACKAGE = "com.fitbit.FitbitMobile"
    const val OVERNIGHT_END_CUTOFF_HOUR = 15

    const val STAGE_TYPE_OTHER = 0
    const val STAGE_TYPE_SLEEPING = 2
    const val STAGE_TYPE_SLEEPING_LIGHT = 4
    const val STAGE_TYPE_SLEEPING_DEEP = 5
    const val STAGE_TYPE_SLEEPING_REM = 6

    private val ASLEEP_STAGE_TYPES = setOf(
        STAGE_TYPE_SLEEPING,
        STAGE_TYPE_SLEEPING_LIGHT,
        STAGE_TYPE_SLEEPING_DEEP,
        STAGE_TYPE_SLEEPING_REM,
    )

    fun isOvernightSessionForDrinkDate(
        session: SleepSessionInput,
        drinkDate: LocalDate,
    ): Boolean {
        val localEnd = session.endTime.atOffset(session.endOffset)
        return localEnd.hour < OVERNIGHT_END_CUTOFF_HOUR &&
            localEnd.toLocalDate().minusDays(1) == drinkDate
    }

    fun selectSleepSourceSessions(sessions: List<SleepSessionInput>): List<SleepSessionInput> {
        if (sessions.isEmpty()) return emptyList()
        val fitbitSessions = sessions.filter { it.sourcePackage == PREFERRED_SOURCE_PACKAGE }
        if (fitbitSessions.isNotEmpty()) {
            return fitbitSessions
        }
        val bestPackage = sessions
            .groupBy { it.sourcePackage }
            .maxByOrNull { (_, group) ->
                group.sumOf { Duration.between(it.startTime, it.endTime).toMillis().coerceAtLeast(0L) }
            }
            ?.key
            ?: return emptyList()
        return sessions.filter { it.sourcePackage == bestPackage }
    }

    fun aggregateForDate(
        drinkDate: LocalDate,
        sleepSessions: List<SleepSessionInput>,
        hrSamples: List<HeartRateSampleInput>,
        rhrRecords: List<InstantMetricInput>,
        hrvRecords: List<InstantMetricInput>,
        respRecords: List<InstantMetricInput>,
        syncedAt: Long,
    ): OvernightRecoveryEntity? {
        val matchingSleep = sleepSessions.filter { isOvernightSessionForDrinkDate(it, drinkDate) }
        val selectedSleep = selectSleepSourceSessions(matchingSleep)
        val selectedSleepPackage = selectedSleep.firstOrNull()?.sourcePackage

        var sleepDurationMinutes: Int? = null
        var deepSleepMinutes: Int? = null
        var remSleepMinutes: Int? = null
        var sleepSegments: Int? = null

        if (selectedSleep.isNotEmpty()) {
            sleepSegments = selectedSleep.size
            var asleepMs = 0L
            var deepMs = 0L
            var remMs = 0L
            var hasAnyStages = false

            for (session in selectedSleep) {
                if (session.stages.isNotEmpty()) {
                    hasAnyStages = true
                    for (stage in session.stages) {
                        val durMs = Duration.between(stage.startTime, stage.endTime).toMillis().coerceAtLeast(0L)
                        if (stage.type in ASLEEP_STAGE_TYPES) {
                            asleepMs += durMs
                        }
                        if (stage.type == STAGE_TYPE_SLEEPING_DEEP) {
                            deepMs += durMs
                        }
                        if (stage.type == STAGE_TYPE_SLEEPING_REM) {
                            remMs += durMs
                        }
                    }
                } else {
                    asleepMs += Duration.between(session.startTime, session.endTime).toMillis().coerceAtLeast(0L)
                }
            }

            sleepDurationMinutes = (asleepMs / 60_000.0).roundToInt()
            if (hasAnyStages) {
                deepSleepMinutes = (deepMs / 60_000.0).roundToInt()
                remSleepMinutes = (remMs / 60_000.0).roundToInt()
            }
        }

        val sleepingHrValues = if (selectedSleep.isNotEmpty()) {
            val inSession = hrSamples.filter { sample ->
                selectedSleep.any { seg ->
                    !sample.time.isBefore(seg.startTime) && !sample.time.isAfter(seg.endTime)
                }
            }
            val sourceMatched = selectedSleepPackage?.let { pkg ->
                inSession.filter { it.sourcePackage == pkg }
            }.orEmpty()
            val effective = sourceMatched.ifEmpty { inSession }
            effective.map { it.bpm.toDouble() }.sorted()
        } else {
            emptyList()
        }

        val sleepingHrAvgBpm = if (sleepingHrValues.isNotEmpty()) {
            round2(sleepingHrValues.average())
        } else {
            null
        }
        val sleepingHrP10Bpm = percentile(sleepingHrValues, 0.10)?.let(::round2)
        val sleepingHrMinBpm = sleepingHrValues.firstOrNull()?.roundToInt()

        val morningDate = drinkDate.plusDays(1)
        val rhrVal = selectMorningInstantMetric(rhrRecords, morningDate, selectedSleepPackage)
        val hrvVal = selectMorningInstantMetric(hrvRecords, morningDate, selectedSleepPackage)
        val respVal = selectMorningInstantMetric(respRecords, morningDate, selectedSleepPackage)

        if (sleepDurationMinutes == null &&
            sleepingHrAvgBpm == null &&
            rhrVal == null &&
            hrvVal == null &&
            respVal == null
        ) {
            return null
        }

        val effectiveSource = selectedSleepPackage
            ?: rhrRecords.firstOrNull { isMorningDate(it, morningDate) && it.sourcePackage == PREFERRED_SOURCE_PACKAGE }?.sourcePackage
            ?: hrvRecords.firstOrNull { isMorningDate(it, morningDate) && it.sourcePackage == PREFERRED_SOURCE_PACKAGE }?.sourcePackage
            ?: rhrRecords.firstOrNull { isMorningDate(it, morningDate) }?.sourcePackage
            ?: hrvRecords.firstOrNull { isMorningDate(it, morningDate) }?.sourcePackage

        return OvernightRecoveryEntity(
            date = drinkDate.toString(),
            sleepDurationMinutes = sleepDurationMinutes,
            deepSleepMinutes = deepSleepMinutes,
            remSleepMinutes = remSleepMinutes,
            sleepSegments = sleepSegments,
            sleepingHrAvgBpm = sleepingHrAvgBpm,
            sleepingHrP10Bpm = sleepingHrP10Bpm,
            sleepingHrMinBpm = sleepingHrMinBpm,
            restingHeartRateBpm = rhrVal?.roundToInt(),
            hrvRmssdMs = hrvVal?.let(::round2),
            respiratoryRateBpm = respVal?.let(::round2),
            sourcePackage = effectiveSource,
            syncedAt = syncedAt,
        )
    }

    private fun isMorningDate(record: InstantMetricInput, morningDate: LocalDate): Boolean {
        return record.time.atOffset(record.offset).toLocalDate() == morningDate
    }

    private fun selectMorningInstantMetric(
        records: List<InstantMetricInput>,
        morningDate: LocalDate,
        preferredSource: String?,
    ): Double? {
        val sameDay = records.filter { isMorningDate(it, morningDate) }
        if (sameDay.isEmpty()) return null

        val morningWindow = sameDay.filter {
            it.time.atOffset(it.offset).hour < OVERNIGHT_END_CUTOFF_HOUR
        }
        val candidates = morningWindow.ifEmpty { sameDay }

        val fromSelected = preferredSource?.let { pkg ->
            candidates.filter { it.sourcePackage == pkg }
        }.orEmpty()
        val fromFitbit = candidates.filter { it.sourcePackage == PREFERRED_SOURCE_PACKAGE }
        val chosenPool = when {
            fromSelected.isNotEmpty() -> fromSelected
            fromFitbit.isNotEmpty() -> fromFitbit
            else -> candidates
        }
        return chosenPool.maxByOrNull { it.time }?.value
    }

    internal fun percentile(sortedValues: List<Double>, p: Double): Double? {
        if (sortedValues.isEmpty()) return null
        if (sortedValues.size == 1) return sortedValues[0]
        val idx = (sortedValues.size - 1) * p
        val lo = floor(idx).toInt()
        val hi = ceil(idx).toInt()
        if (lo == hi) return sortedValues[lo]
        val frac = idx - lo
        return sortedValues[lo] * (1.0 - frac) + sortedValues[hi] * frac
    }

    private fun round2(value: Double): Double {
        return (value * 100.0).roundToInt() / 100.0
    }
}
