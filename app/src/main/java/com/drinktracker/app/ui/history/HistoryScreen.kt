package com.drinktracker.app.ui.history

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drinktracker.app.domain.GeminiAnalysisOptions
import com.drinktracker.app.domain.GeminiAnalysisSummary
import com.drinktracker.app.domain.HistoryStats
import com.drinktracker.app.domain.RecoveryChartMetric
import com.drinktracker.app.domain.RecoveryCohortSummary
import com.drinktracker.app.domain.RecoverySummaryStats
import com.drinktracker.app.domain.RecoveryTimelinePoint
import com.drinktracker.app.domain.WeekCalculator
import com.drinktracker.app.domain.WeekRecoverySummary
import com.drinktracker.app.domain.WeekSummary
import com.drinktracker.app.domain.WeekTargetStatus
import com.drinktracker.app.domain.WeeklyTrendPoint
import com.drinktracker.app.ui.share.GeminiAnalysisBottomSheet
import com.drinktracker.app.ui.share.GeminiPreviewDialog
import com.drinktracker.app.ui.share.GeminiShareLauncher
import com.drinktracker.app.ui.share.formatGeminiSummaryLine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val chartWeekLabelFormatter = DateTimeFormatter.ofPattern("M/d", Locale.getDefault())
private val chartInspectDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

private enum class WeeklyChartMode(val label: String) {
    DRINKS("Drinks"),
    DRINKING_DAYS("Drinking Days"),
}

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onWeekClick: (LocalDate) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showGeminiSheet by remember { mutableStateOf(false) }
    var showGeminiPreview by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (state.completedWeeks.isEmpty() && state.stats.totalDryDays == 0 && state.recoveryStats.totalRecoveryNights == 0) {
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
                Text(
                    text = "No completed weeks yet",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "Past weeks with planned targets or logged drinks will appear here once the current week wraps up.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    val currentYear = state.currentYear
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "history_trends_summary") {
            HistoryTrendsSummaryCard(
                stats = state.stats,
                recentWeeks = state.recentWeeklyTotals,
                geminiOptions = state.geminiOptions,
                geminiSummary = state.geminiSummary,
                onAnalyzeInGemini = {
                    GeminiShareLauncher.launchOrToast(context, state.geminiSummary)
                },
                onCustomizeGemini = { showGeminiSheet = true },
            )
        }

        if (state.recoveryStats.totalRecoveryNights > 0) {
            item(key = "history_recovery_summary") {
                OvernightRecoverySummaryCard(recoveryStats = state.recoveryStats)
            }
            item(key = "history_recovery_charts") {
                RecoveryTrendCard(
                    timelinePoints = state.timelinePoints,
                    dryBaseline = state.recoveryStats.dryNights,
                    shareableReportText = state.shareableReportText,
                )
            }
        }

        if (state.completedWeeks.isEmpty()) {
            item(key = "no_completed_weeks") {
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
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "No completed weeks yet",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Past weeks with planned targets or logged drinks will appear here once the current week wraps up.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(
                items = state.completedWeeks,
                key = { it.weekStart.toString() },
            ) { week ->
                CompletedWeekCard(
                    week = week,
                    weekRecovery = state.weekRecoveryByStart[week.weekStart],
                    includeYear = week.weekStart.year != currentYear || week.weekEnd.year != currentYear,
                    onClick = { onWeekClick(week.weekStart) },
                )
            }
        }
    }

    if (showGeminiSheet) {
        GeminiAnalysisBottomSheet(
            summary = state.geminiSummary,
            options = state.geminiOptions,
            onDismiss = { showGeminiSheet = false },
            onSelectRange = viewModel::setGeminiRange,
            onSelectPreset = viewModel::setGeminiPreset,
            onToggleIncludeRecovery = viewModel::setGeminiIncludeRecovery,
            onAnalyzeClick = {
                showGeminiSheet = false
                GeminiShareLauncher.launchOrToast(context, state.geminiSummary)
            },
            onPreviewClick = {
                showGeminiSheet = false
                showGeminiPreview = true
            },
            onCopyClick = {
                GeminiShareLauncher.copyOrToast(context, state.geminiSummary)
            },
        )
    }

    if (showGeminiPreview) {
        GeminiPreviewDialog(
            summary = state.geminiSummary,
            onDismiss = { showGeminiPreview = false },
            onCopyClick = { GeminiShareLauncher.copyOrToast(context, state.geminiSummary) },
            onOpenInGeminiClick = {
                showGeminiPreview = false
                GeminiShareLauncher.launchOrToast(context, state.geminiSummary)
            },
        )
    }
}

