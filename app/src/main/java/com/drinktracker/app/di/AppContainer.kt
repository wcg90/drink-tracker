package com.drinktracker.app.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.drinktracker.app.data.local.DrinkTrackerDatabase
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.notifications.ReminderScheduler
import com.drinktracker.app.ui.history.HistoryViewModel
import com.drinktracker.app.ui.settings.SettingsViewModel
import com.drinktracker.app.ui.today.TodayViewModel
import com.drinktracker.app.ui.weekplan.WeekPlanViewModel
import com.drinktracker.app.widget.DrinkCountWidgetUpdater

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: DrinkTrackerDatabase by lazy {
        DrinkTrackerDatabase.create(appContext)
    }

    val dailyRecordRepository: DailyRecordRepository by lazy {
        DailyRecordRepository(
            database = database,
            onTodayActualChanged = { DrinkCountWidgetUpdater.refreshAll(appContext) },
        )
    }

    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(appContext)
    }

    val viewModelFactory: ViewModelProvider.Factory by lazy {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(TodayViewModel::class.java) -> {
                        TodayViewModel(
                            dailyRecordRepository = dailyRecordRepository,
                            userPreferencesRepository = userPreferencesRepository,
                        ) as T
                    }
                    modelClass.isAssignableFrom(WeekPlanViewModel::class.java) -> {
                        WeekPlanViewModel(
                            dailyRecordRepository = dailyRecordRepository,
                            userPreferencesRepository = userPreferencesRepository,
                        ) as T
                    }
                    modelClass.isAssignableFrom(HistoryViewModel::class.java) -> {
                        HistoryViewModel(
                            dailyRecordRepository = dailyRecordRepository,
                            userPreferencesRepository = userPreferencesRepository,
                        ) as T
                    }
                    modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
                        SettingsViewModel(
                            userPreferencesRepository = userPreferencesRepository,
                            reminderScheduler = reminderScheduler,
                        ) as T
                    }
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}
