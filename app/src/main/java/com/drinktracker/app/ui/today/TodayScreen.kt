package com.drinktracker.app.ui.today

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drinktracker.app.domain.WeekCalculator
import com.drinktracker.app.domain.WeekSummary
import com.drinktracker.app.ui.components.LargeDrinkStepper
import java.time.format.DateTimeFormatter
import java.util.Locale

private val todayDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())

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

        TodayLoggingCard(
            state = state,
            onDecrement = { viewModel.adjustTodayActual(-1) },
            onIncrement = { viewModel.adjustTodayActual(1) },
            onLogDryDay = { viewModel.logDryDay() },
        )
    }
}

@Composable
private fun WeeklySummaryCard(summary: WeekSummary) {
    val isOverPlan = summary.plannedDaysCount > 0 && summary.totalActualDrinks > summary.totalPlannedDrinks
    val progress = when {
        summary.totalPlannedDrinks > 0 ->
            (summary.totalActualDrinks.toFloat() / summary.totalPlannedDrinks.toFloat()).coerceIn(0f, 1f)
        summary.totalActualDrinks > 0 -> 1f
        else -> 0f
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = if (isOverPlan) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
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
private fun TodayLoggingCard(
    state: TodayUiState,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onLogDryDay: () -> Unit,
) {
    val actual = state.todayActualDrinks
    val targetLabel = when (state.todayPlannedDrinks) {
        null -> "Not planned"
        0 -> "Dry Day (0)"
        else -> "Planned: ${state.todayPlannedDrinks}"
    }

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
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (state.todayPlannedDrinks == 0) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                ) {
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.todayPlannedDrinks == 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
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

            if (actual == null) {
                Spacer(modifier = Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = onLogDryDay,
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
