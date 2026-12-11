package com.drinktracker.app.ui.weekplan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.data.repository.OvernightRecoveryRepository
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.domain.RecoveryCohortSummary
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
import java.time.temporal.ChronoUnit

data class WeekPlanUiState(
    val weekOffset: Int = 0,
    val today: LocalDate = LocalDate.now(),
    val weekSummary: WeekSummary? = null,
    val dryRecoveryBaseline: RecoveryCohortSummary = RecoveryCohortSummary(),
)

class WeekPlanViewModel(
    private val dailyRecordRepository: DailyRecordRepository,
    private val overnightRecoveryRepository: OvernightRecoveryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val weekOffset = MutableStateFlow(0)
    private val currentDateTime = MutableStateFlow(LocalDateTime.now())

    val uiState: StateFlow<WeekPlanUiState> = combine(
        weekOffset,
        currentDateTime,
        userPreferencesRepository.preferencesFlow,
        dailyRecordRepository.observeAll(),
        overnightRecoveryRepository.observeAll(),
    ) { offset, dateTime, prefs, allRecords, allRecoveries ->
        val logicalToday = LogicalClock.logicalDate(dateTime, prefs.dayCutoffHour)
        val currentWeekStart = WeekCalculator.weekStartFor(logicalToday, prefs.weekStartDay)
        val targetWeekStart = currentWeekStart.plusWeeks(offset.toLong())
        val weekEnd = WeekCalculator.weekEndFor(targetWeekStart)

        dailyRecordRepository.autoPopulateWeekPlanIfEligible(
            weekStart = targetWeekStart,
            today = logicalToday,
        )

        val recordsByDate = allRecords.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsed ->
                parsed to entity
            }
        }.toMap()
        val weekRecordsByDate = recordsByDate.filterKeys { date ->
            !date.isBefore(targetWeekStart) && !date.isAfter(weekEnd)
        }
        val recoveryByIso = allRecoveries.associateBy { it.date }
        val recoveryByDate = allRecoveries.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsed ->
                parsed to entity
            }
        }.toMap()
        val weekRecoveryByDate = recoveryByDate.filterKeys { date ->
            !date.isBefore(targetWeekStart) && !date.isAfter(weekEnd)
        }
        val dryBaseline = RecoveryStatsCalculator.calculate(
            records = allRecords,
            recoveryByDate = recoveryByIso,
        ).dryNights

        WeekPlanUiState(
            weekOffset = offset,
            today = logicalToday,
            weekSummary = WeekCalculator.summarizeWeek(
                weekStart = targetWeekStart,
                recordsByDate = weekRecordsByDate,
                recoveryByDate = weekRecoveryByDate,
            ),
            dryRecoveryBaseline = dryBaseline,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WeekPlanUiState(),
    )

    fun refreshDate() {
        val now = LocalDateTime.now()
        if (currentDateTime.value != now) {
            currentDateTime.value = now
        }
    }

    fun shiftWeek(delta: Int) {
        weekOffset.value += delta
    }

    fun goToCurrentWeek() {
        weekOffset.value = 0
    }

    fun jumpToWeek(targetWeekStart: LocalDate) {
        viewModelScope.launch {
            val prefs = userPreferencesRepository.preferencesFlow.first()
            val logicalToday = LogicalClock.logicalDate(currentDateTime.value, prefs.dayCutoffHour)
            val currentWeekStart = WeekCalculator.weekStartFor(logicalToday, prefs.weekStartDay)
            weekOffset.value = ChronoUnit.WEEKS.between(currentWeekStart, targetWeekStart).toInt()
        }
    }

    fun adjustPlannedDrinks(date: LocalDate, delta: Int) {
        viewModelScope.launch {
            dailyRecordRepository.adjustPlannedDrinks(date, delta)
        }
    }

    fun setPlannedDrinks(date: LocalDate, plannedDrinks: Int?) {
        viewModelScope.launch {
            dailyRecordRepository.setPlannedDrinks(date, plannedDrinks)
        }
    }

    fun setActualDrinks(date: LocalDate, actualDrinks: Int?) {
        viewModelScope.launch {
            dailyRecordRepository.setActualDrinks(date, actualDrinks)
        }
    }
}
