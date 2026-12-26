package com.drinktracker.app.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import com.drinktracker.app.data.preferences.WeekStartDay
import com.drinktracker.app.domain.RecoveryCohortSummary
import com.drinktracker.app.domain.RecoveryStatsCalculator
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

private enum class CalendarHeatmapLayer(val label: String) {
    VOLUME("Volume"),
    PLAN("Plan"),
    RECOVERY("Recovery"),
}

@Composable
internal fun HistoryCalendarTab(
    state: HistoryUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetToCurrentMonth: () -> Unit,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeLayer by rememberSaveable { mutableStateOf(CalendarHeatmapLayer.VOLUME) }
    val month = state.selectedMonth
    val currentMonth = YearMonth.from(state.today)

    val monthDates = (1..month.lengthOfMonth()).map { month.atDay(it) }
    val dryDays = monthDates.count { date ->
        !date.isAfter(state.today) && state.recordsByDate[date]?.actualDrinks == 0
    }
    val drinkingDays = monthDates.count { date ->
        !date.isAfter(state.today) && (state.recordsByDate[date]?.actualDrinks ?: 0) > 0
    }
    val totalDrinks = monthDates.sumOf { date ->
        if (!date.isAfter(state.today)) state.recordsByDate[date]?.actualDrinks ?: 0 else 0
    }
    val plannedLoggedDays = monthDates.filter { date ->
        val rec = state.recordsByDate[date]
        !date.isAfter(state.today) && rec?.plannedDrinks != null && rec.actualDrinks != null
    }
    val planHitDays = plannedLoggedDays.count { date ->
        val rec = state.recordsByDate[date]!!
        (rec.actualDrinks ?: 0) <= (rec.plannedDrinks ?: 0)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "calendar_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onPreviousMonth) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous month",
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable(enabled = month != currentMonth, onClick = onResetToCurrentMonth)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = month.format(monthYearFormatter),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (month != currentMonth) {
                            Text(
                                text = "Tap for current month",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onNextMonth,
                        enabled = month.isBefore(currentMonth),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next month",
                        )
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val layers = CalendarHeatmapLayer.entries
                    layers.forEachIndexed { index, layer ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = layers.size,
                            ),
                            onClick = { activeLayer = layer },
                            selected = activeLayer == layer,
                        ) {
                            Text(text = layer.label, maxLines = 1)
                        }
                    }
                }
            }
        }

        item(key = "month_summary") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    MonthMetricColumn("Dry", dryDays.toString(), MaterialTheme.colorScheme.primary)
                    MonthMetricColumn("Drinking", drinkingDays.toString(), MaterialTheme.colorScheme.onSurface)
                    MonthMetricColumn("Drinks", totalDrinks.toString(), MaterialTheme.colorScheme.onSurface)
                    MonthMetricColumn(
                        label = "Plan Hit",
                        value = if (plannedLoggedDays.isNotEmpty()) "$planHitDays/${plannedLoggedDays.size}" else "—",
                        valueColor = if (plannedLoggedDays.isNotEmpty() && planHitDays == plannedLoggedDays.size) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }

        item(key = "calendar_grid") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WeekdayHeaderRow(weekStartDay = state.weekStartDay)

                    val gridCells = buildMonthGridCells(month, state.weekStartDay)
                    gridCells.chunked(7).forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            week.forEach { date ->
                                if (date == null) {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(0.92f),
                                    )
                                } else {
                                    val isFuture = date.isAfter(state.today)
                                    val isToday = date == state.today
                                    val record = state.recordsByDate[date]
                                    val recovery = state.recoveryByDate[date]
                                    CalendarDayCell(
                                        date = date,
                                        record = record,
                                        recovery = recovery,
                                        dryBaseline = state.allTimeDryBaseline,
                                        layer = activeLayer,
                                        isToday = isToday,
                                        isFuture = isFuture,
                                        onClick = { onDayClick(date) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    CalendarLegendRow(layer = activeLayer)

                    Text(
                        text = "Tap any day to inspect recovery metrics or edit drinks.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            color = valueColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WeekdayHeaderRow(weekStartDay: WeekStartDay) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        (0L..6L).forEach { offset ->
            val day = weekStartDay.dayOfWeek.plus(offset)
            Text(
                text = day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    record: DailyRecordEntity?,
    recovery: OvernightRecoveryEntity?,
    dryBaseline: RecoveryCohortSummary,
    layer: CalendarHeatmapLayer,
    isToday: Boolean,
    isFuture: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val actual = record?.actualDrinks
    val planned = record?.plannedDrinks
    val isOverPlan = planned != null && actual != null && actual > planned
    val isHighStrain = recovery != null && RecoveryStatsCalculator.isHighStrainNight(recovery, dryBaseline)
    val isElevatedStrain = recovery != null && RecoveryStatsCalculator.isElevatedStrainNight(recovery, dryBaseline)

    val (bgColor, contentColor, borderStroke) = resolveCellColors(
        layer = layer,
        actual = actual,
        planned = planned,
        isOverPlan = isOverPlan,
        hasRecovery = recovery != null,
        isHighStrain = isHighStrain,
        isElevatedStrain = isElevatedStrain,
        isToday = isToday,
        isFuture = isFuture,
    )

    val subLabel = if (isFuture) {
        null
    } else {
        when (layer) {
            CalendarHeatmapLayer.VOLUME,
            CalendarHeatmapLayer.PLAN -> actual?.toString()
            CalendarHeatmapLayer.RECOVERY -> {
                val hr = recovery?.sleepingHrAvgBpm
                val baseHr = dryBaseline.avgSleepingHrBpm
                when {
                    hr != null && baseHr != null -> {
                        val delta = (hr - baseHr).roundToInt()
                        if (delta >= 0) "+$delta" else "$delta"
                    }
                    recovery?.sleepDurationMinutes != null ->
                        String.format(Locale.getDefault(), "%.1fh", recovery.sleepDurationMinutes / 60.0)
                    else -> null
                }
            }
        }
    }

    val showDot = !isFuture && when (layer) {
        CalendarHeatmapLayer.VOLUME -> isOverPlan
        CalendarHeatmapLayer.PLAN -> isHighStrain
        CalendarHeatmapLayer.RECOVERY -> isOverPlan
    }

    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .aspectRatio(0.92f)
            .alpha(if (isFuture) 0.38f else 1f)
            .clip(shape)
            .background(bgColor)
            .then(
                if (borderStroke != null) {
                    Modifier.border(borderStroke, shape)
                } else {
                    Modifier
                },
            )
            .clickable(enabled = !isFuture, onClick = onClick)
            .padding(2.dp),
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(
                        if (actual != null && actual >= 10 && layer == CalendarHeatmapLayer.VOLUME) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    ),
            )
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = contentColor,
                maxLines = 1,
            )
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = contentColor.copy(alpha = 0.9f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun resolveCellColors(
    layer: CalendarHeatmapLayer,
    actual: Int?,
    planned: Int?,
    isOverPlan: Boolean,
    hasRecovery: Boolean,
    isHighStrain: Boolean,
    isElevatedStrain: Boolean,
    isToday: Boolean,
    isFuture: Boolean,
): Triple<Color, Color, BorderStroke?> {
    val scheme = MaterialTheme.colorScheme
    val baseBg: Color
    val baseContent: Color
    var extraBorder: BorderStroke? = null

    if (isFuture) {
        baseBg = scheme.surfaceContainerHigh
        baseContent = scheme.onSurfaceVariant
    } else {
        when (layer) {
            CalendarHeatmapLayer.VOLUME -> when {
                actual == null -> {
                    baseBg = scheme.surfaceContainerHigh
                    baseContent = scheme.onSurfaceVariant
                }
                actual == 0 -> {
                    baseBg = scheme.primaryContainer
                    baseContent = scheme.onPrimaryContainer
                }
                actual in 1..2 -> {
                    baseBg = scheme.tertiaryContainer
                    baseContent = scheme.onTertiaryContainer
                }
                actual in 3..5 -> {
                    baseBg = scheme.secondaryContainer
                    baseContent = scheme.onSecondaryContainer
                }
                actual in 6..9 -> {
                    baseBg = scheme.errorContainer
                    baseContent = scheme.onErrorContainer
                }
                else -> {
                    baseBg = scheme.error
                    baseContent = scheme.onError
                }
            }
            CalendarHeatmapLayer.PLAN -> when {
                isOverPlan -> {
                    baseBg = scheme.errorContainer
                    baseContent = scheme.onErrorContainer
                }
                planned != null && actual != null -> {
                    baseBg = scheme.primaryContainer
                    baseContent = scheme.onPrimaryContainer
                }
                actual != null -> {
                    baseBg = scheme.secondaryContainer
                    baseContent = scheme.onSecondaryContainer
                }
                planned != null -> {
                    baseBg = scheme.surfaceContainerHigh
                    baseContent = scheme.onSurface
                    extraBorder = BorderStroke(1.dp, scheme.outline)
                }
                else -> {
                    baseBg = scheme.surfaceContainerHigh
                    baseContent = scheme.onSurfaceVariant
                }
            }
            CalendarHeatmapLayer.RECOVERY -> when {
                !hasRecovery -> {
                    baseBg = scheme.surfaceContainerHigh
                    baseContent = scheme.onSurfaceVariant
                }
                isHighStrain -> {
                    baseBg = scheme.errorContainer
                    baseContent = scheme.onErrorContainer
                }
                isElevatedStrain -> {
                    baseBg = scheme.tertiaryContainer
                    baseContent = scheme.onTertiaryContainer
                }
                else -> {
                    baseBg = scheme.primaryContainer
                    baseContent = scheme.onPrimaryContainer
                }
            }
        }
    }

    val finalBorder = if (isToday) {
        BorderStroke(1.75.dp, scheme.primary)
    } else {
        extraBorder
    }
    return Triple(baseBg, baseContent, finalBorder)
}

@Composable
private fun CalendarLegendRow(layer: CalendarHeatmapLayer) {
    val scheme = MaterialTheme.colorScheme
    val items = when (layer) {
        CalendarHeatmapLayer.VOLUME -> listOf(
            scheme.primaryContainer to "Dry",
            scheme.tertiaryContainer to "1–2",
            scheme.secondaryContainer to "3–5",
            scheme.errorContainer to "6–9",
            scheme.error to "10+",
        )
        CalendarHeatmapLayer.PLAN -> listOf(
            scheme.primaryContainer to "On Plan",
            scheme.errorContainer to "Over",
            scheme.secondaryContainer to "Unplanned",
            scheme.surfaceContainerHigh to "Unlogged",
        )
        CalendarHeatmapLayer.RECOVERY -> listOf(
            scheme.primaryContainer to "Normal",
            scheme.tertiaryContainer to "+3 bpm",
            scheme.errorContainer to "High Strain",
            scheme.surfaceContainerHigh to "No Sync",
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (color, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun buildMonthGridCells(
    month: YearMonth,
    weekStartDay: WeekStartDay,
): List<LocalDate?> {
    val firstDay = month.atDay(1)
    val startOffset = (firstDay.dayOfWeek.value - weekStartDay.dayOfWeek.value + 7) % 7
    val cells = mutableListOf<LocalDate?>()
    repeat(startOffset) { cells.add(null) }
    for (day in 1..month.lengthOfMonth()) {
        cells.add(month.atDay(day))
    }
    while (cells.size % 7 != 0) {
        cells.add(null)
    }
    return cells
}
