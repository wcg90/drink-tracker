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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class WeekPlanUiState(
    val weekOffset: Int = 0,
    val today: LocalDate = LocalDate.now(),
    val weekSummary: WeekSummary? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class WeekPlanViewModel(
    private val dailyRecordRepository: DailyRecordRepository,
    userPreferencesRepository: UserPreferencesRepository,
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
        val weekEnd = WeekCalculator.weekEndFor(weekStart)
        dailyRecordRepository.observeByDateRange(weekStart, weekEnd)
            .combine(MutableStateFlow(Triple(offset, today, weekStart))) { records, (off, todayDate, start) ->
                val recordsByDate = records.mapNotNull { entity ->
                    runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsed ->
                        parsed to entity
                    }
                }.toMap()
                WeekPlanUiState(
                    weekOffset = off,
                    today = todayDate,
                    weekSummary = WeekCalculator.summarizeWeek(start, recordsByDate),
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
