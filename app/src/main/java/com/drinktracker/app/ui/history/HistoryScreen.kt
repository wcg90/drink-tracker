package com.drinktracker.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drinktracker.app.domain.HistoryTimeframe
import com.drinktracker.app.ui.share.GeminiAnalysisBottomSheet
import com.drinktracker.app.ui.share.GeminiPreviewDialog
import com.drinktracker.app.ui.share.GeminiShareLauncher
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onWeekClick: (LocalDate) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by rememberSaveable { mutableStateOf(HistoryTab.TRENDS) }
    var showGeminiSheet by remember { mutableStateOf(false) }
    var showGeminiPreview by remember { mutableStateOf(false) }
    var selectedDayDate by remember { mutableStateOf<LocalDate?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!state.hasAnyHistory) {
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
                    text = "No history yet",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "Log drinks, plan a week, or sync overnight recovery data to unlock trends, calendar heatmaps, and recovery insights.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
            HistoryTab.entries.forEach { tab ->
                Tab(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    text = { Text(text = tab.label, maxLines = 1) },
                )
            }
        }

        if (selectedTab != HistoryTab.CALENDAR) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                val options = HistoryTimeframe.entries
                options.forEachIndexed { index, timeframe ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = options.size,
                        ),
                        onClick = { viewModel.setTimeframe(timeframe) },
                        selected = state.timeframe == timeframe,
                    ) {
                        Text(text = timeframe.label, maxLines = 1)
                    }
                }
            }
        }

        when (selectedTab) {
            HistoryTab.TRENDS -> HistoryTrendsTab(
                state = state,
                onAnalyzeInGemini = {
                    GeminiShareLauncher.launchOrToast(context, state.geminiSummary)
                },
                onCustomizeGemini = { showGeminiSheet = true },
                modifier = Modifier.weight(1f),
            )
            HistoryTab.CALENDAR -> HistoryCalendarTab(
                state = state,
                onPreviousMonth = { viewModel.shiftMonth(-1) },
                onNextMonth = { viewModel.shiftMonth(1) },
                onResetToCurrentMonth = { viewModel.goToCurrentMonth() },
                onDayClick = { date -> selectedDayDate = date },
                modifier = Modifier.weight(1f),
            )
            HistoryTab.RECOVERY -> HistoryRecoveryTab(
                state = state,
                onSwitchToAllTime = { viewModel.setTimeframe(HistoryTimeframe.ALL_TIME) },
                modifier = Modifier.weight(1f),
            )
            HistoryTab.WEEKS -> HistoryWeeksTab(
                state = state,
                onWeekClick = onWeekClick,
                modifier = Modifier.weight(1f),
            )
        }
    }

    selectedDayDate?.let { date ->
        DayDetailBottomSheet(
            date = date,
            record = state.recordsByDate[date],
            recovery = state.recoveryByDate[date],
            dryBaseline = state.allTimeDryBaseline,
            onDismiss = { selectedDayDate = null },
            onSave = { actual, planned ->
                viewModel.setActualDrinks(date, actual)
                viewModel.setPlannedDrinks(date, planned)
                selectedDayDate = null
            },
        )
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
