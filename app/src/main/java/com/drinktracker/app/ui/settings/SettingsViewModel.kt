package com.drinktracker.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drinktracker.app.data.preferences.UserPreferences
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.preferences.WeekStartDay
import com.drinktracker.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = userPreferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UserPreferences(),
        )

    fun setWeekStartDay(weekStartDay: WeekStartDay) {
        viewModelScope.launch {
            userPreferencesRepository.setWeekStartDay(weekStartDay)
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setReminderEnabled(enabled)
            val current = userPreferencesRepository.preferencesFlow.first()
            reminderScheduler.syncSchedule(
                enabled = enabled,
                hour = current.reminderHour,
                minute = current.reminderMinute,
            )
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setReminderTime(hour, minute)
            val current = userPreferencesRepository.preferencesFlow.first()
            if (current.reminderEnabled) {
                reminderScheduler.syncSchedule(
                    enabled = true,
                    hour = hour,
                    minute = minute,
                )
            }
        }
    }
}
