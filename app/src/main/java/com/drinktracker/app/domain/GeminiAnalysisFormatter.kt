package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

enum class GeminiAnalysisRange(
    val shortLabel: String,
    val days: Long?,
    val emptyMessage: String,
) {
    LAST_30_DAYS("30 Days", 30L, "No drink logs in the last 30 days."),
    LAST_90_DAYS("90 Days", 90L, "No drink logs in the last 90 days."),
    ALL_TIME("All Time", null, "No drink logs to analyze yet."),
}

enum class GeminiAnalysisPreset(
    val shortLabel: String,
    val description: String,
) {
    OVERVIEW(
        shortLabel = "Overview",
        description = "Weekly averages, weekday vs. weekend patterns, dry streaks, and trends.",
    ),
    PLAN_COACHING(
        shortLabel = "Plan",
        description = "Compare planned vs. actual drinks and suggest realistic targets.",
    ),
    RECOVERY_IMPACT(
        shortLabel = "Recovery",
        description = "How drinking volume correlates with sleep stages, sleeping HR, RHR, HRV, and respiratory rate.",
    ),
}

data class GeminiAnalysisOptions(
    val range: GeminiAnalysisRange = GeminiAnalysisRange.LAST_90_DAYS,
    val preset: GeminiAnalysisPreset = GeminiAnalysisPreset.OVERVIEW,
    val includeRecoveryMetrics: Boolean = true,
)

data class GeminiAnalysisSummary(
    val isLoaded: Boolean = false,
    val payload: String? = null,
    val loggedDaysCount: Int = 0,
    val recoveryNightsAvailable: Int = 0,
    val recoveryNightsIncluded: Int = 0,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val range: GeminiAnalysisRange = GeminiAnalysisRange.LAST_90_DAYS,
    val effectivePreset: GeminiAnalysisPreset = GeminiAnalysisPreset.OVERVIEW,
)

object GeminiAnalysisFormatter {

    const val RECOVERY_CSV_HEADER =
        "sleepDurationMinutes,deepSleepMinutes,remSleepMinutes,sleepSegments," +
            "sleepingHrAvgBpm,sleepingHrP10Bpm,sleepingHrMinBpm," +
            "restingHeartRateBpm,hrvRmssdMs,respiratoryRateBpm"

    const val OVERVIEW_PROMPT =
        "Analyze my drink log below. Summarize my weekly average standard drinks, " +
            "identify weekday vs. weekend patterns, highlight my longest dry streaks, " +
            "and note any recent trends or outliers."

    const val PLAN_COACHING_PROMPT =
        "Review my drink log below with a focus on plan adherence. " +
            "Compare plannedDrinks vs. actualDrinks by day of week, identify where and when I exceed my plan, " +
            "highlight what works on days I stay on target, and suggest realistic daily and weekly targets."

    const val RECOVERY_IMPACT_PROMPT =
        "Analyze how alcohol intake affects my overnight recovery in the drink log below. " +
            "Compare dry nights (actualDrinks=0) against 1-2, 3-5, 6-9, and 10+ drinking nights across " +
            "sleepDurationMinutes, deepSleepMinutes, remSleepMinutes, sleepSegments, " +
            "sleepingHrAvgBpm, sleepingHrP10Bpm, sleepingHrMinBpm, restingHeartRateBpm, " +
            "hrvRmssdMs, and respiratoryRateBpm. Also look for consecutive drinking night compounding " +
            "and identify any drink-count threshold where sleep stages, HR, or HRV degrade noticeably."

    const val DRY_DAY_CLARIFICATION =
        "Note: Only rows with actualDrinks=0 are logged dry days; omitted dates are unlogged."

