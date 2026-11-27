package com.drinktracker.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.domain.WeekCalculator
import com.drinktracker.app.domain.WeekSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class HistoryUiState(
    val completedWeeks: List<WeekSummary> = emptyList(),
)

class HistoryViewModel(
    dailyRecordRepository: DailyRecordRepository,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val currentDate = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<HistoryUiState> = combine(
        dailyRecordRepository.observeAll(),
        userPreferencesRepository.preferencesFlow,
        currentDate,
    ) { records, prefs, today ->
        HistoryUiState(
            completedWeeks = WeekCalculator.buildCompletedWeeks(
                records = records,
                today = today,
                weekStartDay = prefs.weekStartDay,
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState(),
    )

    fun refreshDate() {
        val now = LocalDate.now()
        if (currentDate.value != now) {
            currentDate.value = now
        }
    }
}
