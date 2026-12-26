package com.drinktracker.app.ui.history

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drinktracker.app.domain.ConsecutiveRecoveryStats
import com.drinktracker.app.domain.HistoryTimeframe
import com.drinktracker.app.domain.RecoveryChartMetric
import com.drinktracker.app.domain.RecoveryCohortSummary
import com.drinktracker.app.domain.RecoveryStreakBucket
import com.drinktracker.app.domain.RecoverySummaryStats
import com.drinktracker.app.domain.RecoveryTimelinePoint
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val chartDateLabelFormatter = DateTimeFormatter.ofPattern("M/d", Locale.getDefault())
private val chartInspectDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

@Composable
internal fun HistoryRecoveryTab(
    state: HistoryUiState,
    onSwitchToAllTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.recoveryStats.totalRecoveryNights == 0) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.totalAllTimeRecoveryNights > 0) {
                    Text(
                        text = "No recovery nights in this window",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Switch to All Time to see your ${state.totalAllTimeRecoveryNights} synced recovery nights.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onSwitchToAllTime) {
                        Text("Show All Time")
                    }
                } else {
                    Text(
                        text = "No recovery data yet",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Enable Import Overnight Recovery in Settings to correlate sleep stages, HR, RHR, and HRV with your drinking logs.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "history_recovery_summary") {
            OvernightRecoverySummaryCard(recoveryStats = state.recoveryStats)
        }

        val consecutive = state.recoveryStats.consecutiveStats
        if (consecutive.consecutiveDrinkingBuckets.isNotEmpty() ||
            consecutive.dryBounceBackBuckets.isNotEmpty()
        ) {
            item(key = "history_consecutive_strain") {
                ConsecutiveStrainCard(consecutiveStats = consecutive)
            }
        }

        item(key = "history_recovery_charts") {
            RecoveryTrendCard(
                timelinePoints = state.timelinePoints,
                dryBaseline = state.recoveryStats.dryNights,
                timeframe = state.timeframe,
                shareableReportText = state.shareableReportText,
            )
        }
    }
}