    fun prepare(
        records: List<DailyRecordEntity>,
        recoveryByDate: Map<String, OvernightRecoveryEntity> = emptyMap(),
        options: GeminiAnalysisOptions = GeminiAnalysisOptions(),
        today: LocalDate = LocalDate.now(),
    ): GeminiAnalysisSummary {
        val startDate = options.range.days?.let { today.minusDays(it - 1) }

        val filteredRecords = records
            .mapNotNull { record ->
                if (record.actualDrinks == null) return@mapNotNull null
                val parsedDate = runCatching { LocalDate.parse(record.date) }.getOrNull()
                    ?: return@mapNotNull null
                if (parsedDate.isAfter(today)) return@mapNotNull null
                if (startDate != null && parsedDate.isBefore(startDate)) return@mapNotNull null
                parsedDate to record
            }
            .sortedBy { (date, _) -> date }

        val recoveryNightsAvailable = filteredRecords.count { (_, record) ->
            recoveryByDate[record.date]?.hasAnyAnalysisMetric() == true
        }
        val shouldIncludeRecovery = options.includeRecoveryMetrics && recoveryNightsAvailable > 0
        val effectivePreset = if (
            options.preset == GeminiAnalysisPreset.RECOVERY_IMPACT && !shouldIncludeRecovery
        ) {
            GeminiAnalysisPreset.OVERVIEW
        } else {
            options.preset
        }

        if (filteredRecords.isEmpty()) {
            return GeminiAnalysisSummary(
                isLoaded = true,
                payload = null,
                loggedDaysCount = 0,
                recoveryNightsAvailable = 0,
                recoveryNightsIncluded = 0,
                startDate = null,
                endDate = null,
                range = options.range,
                effectivePreset = effectivePreset,
            )
        }

        val hasPlannedDrinks = filteredRecords.any { (_, record) -> record.plannedDrinks != null }
        val prompt = buildPrompt(
            preset = effectivePreset,
            hasPlannedDrinks = hasPlannedDrinks,
            includeRecovery = shouldIncludeRecovery,
        )

        val sb = StringBuilder(prompt)
        sb.append("date,dayOfWeek,plannedDrinks,actualDrinks")
        if (shouldIncludeRecovery) {
            sb.append(',').append(RECOVERY_CSV_HEADER)
        }

        for ((parsedDate, record) in filteredRecords) {
            sb.append('\n')
            val dayOfWeek = parsedDate.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)
            val planned = record.plannedDrinks?.toString().orEmpty()
            val actual = record.actualDrinks?.toString().orEmpty()
            sb.append(record.date)
                .append(',')
                .append(dayOfWeek)
                .append(',')
                .append(planned)
                .append(',')
                .append(actual)

            if (shouldIncludeRecovery) {
                val recovery = recoveryByDate[record.date]
                sb.append(',')
                    .append(recovery?.sleepDurationMinutes?.toString().orEmpty())
                    .append(',')
                    .append(recovery?.deepSleepMinutes?.toString().orEmpty())
                    .append(',')
                    .append(recovery?.remSleepMinutes?.toString().orEmpty())
                    .append(',')
                    .append(recovery?.sleepSegments?.toString().orEmpty())
                    .append(',')
                    .append(recovery?.sleepingHrAvgBpm?.let { formatOneDecimal(it) }.orEmpty())
                    .append(',')
                    .append(recovery?.sleepingHrP10Bpm?.let { formatOneDecimal(it) }.orEmpty())
                    .append(',')
                    .append(recovery?.sleepingHrMinBpm?.toString().orEmpty())
                    .append(',')
                    .append(recovery?.restingHeartRateBpm?.toString().orEmpty())
                    .append(',')
                    .append(recovery?.hrvRmssdMs?.let { formatOneDecimal(it) }.orEmpty())
                    .append(',')
                    .append(recovery?.respiratoryRateBpm?.let { formatOneDecimal(it) }.orEmpty())
            }
        }

        return GeminiAnalysisSummary(
            isLoaded = true,
            payload = sb.toString(),
            loggedDaysCount = filteredRecords.size,
            recoveryNightsAvailable = recoveryNightsAvailable,
            recoveryNightsIncluded = if (shouldIncludeRecovery) recoveryNightsAvailable else 0,
            startDate = filteredRecords.first().first,
            endDate = filteredRecords.last().first,
            range = options.range,
            effectivePreset = effectivePreset,
        )
    }

    fun format(
        records: List<DailyRecordEntity>,
        recoveryByDate: Map<String, OvernightRecoveryEntity> = emptyMap(),
        range: GeminiAnalysisRange = GeminiAnalysisRange.LAST_90_DAYS,
        today: LocalDate = LocalDate.now(),
        preset: GeminiAnalysisPreset = GeminiAnalysisPreset.OVERVIEW,
        includeRecoveryMetrics: Boolean = true,
    ): String? {
        return prepare(
            records = records,
            recoveryByDate = recoveryByDate,
            options = GeminiAnalysisOptions(
                range = range,
                preset = preset,
                includeRecoveryMetrics = includeRecoveryMetrics,
            ),
            today = today,
        ).payload
    }

    private fun buildPrompt(
        preset: GeminiAnalysisPreset,
        hasPlannedDrinks: Boolean,
        includeRecovery: Boolean,
    ): String = buildString {
        when (preset) {
            GeminiAnalysisPreset.OVERVIEW -> {
                append(OVERVIEW_PROMPT)
                append('\n')
                append(DRY_DAY_CLARIFICATION)
                if (hasPlannedDrinks) {
                    append(" Where plannedDrinks is present, also compare actual vs. planned drinks.")
                }
                if (includeRecovery) {
                    append(
                        "\nAlso note how drinking volume correlates with sleepDurationMinutes, deepSleepMinutes, " +
                            "remSleepMinutes, sleepSegments, sleepingHrAvgBpm, sleepingHrP10Bpm, sleepingHrMinBpm, " +
                            "restingHeartRateBpm, hrvRmssdMs, and respiratoryRateBpm.",
                    )
                }
            }
            GeminiAnalysisPreset.PLAN_COACHING -> {
                append(PLAN_COACHING_PROMPT)
                append('\n')
                append(DRY_DAY_CLARIFICATION)
                if (includeRecovery) {
                    append("\nAlso note any sleep stage, HR, or HRV patterns tied to staying on vs. going over plan.")
                }
            }
            GeminiAnalysisPreset.RECOVERY_IMPACT -> {
                append(RECOVERY_IMPACT_PROMPT)
                append('\n')
                append(DRY_DAY_CLARIFICATION)
            }
        }
        append("\n\n")
    }

    private fun OvernightRecoveryEntity.hasAnyAnalysisMetric(): Boolean {
        return sleepDurationMinutes != null ||
            deepSleepMinutes != null ||
            remSleepMinutes != null ||
            sleepSegments != null ||
            sleepingHrAvgBpm != null ||
            sleepingHrP10Bpm != null ||
            sleepingHrMinBpm != null ||
            restingHeartRateBpm != null ||
            hrvRmssdMs != null ||
            respiratoryRateBpm != null
    }

    private fun formatOneDecimal(value: Double): String {
        return String.format(Locale.US, "%.1f", value)
    }
}