@Composable
private fun HistoryTrendsSummaryCard(
    stats: HistoryStats,
    recentWeeks: List<WeeklyTrendPoint>,
    geminiOptions: GeminiAnalysisOptions,
    geminiSummary: GeminiAnalysisSummary,
    onAnalyzeInGemini: () -> Unit,
    onCustomizeGemini: () -> Unit,
) {
    val tabularStyle = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
    val labelTabularStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")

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
                text = "Trends & Streaks",
                style = MaterialTheme.typography.titleMedium,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TrendMetricItem(
                    label = "4-Wk Avg",
                    value = stats.rollingFourWeekAverage?.let { avg ->
                        String.format(Locale.getDefault(), "%.1f", avg)
                    } ?: "—",
                    supporting = if (stats.rollingFourWeekAverage != null) "drinks / wk" else "No logged wks",
                    valueStyle = tabularStyle,
                    modifier = Modifier.weight(1f),
                )
                TrendMetricItem(
                    label = "Plan Hit Rate",
                    value = stats.planHitRatePercent?.let { "$it%" } ?: "—",
                    supporting = if (stats.plannedWeeksTotal > 0) {
                        "${stats.plannedWeeksHit}/${stats.plannedWeeksTotal} wks"
                    } else {
                        "No planned wks"
                    },
                    valueStyle = tabularStyle,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TrendMetricItem(
                    label = "Dry Streak",
                    value = "${stats.currentDryStreak}d",
                    supporting = "Best ${stats.longestDryStreak}d",
                    valueStyle = tabularStyle,
                    modifier = Modifier.weight(1f),
                )
                val totalLoggedDays = stats.totalDryDays + stats.totalDrinkingDays
                val drySupporting = if (totalLoggedDays > 0) {
                    val dryPct = ((stats.totalDryDays * 100.0) / totalLoggedDays).roundToInt()
                    "${stats.totalDrinkingDays} drinking · $dryPct% dry"
                } else {
                    "Logged 0 drinks"
                }
                TrendMetricItem(
                    label = "Total Dry Days",
                    value = "${stats.totalDryDays}",
                    supporting = drySupporting,
                    valueStyle = tabularStyle,
                    modifier = Modifier.weight(1f),
                )
            }

            if (recentWeeks.isNotEmpty()) {
                HorizontalDivider()

                var chartMode by rememberSaveable { mutableStateOf(WeeklyChartMode.DRINKS) }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = WeeklyChartMode.entries
                    modes.forEachIndexed { index, mode ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = modes.size,
                            ),
                            onClick = { chartMode = mode },
                            selected = chartMode == mode,
                        ) {
                            Text(text = mode.label, maxLines = 1)
                        }
                    }
                }

                val values = recentWeeks.map {
                    if (chartMode == WeeklyChartMode.DRINKS) it.totalActualDrinks else it.actualDrinkingDays
                }
                val overPlanFlags = recentWeeks.map {
                    if (chartMode == WeeklyChartMode.DRINKS) it.isOverPlan else it.isOverPlannedDrinkingDays
                }
                val activeRollingAvg = if (chartMode == WeeklyChartMode.DRINKS) {
                    stats.rollingFourWeekAverage
                } else {
                    stats.rollingFourWeekAvgDrinkingDays
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (activeRollingAvg != null && activeRollingAvg > 0.0) {
                        val avgLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        val avgText = String.format(Locale.getDefault(), "%.1f", activeRollingAvg) +
                            if (chartMode == WeeklyChartMode.DRINKING_DAYS) "d" else ""
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Canvas(modifier = Modifier.size(width = 16.dp, height = 2.dp)) {
                                drawLine(
                                    color = avgLineColor,
                                    start = Offset(0f, size.height / 2f),
                                    end = Offset(size.width, size.height / 2f),
                                    strokeWidth = size.height,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                                )
                            }
                            Text(
                                text = "4-wk avg $avgText",
                                style = labelTabularStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text(
                            text = "Recent Weekly ${chartMode.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (overPlanFlags.any { it }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error),
                            )
                            Text(
                                text = "Over plan",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    values.forEachIndexed { index, value ->
                        Text(
                            text = value.toString(),
                            style = labelTabularStyle,
                            color = if (overPlanFlags[index]) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                WeeklyTotalsBarChart(
                    values = values,
                    overPlanFlags = overPlanFlags,
                    rollingAverage = activeRollingAvg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    recentWeeks.forEach { point ->
                        Text(
                            text = point.weekStart.format(chartWeekLabelFormatter),
                            style = labelTabularStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            HorizontalDivider()

            val geminiContextText = if (geminiSummary.isLoaded && geminiSummary.loggedDaysCount > 0) {
                "${geminiOptions.range.shortLabel} · ${geminiSummary.effectivePreset.shortLabel} · ${formatGeminiSummaryLine(geminiSummary)}"
            } else {
                formatGeminiSummaryLine(geminiSummary)
            }
            Text(
                text = geminiContextText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onAnalyzeInGemini,
                    enabled = geminiSummary.isLoaded,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Analyze in Gemini", maxLines = 1)
                }
                OutlinedIconButton(onClick = onCustomizeGemini) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Customize Gemini analysis",
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendMetricItem(
    label: String,
    value: String,
    supporting: String,
    valueStyle: androidx.compose.ui.text.TextStyle,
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
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WeeklyTotalsBarChart(
    values: List<Int>,
    overPlanFlags: List<Boolean>,
    rollingAverage: Double?,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val dryWeekColor = MaterialTheme.colorScheme.primaryContainer
    val errorColor = MaterialTheme.colorScheme.error
    val avgLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)

    Canvas(modifier = modifier) {
        if (values.isEmpty()) return@Canvas

        val maxValue = maxOf(
            values.maxOrNull()?.toFloat() ?: 0f,
            rollingAverage?.toFloat() ?: 0f,
            1f,
        )
        val slotWidth = size.width / values.size.toFloat()
        val barWidth = minOf(slotWidth * 0.55f, 24.dp.toPx())
        val cornerRadiusPx = 4.dp.toPx()
        val minZeroBarHeight = 4.dp.toPx()

        if (rollingAverage != null && rollingAverage > 0.0) {
            val avgRatio = (rollingAverage.toFloat() / maxValue).coerceIn(0f, 1f)
            val lineY = size.height - (avgRatio * size.height)
            drawLine(
                color = avgLineColor,
                start = Offset(0f, lineY),
                end = Offset(size.width, lineY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
            )
        }

        values.forEachIndexed { index, value ->
            val left = (index * slotWidth) + (slotWidth - barWidth) / 2f
            val barHeight = if (value == 0) {
                minZeroBarHeight
            } else {
                ((value.toFloat() / maxValue) * size.height)
                    .coerceAtLeast(minZeroBarHeight)
            }
            val top = size.height - barHeight
            val isOverPlan = overPlanFlags.getOrElse(index) { false }
            val barColor = when {
                isOverPlan -> errorColor
                value == 0 -> dryWeekColor
                else -> primaryColor
            }

            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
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
                    }
                }
            }
        }
    }
}

@Composable
private fun RecoveryTrendCard(
    timelinePoints: List<RecoveryTimelinePoint>,
    dryBaseline: RecoveryCohortSummary,
    shareableReportText: String,
) {
    val context = LocalContext.current
    var selectedMetric by rememberSaveable { mutableStateOf(RecoveryChartMetric.SLEEP_HR) }
    val baselineValue = when (selectedMetric) {
        RecoveryChartMetric.SLEEP_HR -> dryBaseline.avgSleepingHrBpm
        RecoveryChartMetric.HRV -> dryBaseline.avgHrvMs
        RecoveryChartMetric.SLEEP_HOURS -> dryBaseline.avgSleepHours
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
                            putExtra(Intent.EXTRA_SUBJECT, "Drink Tracker 30-Day Recovery Summary")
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

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val options = RecoveryChartMetric.entries
                options.forEachIndexed { index, metric ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = options.size,
                        ),
                        onClick = { selectedMetric = metric },
                        selected = selectedMetric == metric,
                    ) {
                        Text(text = metric.label, maxLines = 1)
                    }
                }
            }

            RecoveryTimelineChart(
                points = timelinePoints,
                selectedMetric = selectedMetric,
                dryBaselineValue = baselineValue,
            )
        }
    }
}

@Composable
private fun RecoveryTimelineChart(
    points: List<RecoveryTimelinePoint>,
    selectedMetric: RecoveryChartMetric,
    dryBaselineValue: Double?,
) {
    val metricValues = points.mapNotNull { it.metricValue(selectedMetric) }
    Text(
        text = "Last 30 Days · Bars = drinks, line = ${selectedMetric.label}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (metricValues.isEmpty()) {
        Text(
            text = "No ${selectedMetric.label} readings synced in the last 30 days.",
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
    val pad = ((rawMax - rawMin) * 0.12).coerceAtLeast(if (selectedMetric == RecoveryChartMetric.SLEEP_HOURS) 0.5 else 2.0)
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
            val barWidth = (slotWidth * 0.58f).coerceAtLeast(2.dp.toPx())
            val maxDrinks = points.mapNotNull { it.actualDrinks }.maxOrNull()?.coerceAtLeast(1) ?: 1
            val maxBarHeight = plotHeight * 0.55f

            fun yForValue(value: Double): Float {
                val ratio = ((value - yMin) / yRange).toFloat().coerceIn(0f, 1f)
                return topPadPx + plotHeight * (1f - ratio)
            }

            // Faint drink bars behind metric line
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

            // Dry baseline dashed reference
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

            // Active day vertical crosshair
            if (activeIndex != null) {
                val activeX = (activeIndex + 0.5f) * slotWidth
                drawLine(
                    color = crosshairColor,
                    start = Offset(activeX, topPadPx),
                    end = Offset(activeX, size.height - bottomPadPx),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // Metric line segments (break across missing days)
            var prevOffset: Offset? = null
            val lineStroke = 2.dp.toPx()
            val dotRadius = 3.dp.toPx()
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
                text = points.first().date.format(chartWeekLabelFormatter),
                style = axisStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = midPoint.date.format(chartWeekLabelFormatter),
                style = axisStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = points.last().date.format(chartWeekLabelFormatter),
                style = axisStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TierMetricCell(
    value: String,
    deltaText: String?,
    deltaColor: androidx.compose.ui.graphics.Color,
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
        RecoveryChartMetric.SLEEP_HR,
        RecoveryChartMetric.HRV -> "${value.roundToInt()}"
    }
}

private fun formatMetricWithUnit(value: Double, metric: RecoveryChartMetric): String {
    return when (metric) {
        RecoveryChartMetric.SLEEP_HOURS -> String.format(Locale.getDefault(), "%.1fh", value)
        RecoveryChartMetric.SLEEP_HR -> "${value.roundToInt()} bpm"
        RecoveryChartMetric.HRV -> "${value.roundToInt()} ms"
    }
}

@Composable
private fun RecoveryCohortColumn(
    title: String,
    cohort: RecoveryCohortSummary,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val tabularBody = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
            text = "Sleep HR: ${cohort.avgSleepingHrBpm?.let { "${it.roundToInt()} bpm" } ?: "—"}",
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
private fun CompletedWeekCard(
    week: WeekSummary,
    weekRecovery: WeekRecoverySummary?,
    includeYear: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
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
                    text = WeekCalculator.formatDateRange(
                        weekStart = week.weekStart,
                        weekEnd = week.weekEnd,
                        includeYear = includeYear,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                TargetStatusBadge(status = week.targetStatus)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Drinks",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (week.plannedDaysCount > 0) {
                            "${week.totalActualDrinks} / ${week.totalPlannedDrinks} planned"
                        } else {
                            "${week.totalActualDrinks} logged"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Dry Days Hit",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (week.plannedDaysCount > 0) {
                            "${week.actualDryDays} / ${week.plannedDryDays} planned"
                        } else {
                            "${week.actualDryDays} logged"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }

            if (weekRecovery != null) {
                HorizontalDivider()
                val parts = buildList {
                    weekRecovery.avgSleepHours?.let {
                        add(String.format(Locale.getDefault(), "%.1fh sleep", it))
                    }
                    weekRecovery.avgSleepingHrBpm?.let {
                        add("${it.roundToInt()} bpm HR")
                    }
                    weekRecovery.avgHrvMs?.let {
                        add("${it.roundToInt()} ms HRV")
                    }
                }
                if (parts.isNotEmpty()) {
                    Text(
                        text = "Recovery (${weekRecovery.nightsCount}n) · ${parts.joinToString(" · ")}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (week.targetStatus == WeekTargetStatus.INCOMPLETE) {
                val dayWord = if (week.unloggedPlannedDaysCount == 1) "day" else "days"
                Text(
                    text = "${week.unloggedPlannedDaysCount} planned $dayWord still unlogged · Tap to review",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TargetStatusBadge(status: WeekTargetStatus) {
    val (label, icon, containerColor, contentColor) = when (status) {
        WeekTargetStatus.TARGET_MET -> StatusVisual(
            label = "Target Met",
            icon = Icons.Outlined.CheckCircle,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        WeekTargetStatus.INCOMPLETE -> StatusVisual(
            label = "Incomplete",
            icon = Icons.Outlined.HourglassEmpty,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        WeekTargetStatus.MISSED -> StatusVisual(
            label = "Over Target",
            icon = Icons.Outlined.ErrorOutline,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
        WeekTargetStatus.UNPLANNED -> StatusVisual(
            label = "No Plan",
            icon = Icons.Outlined.RemoveCircleOutline,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
}

private data class StatusVisual(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val containerColor: androidx.compose.ui.graphics.Color,
    val contentColor: androidx.compose.ui.graphics.Color,
)