@Composable
private fun OvernightRecoverySummaryCard(
    recoveryStats: RecoverySummaryStats,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Overnight Recovery",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${recoveryStats.totalRecoveryNights} nights synced",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RecoveryCohortColumn(
                    title = "Dry Nights",
                    cohort = recoveryStats.dryNights,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                RecoveryCohortColumn(
                    title = "Drinking Nights",
                    cohort = recoveryStats.drinkingNights,
                    accentColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
            }

            if (recoveryStats.volumeTiers.isNotEmpty()) {
                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "By Drink Volume",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (recoveryStats.dryNights.nightsCount > 0) {
                        Text(
                            text = "Deltas vs. dry",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val headerLabelStyle = MaterialTheme.typography.labelSmall
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Spacer(modifier = Modifier.weight(1.25f))
                    Text(
                        text = "Sleep",
                        style = headerLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Sleep HR",
                        style = headerLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "HRV",
                        style = headerLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }

                val countStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    recoveryStats.volumeTiers.forEach { tier ->
                        val summary = tier.summary
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1.25f)) {
                                    Text(
                                        text = tier.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "${summary.nightsCount} ${if (summary.nightsCount == 1) "night" else "nights"}",
                                        style = countStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }

                                TierMetricCell(
                                    value = summary.avgSleepHours?.let {
                                        String.format(Locale.getDefault(), "%.1fh", it)
                                    } ?: "—",
                                    deltaText = tier.sleepHoursDeltaVsDry?.let(::formatSleepDelta),
                                    deltaColor = when {
                                        tier.sleepHoursDeltaVsDry == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                        tier.sleepHoursDeltaVsDry <= -0.5 -> MaterialTheme.colorScheme.error
                                        tier.sleepHoursDeltaVsDry >= 0.5 -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.weight(1f),
                                )

                                TierMetricCell(
                                    value = summary.avgSleepingHrBpm?.let { "${it.roundToInt()} bpm" } ?: "—",
                                    deltaText = tier.sleepingHrDeltaVsDry?.let(::formatIntDelta),
                                    deltaColor = when {
                                        tier.sleepingHrDeltaVsDry == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                        tier.sleepingHrDeltaVsDry >= 3.0 -> MaterialTheme.colorScheme.error
                                        tier.sleepingHrDeltaVsDry <= -3.0 -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.weight(1f),
                                )

                                TierMetricCell(
                                    value = summary.avgHrvMs?.let { "${it.roundToInt()} ms" } ?: "—",
                                    deltaText = tier.hrvDeltaVsDry?.let(::formatIntDelta),
                                    deltaColor = when {
                                        tier.hrvDeltaVsDry == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                        tier.hrvDeltaVsDry <= -3.0 -> MaterialTheme.colorScheme.error
                                        tier.hrvDeltaVsDry >= 3.0 -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            val subParts = buildList {
                                summary.avgRemSleepPct?.let { pct ->
                                    val delta = tier.remPctDeltaVsDry?.let { " (${formatIntDelta(it)}%)" }.orEmpty()
                                    add("REM ${pct.roundToInt()}%$delta")
                                }
                                summary.avgDeepSleepPct?.let { pct ->
                                    add("Deep ${pct.roundToInt()}%")
                                }
                                summary.avgRestingHrBpm?.let { rhr ->
                                    val delta = tier.restingHrDeltaVsDry?.let { " (${formatIntDelta(it)})" }.orEmpty()
                                    add("RHR ${rhr.roundToInt()}$delta")
                                }
                            }
                            if (subParts.isNotEmpty()) {
                                Text(
                                    text = subParts.joinToString(" · "),
                                    style = countStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsecutiveStrainCard(
    consecutiveStats: ConsecutiveRecoveryStats,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Consecutive & Bounce-Back",
                style = MaterialTheme.typography.titleMedium,
            )

            if (consecutiveStats.consecutiveDrinkingBuckets.isNotEmpty()) {
                Text(
                    text = "Consecutive Drinking Nights",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                StreakBucketList(buckets = consecutiveStats.consecutiveDrinkingBuckets)
            }

            if (consecutiveStats.consecutiveDrinkingBuckets.isNotEmpty() &&
                consecutiveStats.dryBounceBackBuckets.isNotEmpty()
            ) {
                HorizontalDivider()
            }

            if (consecutiveStats.dryBounceBackBuckets.isNotEmpty()) {
                Text(
                    text = "Dry Recovery Bounce-Back",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                StreakBucketList(buckets = consecutiveStats.dryBounceBackBuckets)
            }
        }
    }
}

@Composable
private fun StreakBucketList(buckets: List<RecoveryStreakBucket>) {
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Spacer(modifier = Modifier.weight(1.25f))
            Text(
                text = "Sleep",
                style = labelStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Sleep HR",
                style = labelStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "HRV",
                style = labelStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }

        buckets.forEach { bucket ->
            val summary = bucket.summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1.25f)) {
                    Text(
                        text = bucket.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = "${summary.nightsCount} ${if (summary.nightsCount == 1) "night" else "nights"}",
                        style = labelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                TierMetricCell(
                    value = summary.avgSleepHours?.let {
                        String.format(Locale.getDefault(), "%.1fh", it)
                    } ?: "—",
                    deltaText = bucket.sleepHoursDeltaVsDry?.let(::formatSleepDelta),
                    deltaColor = when {
                        bucket.sleepHoursDeltaVsDry == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        bucket.sleepHoursDeltaVsDry <= -0.5 -> MaterialTheme.colorScheme.error
                        bucket.sleepHoursDeltaVsDry >= 0.5 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )

                TierMetricCell(
                    value = summary.avgSleepingHrBpm?.let { "${it.roundToInt()} bpm" } ?: "—",
                    deltaText = bucket.sleepingHrDeltaVsDry?.let(::formatIntDelta),
                    deltaColor = when {
                        bucket.sleepingHrDeltaVsDry == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        bucket.sleepingHrDeltaVsDry >= 3.0 -> MaterialTheme.colorScheme.error
                        bucket.sleepingHrDeltaVsDry <= -3.0 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )

                TierMetricCell(
                    value = summary.avgHrvMs?.let { "${it.roundToInt()} ms" } ?: "—",
                    deltaText = bucket.hrvDeltaVsDry?.let(::formatIntDelta),
                    deltaColor = when {
                        bucket.hrvDeltaVsDry == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        bucket.hrvDeltaVsDry <= -3.0 -> MaterialTheme.colorScheme.error
                        bucket.hrvDeltaVsDry >= 3.0 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun RecoveryTrendCard(
    timelinePoints: List<RecoveryTimelinePoint>,
    dryBaseline: RecoveryCohortSummary,
    timeframe: HistoryTimeframe,
    shareableReportText: String,
) {
    val context = LocalContext.current
    var selectedMetric by rememberSaveable { mutableStateOf(RecoveryChartMetric.SLEEP_HR) }
    val baselineValue = when (selectedMetric) {
        RecoveryChartMetric.SLEEP_HR -> dryBaseline.avgSleepingHrBpm
        RecoveryChartMetric.HRV -> dryBaseline.avgHrvMs
        RecoveryChartMetric.SLEEP_HOURS -> dryBaseline.avgSleepHours
        RecoveryChartMetric.REM_PCT -> dryBaseline.avgRemSleepPct
        RecoveryChartMetric.DEEP_PCT -> dryBaseline.avgDeepSleepPct
        RecoveryChartMetric.RHR -> dryBaseline.avgRestingHrBpm
    }
    val timeframeLabel = when (timeframe) {
        HistoryTimeframe.DAYS_30 -> "Last 30 Days"
        HistoryTimeframe.DAYS_90 -> "Last 90 Days"
        HistoryTimeframe.ALL_TIME -> "Last ${timelinePoints.size} Days"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recovery Trend",
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Drink Tracker Recovery Summary")
                            putExtra(Intent.EXTRA_TEXT, shareableReportText)
                        }
                        context.startActivity(
                            Intent.createChooser(sendIntent, "Share Recovery Summary"),
                        )
                    },
                ) {
                    Text("Share Report")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RecoveryChartMetric.entries.forEach { metric ->
                    FilterChip(
                        selected = selectedMetric == metric,
                        onClick = { selectedMetric = metric },
                        label = { Text(text = metric.label, maxLines = 1) },
                    )
                }
            }

            RecoveryTimelineChart(
                points = timelinePoints,
                selectedMetric = selectedMetric,
                dryBaselineValue = baselineValue,
                timeframeLabel = timeframeLabel,
            )
        }
    }
}

@Composable
private fun RecoveryTimelineChart(
    points: List<RecoveryTimelinePoint>,
    selectedMetric: RecoveryChartMetric,
    dryBaselineValue: Double?,
    timeframeLabel: String,
) {
    val metricValues = points.mapNotNull { it.metricValue(selectedMetric) }
    Text(
        text = "$timeframeLabel · Bars = drinks, line = ${selectedMetric.label}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (metricValues.isEmpty()) {
        Text(
            text = "No ${selectedMetric.label} readings synced in this window.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val allY = buildList {
        addAll(metricValues)
        dryBaselineValue?.let { add(it) }
    }
    val rawMin = allY.minOrNull() ?: 0.0
    val rawMax = allY.maxOrNull() ?: 1.0
    val pad = ((rawMax - rawMin) * 0.12).coerceAtLeast(
        if (selectedMetric == RecoveryChartMetric.SLEEP_HOURS) 0.5 else 2.0,
    )
    val yMin = (rawMin - pad).coerceAtLeast(0.0)
    val yMax = rawMax + pad
    val yRange = (yMax - yMin).coerceAtLeast(1e-3)

    val axisStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val baselineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val crosshairColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val drinkNormalBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    val drinkBlowoutBarColor = MaterialTheme.colorScheme.error.copy(alpha = 0.34f)
    val chartHeight = 140.dp

    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val activeIndex = selectedIndex?.takeIf { it in points.indices }
    val hasHighStrain = points.any { it.isHighStrain }

    if (dryBaselineValue != null || hasHighStrain) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            dryBaselineValue?.let { base ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Canvas(modifier = Modifier.size(width = 16.dp, height = 2.dp)) {
                        drawLine(
                            color = baselineColor,
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = size.height,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                        )
                    }
                    Text(
                        text = "Dry avg ${formatMetricWithUnit(base, selectedMetric)}",
                        style = axisStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (hasHighStrain) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(errorColor),
                    )
                    Text(
                        text = "High strain",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    val inspectedPoint = activeIndex?.let { points[it] }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (inspectedPoint != null) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            Color.Transparent
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (inspectedPoint != null) 10.dp else 0.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (inspectedPoint == null) {
                Text(
                    text = "Tap or drag chart to inspect a day",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } else {
                val drinksText = when (val drinks = inspectedPoint.actualDrinks) {
                    null -> "Unlogged"
                    0 -> "Dry"
                    1 -> "1 drink"
                    else -> "$drinks drinks"
                }
                val metricText = inspectedPoint.metricValue(selectedMetric)
                    ?.let { formatMetricWithUnit(it, selectedMetric) }
                    ?: "No ${selectedMetric.label}"
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = inspectedPoint.date.format(chartInspectDateFormatter),
                        style = axisStyle.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = "· $drinksText · $metricText",
                        style = axisStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (inspectedPoint.isHighStrain) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "High strain",
                        style = MaterialTheme.typography.labelSmall,
                        color = errorColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .width(42.dp)
                .height(chartHeight),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = formatAxisValue(yMax, selectedMetric),
                style = axisStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = formatAxisValue(yMin, selectedMetric),
                style = axisStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(chartHeight)
                .pointerInput(points.size) {
                    if (points.isEmpty()) return@pointerInput
                    detectTapGestures { offset ->
                        if (size.width <= 0) return@detectTapGestures
                        val idx = ((offset.x / size.width.toFloat()) * points.size)
                            .toInt()
                            .coerceIn(0, points.lastIndex)
                        selectedIndex = if (selectedIndex == idx) null else idx
                    }
                }
                .pointerInput(points.size) {
                    if (points.isEmpty()) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (size.width <= 0) return@detectHorizontalDragGestures
                            selectedIndex = ((offset.x / size.width.toFloat()) * points.size)
                                .toInt()
                                .coerceIn(0, points.lastIndex)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (size.width <= 0) return@detectHorizontalDragGestures
                            selectedIndex = ((change.position.x / size.width.toFloat()) * points.size)
                                .toInt()
                                .coerceIn(0, points.lastIndex)
                        },
                    )
                },
        ) {
            if (points.isEmpty()) return@Canvas

            val topPadPx = 6.dp.toPx()
            val bottomPadPx = 6.dp.toPx()
            val plotHeight = (size.height - topPadPx - bottomPadPx).coerceAtLeast(1f)
            val slotWidth = size.width / points.size.toFloat()
            val barWidth = (slotWidth * 0.58f).coerceAtLeast(1.5.dp.toPx())
            val maxDrinks = points.mapNotNull { it.actualDrinks }.maxOrNull()?.coerceAtLeast(1) ?: 1
            val maxBarHeight = plotHeight * 0.55f

            fun yForValue(value: Double): Float {
                val ratio = ((value - yMin) / yRange).toFloat().coerceIn(0f, 1f)
                return topPadPx + plotHeight * (1f - ratio)
            }

            points.forEachIndexed { index, pt ->
                val drinks = pt.actualDrinks ?: 0
                if (drinks > 0) {
                    val barHeight = ((drinks.toFloat() / maxDrinks.toFloat()) * maxBarHeight)
                        .coerceAtLeast(3.dp.toPx())
                    val left = (index * slotWidth) + (slotWidth - barWidth) / 2f
                    val isBlowoutOrOver = drinks >= 10 || (pt.plannedDrinks != null && drinks > pt.plannedDrinks)
                    drawRoundRect(
                        color = if (isBlowoutOrOver) drinkBlowoutBarColor else drinkNormalBarColor,
                        topLeft = Offset(left, size.height - bottomPadPx - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
            }

            dryBaselineValue?.let { base ->
                val baseY = yForValue(base)
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, baseY),
                    end = Offset(size.width, baseY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                )
            }

            if (activeIndex != null) {
                val activeX = (activeIndex + 0.5f) * slotWidth
                drawLine(
                    color = crosshairColor,
                    start = Offset(activeX, topPadPx),
                    end = Offset(activeX, size.height - bottomPadPx),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            var prevOffset: Offset? = null
            val lineStroke = 2.dp.toPx()
            val dotRadius = if (points.size > 60) 2.dp.toPx() else 3.dp.toPx()
            val coordinates = ArrayList<Triple<Int, Offset, Boolean>>()

            points.forEachIndexed { index, pt ->
                val value = pt.metricValue(selectedMetric)
                if (value == null) {
                    prevOffset = null
                } else {
                    val x = (index + 0.5f) * slotWidth
                    val y = yForValue(value)
                    val current = Offset(x, y)
                    prevOffset?.let { prev ->
                        drawLine(
                            color = primaryColor,
                            start = prev,
                            end = current,
                            strokeWidth = lineStroke,
                            cap = StrokeCap.Round,
                        )
                    }
                    coordinates.add(Triple(index, current, pt.isHighStrain))
                    prevOffset = current
                }
            }

            coordinates.forEach { (index, center, isHighStrain) ->
                val dotColor = if (isHighStrain) errorColor else primaryColor
                if (index == activeIndex) {
                    drawCircle(
                        color = dotColor.copy(alpha = 0.25f),
                        radius = 6.5.dp.toPx(),
                        center = center,
                    )
                    drawCircle(
                        color = dotColor,
                        radius = 4.dp.toPx(),
                        center = center,
                    )
                } else {
                    drawCircle(
                        color = dotColor,
                        radius = dotRadius,
                        center = center,
                    )
                }
            }
        }
    }

    if (points.isNotEmpty()) {
        val midPoint = points[points.size / 2]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 50.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = points.first().date.format(chartDateLabelFormatter),
                style = axisStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = midPoint.date.format(chartDateLabelFormatter),
                style = axisStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = points.last().date.format(chartDateLabelFormatter),
                style = axisStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecoveryCohortColumn(
    title: String,
    cohort: RecoveryCohortSummary,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val tabularBody = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = "$title (${cohort.nightsCount})",
            style = MaterialTheme.typography.labelLarge,
            color = accentColor,
        )
        Text(
            text = "Sleep: ${cohort.avgSleepHours?.let { String.format(Locale.getDefault(), "%.1fh", it) } ?: "—"}",
            style = tabularBody,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "REM: ${cohort.avgRemSleepMinutes?.let { "${it.roundToInt()}m" } ?: "—"}${cohort.avgRemSleepPct?.let { " (${it.roundToInt()}%)" }.orEmpty()}",
            style = tabularBody,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "Deep: ${cohort.avgDeepSleepMinutes?.let { "${it.roundToInt()}m" } ?: "—"}${cohort.avgDeepSleepPct?.let { " (${it.roundToInt()}%)" }.orEmpty()}",
            style = tabularBody,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "Sleep HR: ${cohort.avgSleepingHrBpm?.let { "${it.roundToInt()} bpm" } ?: "—"}",
            style = tabularBody,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "RHR: ${cohort.avgRestingHrBpm?.let { "${it.roundToInt()} bpm" } ?: "—"}",
            style = tabularBody,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "HRV: ${cohort.avgHrvMs?.let { "${it.roundToInt()} ms" } ?: "—"}",
            style = tabularBody,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun TierMetricCell(
    value: String,
    deltaText: String?,
    deltaColor: Color,
    modifier: Modifier = Modifier,
) {
    val valueStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
    val deltaStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            text = value,
            style = valueStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (deltaText != null) {
            Text(
                text = deltaText,
                style = deltaStyle,
                color = deltaColor,
                maxLines = 1,
            )
        }
    }
}

private fun formatSleepDelta(deltaHours: Double): String {
    val tenths = (deltaHours * 10.0).roundToInt()
    if (tenths == 0) return "0.0h"
    val prefix = if (tenths > 0) "+" else ""
    return String.format(Locale.getDefault(), "%s%.1fh", prefix, tenths / 10.0)
}

private fun formatIntDelta(delta: Double): String {
    val rounded = delta.roundToInt()
    return if (rounded > 0) "+$rounded" else "$rounded"
}

private fun formatAxisValue(value: Double, metric: RecoveryChartMetric): String {
    return when (metric) {
        RecoveryChartMetric.SLEEP_HOURS -> String.format(Locale.getDefault(), "%.1fh", value)
        RecoveryChartMetric.REM_PCT,
        RecoveryChartMetric.DEEP_PCT -> "${value.roundToInt()}%"
        RecoveryChartMetric.SLEEP_HR,
        RecoveryChartMetric.RHR,
        RecoveryChartMetric.HRV -> "${value.roundToInt()}"
    }
}

private fun formatMetricWithUnit(value: Double, metric: RecoveryChartMetric): String {
    return when (metric) {
        RecoveryChartMetric.SLEEP_HOURS -> String.format(Locale.getDefault(), "%.1fh", value)
        RecoveryChartMetric.REM_PCT,
        RecoveryChartMetric.DEEP_PCT -> "${value.roundToInt()}%"
        RecoveryChartMetric.SLEEP_HR,
        RecoveryChartMetric.RHR -> "${value.roundToInt()} bpm"
        RecoveryChartMetric.HRV -> "${value.roundToInt()} ms"
    }
}
