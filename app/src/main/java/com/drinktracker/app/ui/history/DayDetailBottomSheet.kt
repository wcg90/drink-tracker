package com.drinktracker.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import com.drinktracker.app.domain.RecoveryCohortSummary
import com.drinktracker.app.domain.RecoveryStatsCalculator
import com.drinktracker.app.ui.components.CompactDrinkStepper
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val dayDetailDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDetailBottomSheet(
    date: LocalDate,
    record: DailyRecordEntity?,
    recovery: OvernightRecoveryEntity?,
    dryBaseline: RecoveryCohortSummary,
    onDismiss: () -> Unit,
    onSave: (actualDrinks: Int?, plannedDrinks: Int?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftActual by remember(date, record?.actualDrinks) { mutableStateOf(record?.actualDrinks) }
    var draftPlanned by remember(date, record?.plannedDrinks) { mutableStateOf(record?.plannedDrinks) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = date.format(dayDetailDateFormatter),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (recovery != null && RecoveryStatsCalculator.isHighStrainNight(recovery, dryBaseline)) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = "High strain",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Drinks & Plan",
                    style = MaterialTheme.typography.titleMedium,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Actual Drinks", style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { draftActual = 0 }) {
                                Text("Dry (0)")
                            }
                            if (draftActual != null) {
                                TextButton(onClick = { draftActual = null }) {
                                    Text("Clear")
                                }
                            }
                        }
                    }
                    CompactDrinkStepper(
                        valueText = draftActual?.toString() ?: "—",
                        onDecrement = {
                            draftActual = when (val current = draftActual) {
                                null -> 0
                                else -> (current - 1).coerceAtLeast(0)
                            }
                        },
                        onIncrement = {
                            draftActual = (draftActual ?: 0) + 1
                        },
                        decrementEnabled = draftActual == null || (draftActual ?: 0) > 0,
                        decrementLabel = "Decrease actual drinks",
                        incrementLabel = "Increase actual drinks",
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Planned Drinks", style = MaterialTheme.typography.bodyLarge)
                        if (draftPlanned != null) {
                            TextButton(onClick = { draftPlanned = null }) {
                                Text("Clear")
                            }
                        }
                    }
                    CompactDrinkStepper(
                        valueText = draftPlanned?.toString() ?: "—",
                        onDecrement = {
                            draftPlanned = when (val current = draftPlanned) {
                                null -> 0
                                else -> (current - 1).coerceAtLeast(0)
                            }
                        },
                        onIncrement = {
                            draftPlanned = (draftPlanned ?: 0) + 1
                        },
                        decrementEnabled = draftPlanned == null || (draftPlanned ?: 0) > 0,
                        decrementLabel = "Decrease planned drinks",
                        incrementLabel = "Increase planned drinks",
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Close")
                    }
                    Button(
                        onClick = { onSave(draftActual, draftPlanned) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Save")
                    }
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Overnight Recovery",
                    style = MaterialTheme.typography.titleMedium,
                )

                if (recovery == null) {
                    Text(
                        text = "No overnight recovery synced for this night.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val splitSleep = (recovery.sleepSegments ?: 1) > 1
                    val sleepText = recovery.sleepDurationMinutes?.let { formatMinutesCompact(it) } ?: "—"
                    val segsText = recovery.sleepSegments?.let { segs ->
                        if (segs > 1) "$segs segments (split)" else "1 segment"
                    } ?: "—"

                    DetailMetricRow(
                        leftLabel = "Sleep Duration",
                        leftValue = sleepText,
                        leftSupporting = segsText,
                        leftSupportingColor = if (splitSleep) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        rightLabel = "Resting HR",
                        rightValue = recovery.restingHeartRateBpm?.let { "$it bpm" } ?: "—",
                        rightSupporting = dryBaseline.avgRestingHrBpm?.let { base ->
                            recovery.restingHeartRateBpm?.let { rhr ->
                                "${formatSignedInt(rhr - base)} vs dry"
                            }
                        },
                    )

                    val remPct = RecoveryStatsCalculator.computeStagePct(recovery.remSleepMinutes, recovery.sleepDurationMinutes)
                    val deepPct = RecoveryStatsCalculator.computeStagePct(recovery.deepSleepMinutes, recovery.sleepDurationMinutes)
                    DetailMetricRow(
                        leftLabel = "REM Sleep",
                        leftValue = recovery.remSleepMinutes?.let { formatMinutesCompact(it) } ?: "—",
                        leftSupporting = remPct?.let { "${it.roundToInt()}% of sleep" },
                        rightLabel = "Deep Sleep",
                        rightValue = recovery.deepSleepMinutes?.let { formatMinutesCompact(it) } ?: "—",
                        rightSupporting = deepPct?.let { "${it.roundToInt()}% of sleep" },
                    )

                    val hrDelta = if (recovery.sleepingHrAvgBpm != null && dryBaseline.avgSleepingHrBpm != null) {
                        recovery.sleepingHrAvgBpm - dryBaseline.avgSleepingHrBpm
                    } else {
                        null
                    }
                    val hrvDelta = if (recovery.hrvRmssdMs != null && dryBaseline.avgHrvMs != null) {
                        recovery.hrvRmssdMs - dryBaseline.avgHrvMs
                    } else {
                        null
                    }
                    DetailMetricRow(
                        leftLabel = "Sleeping HR Avg",
                        leftValue = recovery.sleepingHrAvgBpm?.let { "${it.roundToInt()} bpm" } ?: "—",
                        leftSupporting = hrDelta?.let { "${formatSignedInt(it)} vs dry" },
                        leftSupportingColor = if ((hrDelta ?: 0.0) >= RecoveryStatsCalculator.HIGH_STRAIN_HR_DELTA_BPM) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        rightLabel = "HRV (RMSSD)",
                        rightValue = recovery.hrvRmssdMs?.let { "${it.roundToInt()} ms" } ?: "—",
                        rightSupporting = hrvDelta?.let { "${formatSignedInt(it)} vs dry" },
                    )

                    DetailMetricRow(
                        leftLabel = "Sleep HR P10 / Min",
                        leftValue = buildString {
                            val p10 = recovery.sleepingHrP10Bpm?.let { "${it.roundToInt()}" } ?: "—"
                            val min = recovery.sleepingHrMinBpm?.toString() ?: "—"
                            append("$p10 / $min bpm")
                        },
                        leftSupporting = null,
                        rightLabel = "Respiratory Rate",
                        rightValue = recovery.respiratoryRateBpm?.let {
                            String.format(Locale.getDefault(), "%.1f brpm", it)
                        } ?: "—",
                        rightSupporting = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailMetricRow(
    leftLabel: String,
    leftValue: String,
    leftSupporting: String?,
    rightLabel: String,
    rightValue: String,
    rightSupporting: String?,
    leftSupportingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    rightSupportingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DetailMetricCell(
            label = leftLabel,
            value = leftValue,
            supporting = leftSupporting,
            supportingColor = leftSupportingColor,
            modifier = Modifier.weight(1f),
        )
        DetailMetricCell(
            label = rightLabel,
            value = rightValue,
            supporting = rightSupporting,
            supportingColor = rightSupportingColor,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DetailMetricCell(
    label: String,
    value: String,
    supporting: String?,
    supportingColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!supporting.isNullOrBlank()) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = supportingColor,
                )
            }
        }
    }
}

private fun formatMinutesCompact(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
}

private fun formatSignedInt(value: Double): String {
    val rounded = value.roundToInt()
    return if (rounded > 0) "+$rounded" else "$rounded"
}
