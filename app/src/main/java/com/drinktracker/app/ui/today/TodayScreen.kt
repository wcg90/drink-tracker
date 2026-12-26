package com.drinktracker.app.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drinktracker.app.domain.LastNightRecoverySummary
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.domain.RecoveryStatsCalculator
import com.drinktracker.app.domain.WeekCalculator
import com.drinktracker.app.domain.WeekSummary
import com.drinktracker.app.ui.components.LargeDrinkStepper
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val todayDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
private val lateNightDayFormatter = DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        state.weekSummary?.let { summary ->
            WeeklySummaryCard(summary = summary)
        }

        state.lastNightRecovery?.let { lastNight ->
            LastNightRecoveryCard(recovery = lastNight)
        }

        TodayLoggingCard(
            state = state,
            onDecrement = { viewModel.adjustTodayActual(-1) },
            onIncrement = { viewModel.adjustTodayActual(1) },
            onLogDryDay = { viewModel.logDryDay() },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WeeklySummaryCard(summary: WeekSummary) {
    val motion = MaterialTheme.motionScheme
    val isOverPlan = summary.plannedDaysCount > 0 && summary.totalActualDrinks > summary.totalPlannedDrinks
    val targetProgress = when {
        summary.totalPlannedDrinks > 0 ->
            (summary.totalActualDrinks.toFloat() / summary.totalPlannedDrinks.toFloat()).coerceIn(0f, 1f)
        summary.totalActualDrinks > 0 -> 1f
        else -> 0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = motion.defaultSpatialSpec(),
        label = "WeeklyProgress",
    )
    val progressColor by animateColorAsState(
        targetValue = if (isOverPlan) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = motion.defaultEffectsSpec(),
        label = "WeeklyProgressColor",
    )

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
                    text = "This Week",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = WeekCalculator.formatDateRange(summary.weekStart, summary.weekEnd),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Drinks",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (summary.plannedDaysCount > 0) {
                            "${summary.totalActualDrinks} / ${summary.totalPlannedDrinks} planned"
                        } else {
                            "${summary.totalActualDrinks} logged (no plan yet)"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isOverPlan) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = progressColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Dry Days",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${summary.actualDryDays} / ${summary.plannedDryDays} planned",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun LastNightRecoveryCard(recovery: LastNightRecoverySummary) {
    val tabularValueStyle = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
    val tabularSupportStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    val yesterdayLabel = when (val drinks = recovery.yesterdayActualDrinks) {
        null -> "Yesterday: Unlogged"
        0 -> "Yesterday: Dry"
        1 -> "Yesterday: 1 drink"
        else -> "Yesterday: $drinks drinks"
    }
    val badgeContainer = when {
        recovery.isBackToBackWarning -> MaterialTheme.colorScheme.errorContainer
        recovery.yesterdayActualDrinks == 0 -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeContent = when {
        recovery.isBackToBackWarning -> MaterialTheme.colorScheme.onErrorContainer
        recovery.yesterdayActualDrinks == 0 -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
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
                    text = "Last Night's Recovery",
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = badgeContainer,
                ) {
                    Text(
                        text = yesterdayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeContent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            when {
                recovery.consecutiveDrinkingNights >= 2 -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "${ordinal(recovery.consecutiveDrinkingNights)} drinking night in a row · Back-to-back nights compound heart-rate strain.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                recovery.isBackToBackWarning -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Drank yesterday · Back-to-back nights compound heart-rate strain.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                recovery.dryRecoveryDayNumber != null &&
                    (recovery.sleepingHrDeltaVsDry ?: 0.0) >= RecoveryStatsCalculator.ELEVATED_HR_DELTA_BPM -> {
                    val delta = (recovery.sleepingHrDeltaVsDry ?: 0.0).roundToInt()
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Recovery day ${recovery.dryRecoveryDayNumber} · Sleeping HR still +$delta bpm vs. dry baseline.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val sleepValue = recovery.sleepDurationMinutes?.let { mins ->
                    "${mins / 60}h ${mins % 60}m"
                } ?: "—"
                val splitSleep = (recovery.sleepSegments ?: 1) > 1
                val sleepSupport = if (splitSleep) {
                    "${recovery.sleepSegments} segments"
                } else {
                    "Asleep"
                }
                LastNightMetricItem(
                    label = "Sleep",
                    value = sleepValue,
                    supporting = sleepSupport,
                    supportingColor = if (splitSleep) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    valueStyle = tabularValueStyle,
                    supportStyle = tabularSupportStyle,
                    modifier = Modifier.weight(1f),
                )

                val hrValue = recovery.sleepingHrAvgBpm?.let { "${it.roundToInt()} bpm" } ?: "—"
                val hrDeltaRounded = recovery.sleepingHrDeltaVsDry?.roundToInt()
                val hrElevated = (recovery.sleepingHrDeltaVsDry ?: 0.0) >= RecoveryStatsCalculator.HIGH_STRAIN_HR_DELTA_BPM
                val hrSupport = hrDeltaRounded?.let { delta ->
                    val prefix = if (delta >= 0) "+" else ""
                    "$prefix$delta vs dry"
                } ?: "Avg sleeping"
                LastNightMetricItem(
                    label = "Sleep HR",
                    value = hrValue,
                    supporting = hrSupport,
                    supportingColor = if (hrElevated) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    valueStyle = tabularValueStyle,
                    supportStyle = tabularSupportStyle,
                    modifier = Modifier.weight(1f),
                )

                val hrvValue = recovery.hrvRmssdMs?.let { "${it.roundToInt()} ms" } ?: "—"
                val hrvDeltaRounded = recovery.hrvDeltaVsDry?.roundToInt()
                val hrvSupport = hrvDeltaRounded?.let { delta ->
                    val prefix = if (delta >= 0) "+" else ""
                    "$prefix$delta vs dry"
                } ?: "RMSSD"
                LastNightMetricItem(
                    label = "HRV",
                    value = hrvValue,
                    supporting = hrvSupport,
                    supportingColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    valueStyle = tabularValueStyle,
                    supportStyle = tabularSupportStyle,
                    modifier = Modifier.weight(1f),
                )
            }

            val secondaryParts = buildList {
                recovery.remSleepMinutes?.let { remMins ->
                    val pctSuffix = recovery.remSleepPct?.let { " (${it.roundToInt()}%)" }.orEmpty()
                    add("REM ${formatHoursMinutes(remMins)}$pctSuffix")
                }
                recovery.deepSleepMinutes?.let { deepMins ->
                    val pctSuffix = recovery.deepSleepPct?.let { " (${it.roundToInt()}%)" }.orEmpty()
                    add("Deep ${formatHoursMinutes(deepMins)}$pctSuffix")
                }
                recovery.restingHeartRateBpm?.let { rhr ->
                    add("RHR $rhr bpm")
                }
            }
            if (secondaryParts.isNotEmpty()) {
                Text(
                    text = secondaryParts.joinToString(" · "),
                    style = tabularSupportStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatHoursMinutes(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
}

private fun ordinal(number: Int): String {
    val mod100 = number % 100
    val suffix = if (mod100 in 11..13) {
        "th"
    } else {
        when (number % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
    }
    return "$number$suffix"
}

@Composable
private fun LastNightMetricItem(
    label: String,
    value: String,
    supporting: String,
    supportingColor: androidx.compose.ui.graphics.Color,
    valueStyle: androidx.compose.ui.text.TextStyle,
    supportStyle: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = valueStyle,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = supporting,
            style = supportStyle,
            color = supportingColor,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TodayLoggingCard(
    state: TodayUiState,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onLogDryDay: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme
    val actual = state.todayActualDrinks
    val isOverPlan = state.todayPlannedDrinks != null &&
        actual != null &&
        actual > state.todayPlannedDrinks
    val baseTargetLabel = when (state.todayPlannedDrinks) {
        null -> "Not planned"
        0 -> "Dry Day (0)"
        else -> "Planned: ${state.todayPlannedDrinks}"
    }
    val targetLabel = if (isOverPlan) "$baseTargetLabel · Over plan" else baseTargetLabel

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = state.today.format(todayDateFormatter),
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (state.isInLateNightWindow) {
                    val dayName = state.today.format(lateNightDayFormatter)
                    val cutoffLabel = LogicalClock.formatCutoffHourLabel(state.dayCutoffHour)
                    Text(
                        text = "Counting toward $dayName until $cutoffLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = when {
                        isOverPlan -> MaterialTheme.colorScheme.errorContainer
                        state.todayPlannedDrinks == 0 -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    },
                ) {
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = when {
                            isOverPlan -> MaterialTheme.colorScheme.onErrorContainer
                            state.todayPlannedDrinks == 0 -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Text(
                text = when (actual) {
                    null -> "Not logged yet"
                    0 -> "Dry Day logged"
                    1 -> "1 drink logged"
                    else -> "$actual drinks logged"
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            LargeDrinkStepper(
                valueText = actual?.toString() ?: "—",
                onDecrement = onDecrement,
                onIncrement = onIncrement,
                decrementEnabled = actual == null || actual > 0,
            )

            AnimatedVisibility(
                visible = actual == null,
                enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
                exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
            ) {
                Column {
                    Spacer(modifier = Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLogDryDay()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    ) {
                        Text(text = "Log Dry Day (0)")
                    }
                }
            }
        }
    }
}
