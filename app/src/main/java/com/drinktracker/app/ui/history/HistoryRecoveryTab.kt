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
internal fun HistoryRecoveryTab(
    state: HistoryUiState,
    onSwitchToAllTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.recoveryStats.totalRecoveryNights == 0) {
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
                if (state.totalAllTimeRecoveryNights > 0) {
                    Text(
                        text = "No recovery nights in this window",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Switch to All Time to see your ${state.totalAllTimeRecoveryNights} synced recovery nights.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onSwitchToAllTime) {
                        Text("Show All Time")
                    }
                } else {
                    Text(
                        text = "No recovery data yet",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Enable Import Overnight Recovery in Settings to correlate sleep stages, HR, RHR, and HRV with your drinking logs.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "history_recovery_summary") {
            OvernightRecoverySummaryCard(recoveryStats = state.recoveryStats)
        }

        val consecutive = state.recoveryStats.consecutiveStats
        if (consecutive.consecutiveDrinkingBuckets.isNotEmpty() ||
            consecutive.dryBounceBackBuckets.isNotEmpty()
        ) {
            item(key = "history_consecutive_strain") {
                ConsecutiveStrainCard(consecutiveStats = consecutive)
            }
        }

        item(key = "history_recovery_charts") {
            RecoveryTrendCard(
                timelinePoints = state.timelinePoints,
                dryBaseline = state.recoveryStats.dryNights,
                timeframe = state.timeframe,
                shareableReportText = state.shareableReportText,
            )
        }
    }
}
