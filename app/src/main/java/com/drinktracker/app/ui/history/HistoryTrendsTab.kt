package com.drinktracker.app.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drinktracker.app.domain.DayOfWeekStat
import com.drinktracker.app.domain.GeminiAnalysisOptions
import com.drinktracker.app.domain.GeminiAnalysisSummary
import com.drinktracker.app.domain.HistoryStats
import com.drinktracker.app.domain.HistoryTimeframe
import com.drinktracker.app.domain.WeeklyTrendPoint
import com.drinktracker.app.ui.share.formatGeminiSummaryLine
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val trendChartWeekLabelFormatter = DateTimeFormatter.ofPattern("M/d", Locale.getDefault())

private enum class WeeklyChartMode(val label: String) {
    DRINKS("Drinks"),
    DRINKING_DAYS("Drinking Days"),
}

@Composable
internal fun HistoryTrendsTab(
    state: HistoryUiState,
    onAnalyzeInGemini: () -> Unit,
    onCustomizeGemini: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "history_trends_summary") {
            HistoryTrendsSummaryCard(
                timeframe = state.timeframe,
                stats = state.stats,
                recentWeeks = state.recentWeeklyTotals,
                geminiOptions = state.geminiOptions,
                geminiSummary = state.geminiSummary,
                onAnalyzeInGemini = onAnalyzeInGemini,
                onCustomizeGemini = onCustomizeGemini,
            )
        }

        if (state.dayOfWeekStats.any { it.loggedDays > 0 }) {
            item(key = "day_of_week_patterns") {
                DayOfWeekPatternCard(
                    stats = state.dayOfWeekStats,
                    timeframe = state.timeframe,
                )
            }
        }
    }
}

@Composable
private fun HistoryTrendsSummaryCard(
    timeframe: HistoryTimeframe,
    stats: HistoryStats,
    recentWeeks: List<WeeklyTrendPoint>,
    geminiOptions: GeminiAnalysisOptions,
    geminiSummary: GeminiAnalysisSummary,
    onAnalyzeInGemini: () -> Unit,
    onCustomizeGemini: () -> Unit,
) {
    val tabularStyle = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
    val labelTabularStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    val timeframeNote = when (timeframe) {
        HistoryTimeframe.DAYS_30 -> "Last 30 days"
        HistoryTimeframe.DAYS_90 -> "Last 90 days"
        HistoryTimeframe.ALL_TIME -> "All time"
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
                    text = "Trends & Streaks",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = timeframeNote,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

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
                    supporting = "Best ${stats.longestDryStreak}d (all time)",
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
                    label = "Dry Days",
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
                            text = "Weekly ${chartMode.label}",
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

                val isScrollable = recentWeeks.size > 10
                val chartContentModifier = if (isScrollable) {
                    Modifier.width((recentWeeks.size * 44).dp)
                } else {
                    Modifier.fillMaxWidth()
                }
                val scrollState = rememberScrollState()
                Box(
                    modifier = if (isScrollable) {
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState)
                    } else {
                        Modifier.fillMaxWidth()
                    },
                ) {
                    Column(modifier = chartContentModifier) {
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
                                    text = point.weekStart.format(trendChartWeekLabelFormatter),
                                    style = labelTabularStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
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
private fun DayOfWeekPatternCard(
    stats: List<DayOfWeekStat>,
    timeframe: HistoryTimeframe,
) {
    val maxAvg = stats.mapNotNull { it.avgDrinks }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val highestAvg = stats.mapNotNull { it.avgDrinks }.maxOrNull() ?: 0.0
    val labelStyle = MaterialTheme.typography.labelMedium
    val tabularStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    val timeframeLabel = when (timeframe) {
        HistoryTimeframe.DAYS_30 -> "30d"
        HistoryTimeframe.DAYS_90 -> "90d"
        HistoryTimeframe.ALL_TIME -> "All"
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Day-of-Week Patterns",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Avg drinks · $timeframeLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            stats.forEach { stat ->
                val avg = stat.avgDrinks
                val isPeak = avg != null && avg > 0.0 && avg >= highestAvg - 1e-6
                val barFraction = if (avg != null && avg > 0.0) {
                    (avg / maxAvg).toFloat().coerceIn(0.05f, 1f)
                } else {
                    0f
                }
                val dayLabel = stat.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                val barColor = when {
                    isPeak -> MaterialTheme.colorScheme.error
                    avg != null && avg > 0.0 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.primaryContainer
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = dayLabel,
                        style = labelStyle.copy(
                            fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = if (isPeak) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.width(36.dp),
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        if (barFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(barFraction)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(barColor),
                            )
                        }
                    }

                    Text(
                        text = if (avg != null) {
                            String.format(Locale.getDefault(), "%.1f", avg)
                        } else {
                            "—"
                        },
                        style = tabularStyle.copy(
                            fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isPeak) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(30.dp),
                    )

                    val dryMeta = if (stat.loggedDays > 0) {
                        "${stat.dryPercent ?: 0}% dry · ${stat.loggedDays}d"
                    } else {
                        "No logs"
                    }
                    Text(
                        text = dryMeta,
                        style = tabularStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(74.dp),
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
