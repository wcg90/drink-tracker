package com.drinktracker.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.data.repository.OvernightRecoveryRepository
import com.drinktracker.app.domain.GeminiAnalysisFormatter
import com.drinktracker.app.domain.GeminiAnalysisOptions
import com.drinktracker.app.domain.GeminiAnalysisPreset
import com.drinktracker.app.domain.GeminiAnalysisRange
import com.drinktracker.app.domain.GeminiAnalysisSummary
import com.drinktracker.app.domain.HistoryStats
import com.drinktracker.app.domain.HistoryStatsCalculator
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.domain.RecoveryReportFormatter
import com.drinktracker.app.domain.RecoveryStatsCalculator
import com.drinktracker.app.domain.RecoverySummaryStats
import com.drinktracker.app.domain.RecoveryTimelinePoint
import com.drinktracker.app.domain.WeekCalculator
import com.drinktracker.app.domain.WeekRecoverySummary
import com.drinktracker.app.domain.WeekSummary
import com.drinktracker.app.domain.WeeklyTrendPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.LocalDateTime

data class HistoryUiState(
    val completedWeeks: List<WeekSummary> = emptyList(),
    val stats: HistoryStats = HistoryStats(),
    val recentWeeklyTotals: List<WeeklyTrendPoint> = emptyList(),
    val recoveryStats: RecoverySummaryStats = RecoverySummaryStats(),
    val weekRecoveryByStart: Map<LocalDate, WeekRecoverySummary> = emptyMap(),
    val timelinePoints: List<RecoveryTimelinePoint> = emptyList(),
    val shareableReportText: String = "",
    val geminiOptions: GeminiAnalysisOptions = GeminiAnalysisOptions(),
    val geminiSummary: GeminiAnalysisSummary = GeminiAnalysisSummary(),
    val currentYear: Int = LocalDate.now().year,
)

class HistoryViewModel(
    dailyRecordRepository: DailyRecordRepository,
    overnightRecoveryRepository: OvernightRecoveryRepository,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val currentDateTime = MutableStateFlow(LocalDateTime.now())
    private val geminiOptions = MutableStateFlow(GeminiAnalysisOptions())

    val uiState: StateFlow<HistoryUiState> = combine(
        dailyRecordRepository.observeAll(),
        overnightRecoveryRepository.observeAll(),
        userPreferencesRepository.preferencesFlow,
        currentDateTime,
        geminiOptions,
    ) { records, recoveries, prefs, dateTime, selectedGeminiOptions ->
        val logicalToday = LogicalClock.logicalDate(dateTime, prefs.dayCutoffHour)
        val completedWeeks = WeekCalculator.buildCompletedWeeks(
            records = records,
            today = logicalToday,
            weekStartDay = prefs.weekStartDay,
        )
        val stats = HistoryStatsCalculator.calculate(
            records = records,
            completedWeeks = completedWeeks,
            today = logicalToday,
        )
        val recoveryByIso = recoveries.associateBy { it.date }
        val recoveryByLocalDate = recoveries.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { it to entity }
        }.toMap()
        val recoveryStats = RecoveryStatsCalculator.calculate(
            records = records,
            recoveryByDate = recoveryByIso,
        )
        val weekRecoveryByStart = completedWeeks.mapNotNull { week ->
            RecoveryStatsCalculator.summarizeWeek(week.weekStart, recoveryByLocalDate)
                ?.let { week.weekStart to it }
        }.toMap()
        val timelinePoints = RecoveryStatsCalculator.buildTimelinePoints(
            records = records,
            recoveryByDate = recoveryByIso,
            endDate = logicalToday,
            days = 30,
        )
        val shareableReportText = RecoveryReportFormatter.formatThirtyDaySummary(
            timeline = timelinePoints,
            stats = recoveryStats,
            historyStats = stats,
            today = logicalToday,
        )
        val geminiSummary = GeminiAnalysisFormatter.prepare(
            records = records,
            recoveryByDate = recoveryByIso,
            options = selectedGeminiOptions,
            today = logicalToday,
        )

        HistoryUiState(
            completedWeeks = completedWeeks,
            stats = stats,
            recentWeeklyTotals = stats.recentWeeklyTotals,
            recoveryStats = recoveryStats,
            weekRecoveryByStart = weekRecoveryByStart,
            timelinePoints = timelinePoints,
            shareableReportText = shareableReportText,
            geminiOptions = selectedGeminiOptions,
            geminiSummary = geminiSummary,
            currentYear = logicalToday.year,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState(),
    )

    fun refreshDate() {
        val now = LocalDateTime.now()
        if (currentDateTime.value != now) {
            currentDateTime.value = now
        }
    }

    fun setGeminiRange(range: GeminiAnalysisRange) {
        geminiOptions.value = geminiOptions.value.copy(range = range)
    }

    fun setGeminiPreset(preset: GeminiAnalysisPreset) {
        geminiOptions.value = geminiOptions.value.copy(preset = preset)
    }

    fun setGeminiIncludeRecovery(include: Boolean) {
        geminiOptions.value = geminiOptions.value.copy(includeRecoveryMetrics = include)
    }
}
