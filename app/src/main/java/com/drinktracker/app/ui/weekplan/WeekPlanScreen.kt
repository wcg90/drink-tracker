package com.drinktracker.app.ui.weekplan

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drinktracker.app.domain.DayRecordItem
import com.drinktracker.app.domain.RecoveryCohortSummary
import com.drinktracker.app.domain.RecoveryStatsCalculator
import com.drinktracker.app.domain.WeekCalculator
import com.drinktracker.app.domain.WeekSummary
import com.drinktracker.app.ui.components.CompactDrinkStepper
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val dayNameFormatter = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
private val monthDayFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val dialogDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WeekPlanScreen(
    viewModel: WeekPlanViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var editingActualDay by remember { mutableStateOf<DayRecordItem?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val summary = state.weekSummary
    val motion = MaterialTheme.motionScheme

    Column(modifier = modifier.fillMaxSize()) {
        if (summary != null) {
            Column(modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                WeekSwitcherHeader(
                    weekOffset = state.weekOffset,
                    summary = summary,
                    onPreviousWeek = { viewModel.shiftWeek(-1) },
                    onNextWeek = { viewModel.shiftWeek(1) },
                    onResetToCurrent = { viewModel.goToCurrentWeek() },
                )
            }

            AnimatedContent(
                targetState = state.weekOffset to summary,
                contentKey = { it.first },
                transitionSpec = {
                    val direction = if (targetState.first >= initialState.first) 1 else -1
                    (slideInHorizontally(motion.defaultSpatialSpec()) { it * direction / 3 } +
                        fadeIn(motion.defaultEffectsSpec()))
                        .togetherWith(
                            slideOutHorizontally(motion.defaultSpatialSpec()) { -it * direction / 3 } +
                                fadeOut(motion.fastEffectsSpec()),
                        )
                },
                label = "WeekSwitcherContent",
                modifier = Modifier.fillMaxSize(),
            ) { (_, targetSummary) ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "totals") {
                        RunningTotalsCard(summary = targetSummary)
                    }

                    items(
                        items = targetSummary.days,
                        key = { it.date.toString() },
                    ) { day ->
                        DayPlanRow(
                            day = day,
                            isToday = day.date == state.today,
                            dryBaseline = state.dryRecoveryBaseline,
                            onAdjustPlanned = { delta -> viewModel.adjustPlannedDrinks(day.date, delta) },
                            onClearPlanned = { viewModel.setPlannedDrinks(day.date, null) },
                            onEditActual = { editingActualDay = day },
                        )
                    }
                }
            }
        }
    }

    editingActualDay?.let { targetDay ->
        EditActualDialog(
            day = targetDay,
            onDismiss = { editingActualDay = null },
            onSave = { newActual ->
                viewModel.setActualDrinks(targetDay.date, newActual)
                editingActualDay = null
            },
        )
    }
}

@Composable
private fun WeekSwitcherHeader(
    weekOffset: Int,
    summary: WeekSummary,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onResetToCurrent: () -> Unit,
) {
    val subtitle = when (weekOffset) {
        0 -> "Current Week"
        -1 -> "Previous Week"
        1 -> "Next Week"
        else -> if (weekOffset < 0) "${-weekOffset} weeks ago" else "In $weekOffset weeks"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = onPreviousWeek) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Previous week",
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clickable(enabled = weekOffset != 0, onClick = onResetToCurrent)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                text = WeekCalculator.formatDateRange(summary.weekStart, summary.weekEnd),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = if (weekOffset != 0) "$subtitle · Tap for current" else subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        IconButton(onClick = onNextWeek) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Next week",
            )
        }
    }
}

@Composable
private fun RunningTotalsCard(summary: WeekSummary) {
    val isWeekOverPlan = summary.plannedDaysCount > 0 &&
        summary.totalActualDrinks > summary.totalPlannedDrinks

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            TotalMetricColumn(
                label = "Planned Drinks",
                value = summary.totalPlannedDrinks.toString(),
            )
            TotalMetricColumn(
                label = "Actual Drinks",
                value = summary.totalActualDrinks.toString(),
                valueColor = if (isWeekOverPlan) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
            TotalMetricColumn(
                label = "Planned Dry Days",
                value = summary.plannedDryDays.toString(),
            )
        }
    }
}

