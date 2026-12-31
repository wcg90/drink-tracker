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
internal fun RecoveryTrendCard(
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
