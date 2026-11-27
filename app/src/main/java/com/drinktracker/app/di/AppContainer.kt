package com.drinktracker.app.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.drinktracker.app.data.backup.BackupManager
import com.drinktracker.app.data.healthconnect.HealthConnectSyncManager
import com.drinktracker.app.data.local.DrinkTrackerDatabase
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.notifications.ReminderScheduler
import com.drinktracker.app.ui.history.HistoryViewModel
import com.drinktracker.app.ui.settings.SettingsViewModel
import com.drinktracker.app.ui.today.TodayViewModel
import com.drinktracker.app.ui.weekplan.WeekPlanViewModel
import com.drinktracker.app.widget.DrinkCountWidgetUpdater
import java.time.LocalDate

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: DrinkTrackerDatabase by lazy {
        DrinkTrackerDatabase.create(appContext)
    }

    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val healthConnectSyncManager: HealthConnectSyncManager by lazy {
        HealthConnectSyncManager(
            context = appContext,
            userPreferencesRepository = userPreferencesRepository,
        )
    }

    val dailyRecordRepository: DailyRecordRepository by lazy {
        DailyRecordRepository(
            database = database,
            onActualDrinksChanged = { date, previousActual, newActual, updatedAt ->
                if (date == LocalDate.now()) {
                    runCatching { DrinkCountWidgetUpdater.refreshAll(appContext) }
                }
                healthConnectSyncManager.syncDay(
                    date = date,
                    previousActual = previousActual,
                    newActual = newActual,
                    updatedAt = updatedAt,
                )
            },
        )
    }

    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(appContext)
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            context = appContext,
            dailyRecordRepository = dailyRecordRepository,
            userPreferencesRepository = userPreferencesRepository,
            reminderScheduler = reminderScheduler,
        )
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
                            dailyRecordRepository = dailyRecordRepository,
                            userPreferencesRepository = userPreferencesRepository,
                            reminderScheduler = reminderScheduler,
                            healthConnectSyncManager = healthConnectSyncManager,
                            backupManager = backupManager,
                        ) as T
                    }
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}
