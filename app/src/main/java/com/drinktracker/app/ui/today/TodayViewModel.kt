package com.drinktracker.app.ui.today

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

data class TodayUiState(
    val today: LocalDate = LocalDate.now(),
    val todayPlannedDrinks: Int? = null,
    val todayActualDrinks: Int? = null,
    val weekSummary: WeekSummary? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val dailyRecordRepository: DailyRecordRepository,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val currentDate = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<TodayUiState> = combine(
        currentDate,
        userPreferencesRepository.preferencesFlow,
    ) { date, prefs ->
        val weekStart = WeekCalculator.weekStartFor(date, prefs.weekStartDay)
        val weekEnd = WeekCalculator.weekEndFor(weekStart)
        Triple(date, weekStart, weekEnd)
    }.flatMapLatest { (date, weekStart, weekEnd) ->
        dailyRecordRepository.observeByDateRange(weekStart, weekEnd)
            .combine(MutableStateFlow(Triple(date, weekStart, weekEnd))) { records, (todayDate, start, _) ->
                val recordsByDate = records.mapNotNull { entity ->
                    runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { parsed ->
                        parsed to entity
                    }
                }.toMap()
                val summary = WeekCalculator.summarizeWeek(start, recordsByDate)
                val todayRecord = recordsByDate[todayDate]
                TodayUiState(
                    today = todayDate,
                    todayPlannedDrinks = todayRecord?.plannedDrinks,
                    todayActualDrinks = todayRecord?.actualDrinks,
                    weekSummary = summary,
                )
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TodayUiState(),
    )

    fun refreshDate() {
        val now = LocalDate.now()
        if (currentDate.value != now) {
            currentDate.value = now
        }
    }

    fun adjustTodayActual(delta: Int) {
        val targetDate = currentDate.value
        viewModelScope.launch {
            dailyRecordRepository.adjustActualDrinks(targetDate, delta)
        }
    }

    fun logDryDay() {
        val targetDate = currentDate.value
        viewModelScope.launch {
            dailyRecordRepository.setActualDrinks(targetDate, 0)
        }
    }
}
