package com.drinktracker.app.ui.weekplan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.domain.WeekCalculator
import com.drinktracker.app.domain.WeekSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class WeekPlanUiState(
    val weekOffset: Int = 0,
    val today: LocalDate = LocalDate.now(),
    val weekSummary: WeekSummary? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WeekPlanViewModel(
    private val dailyRecordRepository: DailyRecordRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val weekOffset = MutableStateFlow(0)
    private val currentDate = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<WeekPlanUiState> = combine(
        weekOffset,
        currentDate,
        userPreferencesRepository.preferencesFlow,
    ) { offset, today, prefs ->
        val currentWeekStart = WeekCalculator.weekStartFor(today, prefs.weekStartDay)
        val targetWeekStart = currentWeekStart.plusWeeks(offset.toLong())
        Triple(offset, today, targetWeekStart)
    }.flatMapLatest { (offset, today, weekStart) ->
        flow {
            dailyRecordRepository.autoPopulateWeekPlanIfEligible(
                weekStart = weekStart,
                today = today,
            )
            val weekEnd = WeekCalculator.weekEndFor(weekStart)
            emitAll(
                dailyRecordRepository.observeByDateRange(weekStart, weekEnd).map { records ->
                    val recordsByDate = records.mapNotNull { entity ->
                        runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsed ->
                            parsed to entity
                        }
                    }.toMap()
                    WeekPlanUiState(
                        weekOffset = offset,
                        today = today,
                        weekSummary = WeekCalculator.summarizeWeek(weekStart, recordsByDate),
                    )
                },
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WeekPlanUiState(),
    )

    fun refreshDate() {
        val now = LocalDate.now()
        if (currentDate.value != now) {
            currentDate.value = now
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
            val weekStartDay = userPreferencesRepository.preferencesFlow.first().weekStartDay
            val currentWeekStart = WeekCalculator.weekStartFor(currentDate.value, weekStartDay)
            weekOffset.value = ChronoUnit.WEEKS.between(currentWeekStart, targetWeekStart).toInt()
        }
    }

    fun adjustPlannedDrinks(date: LocalDate, delta: Int) {
        viewModelScope.launch {
            dailyRecordRepository.adjustPlannedDrinks(date, delta)
        }
    }

    fun setActualDrinks(date: LocalDate, actualDrinks: Int?) {
        viewModelScope.launch {
            dailyRecordRepository.setActualDrinks(date, actualDrinks)
        }
    }
}