@Composable
private fun TotalMetricColumn(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = valueColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DayPlanRow(
    day: DayRecordItem,
    isToday: Boolean,
    dryBaseline: RecoveryCohortSummary,
    onAdjustPlanned: (Int) -> Unit,
    onClearPlanned: () -> Unit,
    onEditActual: () -> Unit,
) {
    val planned = day.plannedDrinks
    val actual = day.actualDrinks
    val isDayOverPlan = planned != null && actual != null && actual > planned

    Card(
        modifier = Modifier.fillMaxWidth(),
        border = if (isToday) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        colors = CardDefaults.cardColors(
            containerColor = if (isToday) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${day.date.format(dayNameFormatter)} · ${day.date.format(monthDayFormatter)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                )
                val plannedStatus = when (planned) {
                    null -> "Not planned"
                    0 -> "Planned: Dry Day"
                    else -> "Planned: $planned"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = plannedStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (planned != null) {
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable(onClick = onClearPlanned)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
                Surface(
                    onClick = onEditActual,
                    shape = MaterialTheme.shapes.small,
                    color = when {
                        isDayOverPlan -> MaterialTheme.colorScheme.errorContainer
                        actual == null -> MaterialTheme.colorScheme.surfaceVariant
                        actual == 0 -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    },
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    Text(
                        text = when {
                            actual == null -> "Actual: Tap to log"
                            actual == 0 && isDayOverPlan -> "Actual: 0 · Over plan"
                            actual == 0 -> "Actual: Dry (0)"
                            isDayOverPlan -> "Actual: $actual · Over plan"
                            else -> "Actual: $actual"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            isDayOverPlan -> MaterialTheme.colorScheme.onErrorContainer
                            actual == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            actual == 0 -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                day.overnightRecovery?.let { recovery ->
                    val isHighStrain = RecoveryStatsCalculator.isHighStrainNight(recovery, dryBaseline)
                    val metrics = buildList {
                        recovery.sleepDurationMinutes?.let { mins ->
                            val hours = mins / 60
                            val rem = mins % 60
                            add("Sleep ${hours}h ${rem}m")
                        }
                        if ((recovery.sleepSegments ?: 1) > 1) {
                            add("${recovery.sleepSegments} segs")
                        }
                        recovery.sleepingHrAvgBpm?.let { hr ->
                            val deltaSuffix = dryBaseline.avgSleepingHrBpm?.let { base ->
                                val delta = hr - base
                                if (delta >= RecoveryStatsCalculator.HIGH_STRAIN_HR_DELTA_BPM) {
                                    " (+${delta.roundToInt()})"
                                } else {
                                    ""
                                }
                            }.orEmpty()
                            add("HR ${hr.roundToInt()} bpm$deltaSuffix")
                        }
                        recovery.hrvRmssdMs?.let { hrv ->
                            add("HRV ${hrv.roundToInt()} ms")
                        }
                    }
                    if (metrics.isNotEmpty()) {
                        Text(
                            text = metrics.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = if (isHighStrain) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

            CompactDrinkStepper(
                valueText = planned?.toString() ?: "—",
                onDecrement = { onAdjustPlanned(-1) },
                onIncrement = { onAdjustPlanned(1) },
                decrementEnabled = planned == null || planned > 0,
                decrementLabel = "Decrease planned drinks for ${day.date}",
                incrementLabel = "Increase planned drinks for ${day.date}",
            )
        }
    }
}

@Composable
private fun EditActualDialog(
    day: DayRecordItem,
    onDismiss: () -> Unit,
    onSave: (Int?) -> Unit,
) {
    var draftActual by remember(day.date) { mutableStateOf(day.actualDrinks) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = day.date.format(dialogDateFormatter))
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Logged drinks",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                    buttonSize = 44.dp,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilledTonalButton(
                        onClick = { draftActual = 0 },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Log Dry Day (0)")
                    }
                    TextButton(
                        onClick = { draftActual = null },
                    ) {
                        Text("Clear")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draftActual) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
