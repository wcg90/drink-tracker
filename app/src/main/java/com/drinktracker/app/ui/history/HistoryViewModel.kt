package com.drinktracker.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.preferences.WeekStartDay
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.data.repository.OvernightRecoveryRepository
import com.drinktracker.app.domain.DayOfWeekStat
import com.drinktracker.app.domain.GeminiAnalysisFormatter
import com.drinktracker.app.domain.GeminiAnalysisOptions
import com.drinktracker.app.domain.GeminiAnalysisPreset
import com.drinktracker.app.domain.GeminiAnalysisRange
import com.drinktracker.app.domain.GeminiAnalysisSummary
import com.drinktracker.app.domain.HistoryStats
import com.drinktracker.app.domain.HistoryStatsCalculator
import com.drinktracker.app.domain.HistoryTimeframe
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.domain.RecoveryCohortSummary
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
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class HistoryTab(val label: String) {
    TRENDS("Trends"),
    CALENDAR("Calendar"),
    RECOVERY("Recovery"),
    WEEKS("Weeks"),
}

data class HistoryUiState(
    val timeframe: HistoryTimeframe = HistoryTimeframe.DAYS_90,
    val selectedMonth: YearMonth = YearMonth.now(),
    val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    val today: LocalDate = LocalDate.now(),
    val completedWeeks: List<WeekSummary> = emptyList(),
    val hasAnyHistory: Boolean = false,
    val stats: HistoryStats = HistoryStats(),
    val recentWeeklyTotals: List<WeeklyTrendPoint> = emptyList(),
    val dayOfWeekStats: List<DayOfWeekStat> = emptyList(),
    val recordsByDate: Map<LocalDate, DailyRecordEntity> = emptyMap(),
    val recoveryByDate: Map<LocalDate, OvernightRecoveryEntity> = emptyMap(),
    val allTimeDryBaseline: RecoveryCohortSummary = RecoveryCohortSummary(),
    val recoveryStats: RecoverySummaryStats = RecoverySummaryStats(),
    val totalAllTimeRecoveryNights: Int = 0,
    val weekRecoveryByStart: Map<LocalDate, WeekRecoverySummary> = emptyMap(),
    val timelinePoints: List<RecoveryTimelinePoint> = emptyList(),
    val shareableReportText: String = "",
    val geminiOptions: GeminiAnalysisOptions = GeminiAnalysisOptions(),
    val geminiSummary: GeminiAnalysisSummary = GeminiAnalysisSummary(),
    val currentYear: Int = LocalDate.now().year,
)

