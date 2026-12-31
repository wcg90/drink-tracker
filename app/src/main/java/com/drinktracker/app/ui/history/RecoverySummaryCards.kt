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
internal fun OvernightRecoverySummaryCard(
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
internal fun ConsecutiveStrainCard(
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

internal fun formatSleepDelta(deltaHours: Double): String {
    val tenths = (deltaHours * 10.0).roundToInt()
    if (tenths == 0) return "0.0h"
    val prefix = if (tenths > 0) "+" else ""
    return String.format(Locale.getDefault(), "%s%.1fh", prefix, tenths / 10.0)
}

internal fun formatIntDelta(delta: Double): String {
    val rounded = delta.roundToInt()
    return if (rounded > 0) "+$rounded" else "$rounded"
}
