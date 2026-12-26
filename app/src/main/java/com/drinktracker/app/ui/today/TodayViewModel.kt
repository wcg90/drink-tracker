package com.drinktracker.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drinktracker.app.data.healthconnect.HealthConnectSyncManager
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.data.repository.OvernightRecoveryRepository
import com.drinktracker.app.domain.LastNightRecoverySummary
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.domain.RecoveryStatsCalculator
import com.drinktracker.app.domain.WeekCalculator
import com.drinktracker.app.domain.WeekSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class TodayUiState(
    val today: LocalDate = LocalDate.now(),
    val todayPlannedDrinks: Int? = null,
    val todayActualDrinks: Int? = null,
    val weekSummary: WeekSummary? = null,
    val lastNightRecovery: LastNightRecoverySummary? = null,
    val isInLateNightWindow: Boolean = false,
    val dayCutoffHour: Int = LogicalClock.DEFAULT_CUTOFF_HOUR,
)

class TodayViewModel(
    private val dailyRecordRepository: DailyRecordRepository,
    private val overnightRecoveryRepository: OvernightRecoveryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val healthConnectSyncManager: HealthConnectSyncManager,
    private val onWidgetStateInvalidated: suspend () -> Unit = {},
) : ViewModel() {

    private val currentDateTime = MutableStateFlow(LocalDateTime.now())

    init {
        triggerRecoveryAutoSyncIfStale()
    }

    val uiState: StateFlow<TodayUiState> = combine(
        currentDateTime,
        userPreferencesRepository.preferencesFlow,
        dailyRecordRepository.observeAll(),
        overnightRecoveryRepository.observeAll(),
    ) { dateTime, prefs, allRecords, allRecoveries ->
        val logicalToday = LogicalClock.logicalDate(dateTime, prefs.dayCutoffHour)
        val weekStart = WeekCalculator.weekStartFor(logicalToday, prefs.weekStartDay)
        val weekEnd = WeekCalculator.weekEndFor(weekStart)

        val recordsByDate = allRecords.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsed ->
                parsed to entity
            }
        }.toMap()
        val weekRecordsByDate = recordsByDate.filterKeys { date ->
            !date.isBefore(weekStart) && !date.isAfter(weekEnd)
        }
        val summary = WeekCalculator.summarizeWeek(weekStart, weekRecordsByDate)
        val todayRecord = recordsByDate[logicalToday]

        val recoveryByIso = allRecoveries.associateBy { it.date }
        val recoveryByDate = allRecoveries.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsed ->
                parsed to entity
            }
        }.toMap()
        val dryBaseline = RecoveryStatsCalculator.calculate(
            records = allRecords,
            recoveryByDate = recoveryByIso,
        ).dryNights
        val yesterday = logicalToday.minusDays(1)
        val lastNightRecovery = RecoveryStatsCalculator.buildLastNightSummary(
            yesterdayDate = yesterday,
            yesterdayRecord = recordsByDate[yesterday],
            yesterdayRecovery = recoveryByDate[yesterday],
            dryBaseline = dryBaseline,
            recordsByDate = recordsByDate,
        )

        TodayUiState(
            today = logicalToday,
            todayPlannedDrinks = todayRecord?.plannedDrinks,
            todayActualDrinks = todayRecord?.actualDrinks,
            weekSummary = summary,
            lastNightRecovery = lastNightRecovery,
            isInLateNightWindow = LogicalClock.isInLateNightWindow(dateTime, prefs.dayCutoffHour),
            dayCutoffHour = prefs.dayCutoffHour,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TodayUiState(),
    )

    fun refreshDate() {
        val now = LocalDateTime.now()
        if (currentDateTime.value != now) {
            currentDateTime.value = now
        }
        triggerRecoveryAutoSyncIfStale()
    }

    private fun triggerRecoveryAutoSyncIfStale() {
        viewModelScope.launch {
            val cutoffHour = userPreferencesRepository.preferencesFlow.first().dayCutoffHour
            val logicalToday = LogicalClock.logicalDate(LocalDateTime.now(), cutoffHour)
            val synced = healthConnectSyncManager.syncRecentRecoveryIfStale(
                recoveryRepository = overnightRecoveryRepository,
                logicalToday = logicalToday,
            )
            if (synced) {
                runCatching { onWidgetStateInvalidated() }
            }
        }
    }

    fun adjustTodayActual(delta: Int) {
        viewModelScope.launch {
            val cutoffHour = userPreferencesRepository.preferencesFlow.first().dayCutoffHour
            val targetDate = LogicalClock.logicalDate(LocalDateTime.now(), cutoffHour)
            dailyRecordRepository.adjustActualDrinks(targetDate, delta)
        }
    }

    fun logDryDay() {
        viewModelScope.launch {
            val cutoffHour = userPreferencesRepository.preferencesFlow.first().dayCutoffHour
            val targetDate = LogicalClock.logicalDate(LocalDateTime.now(), cutoffHour)
            dailyRecordRepository.setActualDrinks(targetDate, 0)
        }
    }
}
