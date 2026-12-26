package com.drinktracker.app.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

object RecoveryReportFormatter {

    private val rangeStartFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val rangeEndFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun formatThirtyDaySummary(
        timeline: List<RecoveryTimelinePoint>,
        stats: RecoverySummaryStats,
        historyStats: HistoryStats,
        today: LocalDate,
    ): String {
        return formatSummary(
            timeline = timeline,
            stats = stats,
            historyStats = historyStats,
            today = today,
            windowLabel = "30-Day",
        )
    }

    fun formatSummary(
        timeline: List<RecoveryTimelinePoint>,
        stats: RecoverySummaryStats,
        historyStats: HistoryStats,
        today: LocalDate,
        windowLabel: String = "30-Day",
    ): String {
        val startDate = timeline.firstOrNull()?.date ?: today.minusDays(29)
        val endDate = timeline.lastOrNull()?.date ?: today
        val loggedPoints = timeline.filter { it.actualDrinks != null }
        val totalDrinks = loggedPoints.sumOf { it.actualDrinks ?: 0 }
        val dryDays = loggedPoints.count { it.actualDrinks == 0 }
        val drinkingDays = loggedPoints.count { (it.actualDrinks ?: 0) > 0 }
        val blowoutNights = loggedPoints.count { (it.actualDrinks ?: 0) >= 10 }
        val dryPctText = if (loggedPoints.isNotEmpty()) {
            val pct = ((dryDays * 100.0) / loggedPoints.size).roundToInt()
            " ($pct%)"
        } else {
            ""
        }

        val sb = StringBuilder()
        sb.appendLine(
            "Drink Tracker · $windowLabel Recovery Summary (${startDate.format(rangeStartFormatter)} – ${endDate.format(rangeEndFormatter)})",
        )
        sb.appendLine()
        sb.appendLine("Drinking (${windowLabel.lowercase(Locale.US)} window):")
        sb.appendLine("- Total drinks: $totalDrinks across ${loggedPoints.size} logged days")
        sb.appendLine("- Dry days: $dryDays$dryPctText | Drinking days: $drinkingDays | 10+ drink nights: $blowoutNights")
        sb.appendLine("- Dry streak: ${historyStats.currentDryStreak}d current (best ${historyStats.longestDryStreak}d)")

        if (stats.totalRecoveryNights > 0) {
            sb.appendLine()
            sb.appendLine("Overnight Recovery (${stats.totalRecoveryNights} synced nights):")
            sb.appendLine("- Dry nights (${stats.dryNights.nightsCount}): ${formatCohort(stats.dryNights)}")
            val drinkLine = buildString {
                append("- Drinking nights (${stats.drinkingNights.nightsCount}): ${formatCohort(stats.drinkingNights)}")
                val hrDelta = deltaText(stats.drinkingNights.avgSleepingHrBpm, stats.dryNights.avgSleepingHrBpm, " bpm HR")
                val hrvDelta = deltaText(stats.drinkingNights.avgHrvMs, stats.dryNights.avgHrvMs, " ms HRV")
                val remDelta = deltaText(stats.drinkingNights.avgRemSleepPct, stats.dryNights.avgRemSleepPct, "% REM")
                val deltas = listOfNotNull(hrDelta, hrvDelta, remDelta)
                if (deltas.isNotEmpty()) {
                    append(" [${deltas.joinToString(", ")} vs dry]")
                }
            }
            sb.appendLine(drinkLine)

            if (stats.volumeTiers.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("By Drink Volume:")
                stats.volumeTiers.forEach { tier ->
                    sb.appendLine("- ${tier.label} (${tier.summary.nightsCount}): ${formatCohort(tier.summary)}")
                }
            }

            if (stats.consecutiveStats.consecutiveDrinkingBuckets.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("Consecutive Drinking Nights:")
                stats.consecutiveStats.consecutiveDrinkingBuckets.forEach { bucket ->
                    sb.appendLine("- ${bucket.label} (${bucket.summary.nightsCount}): ${formatCohort(bucket.summary)}")
                }
            }
        }

        return sb.toString().trimEnd()
    }

    private fun formatCohort(cohort: RecoveryCohortSummary): String {
        val parts = buildList {
            cohort.avgSleepHours?.let { add(String.format(Locale.US, "%.1fh sleep", it)) }
            cohort.avgRemSleepPct?.let { add("${it.roundToInt()}% REM") }
            cohort.avgDeepSleepPct?.let { add("${it.roundToInt()}% deep") }
            cohort.avgSleepingHrBpm?.let { add("${it.roundToInt()} bpm HR") }
            cohort.avgRestingHrBpm?.let { add("${it.roundToInt()} bpm RHR") }
            cohort.avgHrvMs?.let { add("${it.roundToInt()} ms HRV") }
        }
        return parts.joinToString(" · ").ifEmpty { "—" }
    }

    private fun deltaText(value: Double?, baseline: Double?, suffix: String): String? {
        if (value == null || baseline == null) return null
        val diff = (value - baseline).roundToInt()
        val prefix = if (diff >= 0) "+" else ""
        return "$prefix$diff$suffix"
    }
}
