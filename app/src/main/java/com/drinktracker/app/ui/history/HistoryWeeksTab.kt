package com.drinktracker.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drinktracker.app.domain.WeekCalculator
import com.drinktracker.app.domain.WeekRecoverySummary
import com.drinktracker.app.domain.WeekSummary
import com.drinktracker.app.domain.WeekTargetStatus
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun HistoryWeeksTab(
    state: HistoryUiState,
    onWeekClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.completedWeeks.isEmpty()) {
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
                    style = MaterialTheme.typography.titleMedium,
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
                    weekRecovery.avgRemSleepPct?.let {
                        add("${it.roundToInt()}% REM")
                    }
                    weekRecovery.avgSleepingHrBpm?.let {
                        add("${it.roundToInt()} bpm HR")
                    }
                    weekRecovery.avgRestingHrBpm?.let {
                        add("${it.roundToInt()} RHR")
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
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
)