class HistoryViewModel(
    private val dailyRecordRepository: DailyRecordRepository,
    overnightRecoveryRepository: OvernightRecoveryRepository,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val currentDateTime = MutableStateFlow(LocalDateTime.now())
    private val selectedTimeframe = MutableStateFlow(HistoryTimeframe.DAYS_90)
    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val geminiOptions = MutableStateFlow(GeminiAnalysisOptions())

    private val selectionFlow = combine(
        currentDateTime,
        selectedTimeframe,
        selectedMonth,
        geminiOptions,
    ) { dateTime, timeframe, month, gemini ->
        SelectionState(dateTime, timeframe, month, gemini)
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        dailyRecordRepository.observeAll(),
        overnightRecoveryRepository.observeAll(),
        userPreferencesRepository.preferencesFlow,
        selectionFlow,
    ) { records, recoveries, prefs, selection ->
        val logicalToday = LogicalClock.logicalDate(selection.dateTime, prefs.dayCutoffHour)
        val timeframe = selection.timeframe
        val allCompletedWeeks = WeekCalculator.buildCompletedWeeks(
            records = records,
            today = logicalToday,
            weekStartDay = prefs.weekStartDay,
        )
        val filteredCompletedWeeks = HistoryStatsCalculator.filterWeeksByTimeframe(
            completedWeeks = allCompletedWeeks,
            today = logicalToday,
            timeframe = timeframe,
        )
        val stats = HistoryStatsCalculator.calculate(
            records = records,
            completedWeeks = allCompletedWeeks,
            today = logicalToday,
            maxRecentWeeks = HistoryStatsCalculator.maxRecentWeeksFor(timeframe),
            timeframe = timeframe,
        )
        val dayOfWeekStats = HistoryStatsCalculator.calculateDayOfWeekStats(
            records = records,
            today = logicalToday,
            timeframe = timeframe,
            weekStartDay = prefs.weekStartDay,
        )

        val recordsByDate = records.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { it to entity }
        }.toMap()
        val recoveryByIso = recoveries.associateBy { it.date }
        val recoveryByLocalDate = recoveries.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { it to entity }
        }.toMap()

        val allTimeRecoveryStats = RecoveryStatsCalculator.calculate(
            records = records,
            recoveryByDate = recoveryByIso,
        )
        val recoveryStats = RecoveryStatsCalculator.calculate(
            records = records,
            recoveryByDate = recoveryByIso,
            timeframe = timeframe,
            today = logicalToday,
        )
        val weekRecoveryByStart = filteredCompletedWeeks.mapNotNull { week ->
            RecoveryStatsCalculator.summarizeWeek(week.weekStart, recoveryByLocalDate)
                ?.let { week.weekStart to it }
        }.toMap()

        val timelineDays = resolveTimelineDays(
            timeframe = timeframe,
            today = logicalToday,
            recordsByDate = recordsByDate,
            recoveryByDate = recoveryByLocalDate,
        )
        val timelinePoints = RecoveryStatsCalculator.buildTimelinePoints(
            records = records,
            recoveryByDate = recoveryByIso,
            endDate = logicalToday,
            days = timelineDays,
        )
        val windowLabel = when (timeframe) {
            HistoryTimeframe.DAYS_30 -> "30-Day"
            HistoryTimeframe.DAYS_90 -> "90-Day"
            HistoryTimeframe.ALL_TIME -> "All-Time"
        }
        val shareableReportText = RecoveryReportFormatter.formatSummary(
            timeline = timelinePoints,
            stats = recoveryStats,
            historyStats = stats,
            today = logicalToday,
            windowLabel = windowLabel,
        )
        val geminiSummary = GeminiAnalysisFormatter.prepare(
            records = records,
            recoveryByDate = recoveryByIso,
            options = selection.geminiOptions,
            today = logicalToday,
        )

        val hasAnyHistory = allCompletedWeeks.isNotEmpty() ||
            records.any { it.actualDrinks != null || it.plannedDrinks != null } ||
            recoveries.isNotEmpty()

        HistoryUiState(
            timeframe = timeframe,
            selectedMonth = selection.month,
            weekStartDay = prefs.weekStartDay,
            today = logicalToday,
            completedWeeks = filteredCompletedWeeks,
            hasAnyHistory = hasAnyHistory,
            stats = stats,
            recentWeeklyTotals = stats.recentWeeklyTotals,
            dayOfWeekStats = dayOfWeekStats,
            recordsByDate = recordsByDate,
            recoveryByDate = recoveryByLocalDate,
            allTimeDryBaseline = allTimeRecoveryStats.dryNights,
            recoveryStats = recoveryStats,
            totalAllTimeRecoveryNights = allTimeRecoveryStats.totalRecoveryNights,
            weekRecoveryByStart = weekRecoveryByStart,
            timelinePoints = timelinePoints,
            shareableReportText = shareableReportText,
            geminiOptions = selection.geminiOptions,
            geminiSummary = geminiSummary,
            currentYear = logicalToday.year,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState(),
    )

    private fun resolveTimelineDays(
        timeframe: HistoryTimeframe,
        today: LocalDate,
        recordsByDate: Map<LocalDate, DailyRecordEntity>,
        recoveryByDate: Map<LocalDate, OvernightRecoveryEntity>,
    ): Int = when (timeframe) {
        HistoryTimeframe.DAYS_30 -> 30
        HistoryTimeframe.DAYS_90 -> 90
        HistoryTimeframe.ALL_TIME -> {
            val earliestRecord = recordsByDate.keys.minOrNull()
            val earliestRecovery = recoveryByDate.keys.minOrNull()
            val earliest = listOfNotNull(earliestRecord, earliestRecovery).minOrNull()
            if (earliest == null) {
                30
            } else {
                val span = ChronoUnit.DAYS.between(earliest, today).toInt() + 1
                span.coerceIn(30, 180)
            }
        }
    }

    fun refreshDate() {
        val now = LocalDateTime.now()
        if (currentDateTime.value != now) {
            currentDateTime.value = now
        }
    }

    fun setTimeframe(timeframe: HistoryTimeframe) {
        selectedTimeframe.value = timeframe
        val mappedRange = when (timeframe) {
            HistoryTimeframe.DAYS_30 -> GeminiAnalysisRange.LAST_30_DAYS
            HistoryTimeframe.DAYS_90 -> GeminiAnalysisRange.LAST_90_DAYS
            HistoryTimeframe.ALL_TIME -> GeminiAnalysisRange.ALL_TIME
        }
        geminiOptions.value = geminiOptions.value.copy(range = mappedRange)
    }

    fun shiftMonth(deltaMonths: Long) {
        selectedMonth.value = selectedMonth.value.plusMonths(deltaMonths)
    }

    fun goToCurrentMonth() {
        selectedMonth.value = YearMonth.from(uiState.value.today)
    }

    fun setActualDrinks(date: LocalDate, actualDrinks: Int?) {
        viewModelScope.launch {
            dailyRecordRepository.setActualDrinks(date, actualDrinks)
        }
    }

    fun setPlannedDrinks(date: LocalDate, plannedDrinks: Int?) {
        viewModelScope.launch {
            dailyRecordRepository.setPlannedDrinks(date, plannedDrinks)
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

    private data class SelectionState(
        val dateTime: LocalDateTime,
        val timeframe: HistoryTimeframe,
        val month: YearMonth,
        val geminiOptions: GeminiAnalysisOptions,
    )
}
