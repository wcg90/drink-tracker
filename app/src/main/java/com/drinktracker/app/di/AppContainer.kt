package com.drinktracker.app.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.drinktracker.app.data.backup.BackupManager
import com.drinktracker.app.data.backup.DailyAutoBackupScheduler
import com.drinktracker.app.data.healthconnect.HealthConnectSyncManager
import com.drinktracker.app.data.healthconnect.HealthConnectSyncScheduler
import com.drinktracker.app.data.local.DrinkTrackerDatabase
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.data.repository.OvernightRecoveryRepository
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.notifications.NotificationHelper
import com.drinktracker.app.notifications.ReminderScheduler
import com.drinktracker.app.ui.history.HistoryViewModel
import com.drinktracker.app.ui.settings.SettingsViewModel
import com.drinktracker.app.ui.today.TodayViewModel
import com.drinktracker.app.ui.weekplan.WeekPlanViewModel
import com.drinktracker.app.widget.DrinkCountWidgetUpdater
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime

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

    val healthConnectSyncScheduler: HealthConnectSyncScheduler by lazy {
        HealthConnectSyncScheduler(
            context = appContext,
            userPreferencesRepository = userPreferencesRepository,
            healthConnectSyncManager = healthConnectSyncManager,
        )
    }

    private suspend fun logicalToday(): LocalDate {
        val cutoffHour = userPreferencesRepository.preferencesFlow.first().dayCutoffHour
        return LogicalClock.logicalDate(LocalDateTime.now(), cutoffHour)
    }

    val dailyRecordRepository: DailyRecordRepository by lazy {
        DailyRecordRepository(
            database = database,
            onActualDrinksChanged = { date, previousActual, newActual, updatedAt ->
                runCatching { DrinkCountWidgetUpdater.refreshAll(appContext) }
                if (date == logicalToday() && newActual != null) {
                    runCatching { NotificationHelper.cancelCheckInReminder(appContext) }
                }
                runCatching {
                    healthConnectSyncScheduler.scheduleDebouncedSync(
                        date = date,
                        previousActual = previousActual,
                        updatedAt = updatedAt,
                    )
                }
            },
            onPlannedDrinksChanged = {
                runCatching { DrinkCountWidgetUpdater.refreshAll(appContext) }
            },
        )
    }

    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(appContext)
    }

    val overnightRecoveryRepository: OvernightRecoveryRepository by lazy {
        OvernightRecoveryRepository(database = database)
    }

    val dailyAutoBackupScheduler: DailyAutoBackupScheduler by lazy {
        DailyAutoBackupScheduler(appContext)
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            context = appContext,
            dailyRecordRepository = dailyRecordRepository,
            overnightRecoveryRepository = overnightRecoveryRepository,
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
                            overnightRecoveryRepository = overnightRecoveryRepository,
                            userPreferencesRepository = userPreferencesRepository,
                            healthConnectSyncManager = healthConnectSyncManager,
                            onWidgetStateInvalidated = {
                                DrinkCountWidgetUpdater.refreshAll(appContext)
                            },
                        ) as T
                    }
                    modelClass.isAssignableFrom(WeekPlanViewModel::class.java) -> {
                        WeekPlanViewModel(
                            dailyRecordRepository = dailyRecordRepository,
                            overnightRecoveryRepository = overnightRecoveryRepository,
                            userPreferencesRepository = userPreferencesRepository,
                        ) as T
                    }
                    modelClass.isAssignableFrom(HistoryViewModel::class.java) -> {
                        HistoryViewModel(
                            dailyRecordRepository = dailyRecordRepository,
                            overnightRecoveryRepository = overnightRecoveryRepository,
                            userPreferencesRepository = userPreferencesRepository,
                        ) as T
                    }
                    modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
                        SettingsViewModel(
                            dailyRecordRepository = dailyRecordRepository,
                            overnightRecoveryRepository = overnightRecoveryRepository,
                            userPreferencesRepository = userPreferencesRepository,
                            reminderScheduler = reminderScheduler,
                            healthConnectSyncManager = healthConnectSyncManager,
                            healthConnectSyncScheduler = healthConnectSyncScheduler,
                            backupManager = backupManager,
                            dailyAutoBackupScheduler = dailyAutoBackupScheduler,
                            onDayCutoffChanged = {
                                DrinkCountWidgetUpdater.refreshAll(appContext)
                                DrinkCountWidgetUpdater.scheduleNextMidnightRefresh(appContext)
                            },
                            onWidgetStateInvalidated = {
                                DrinkCountWidgetUpdater.refreshAll(appContext)
                            },
                        ) as T
                    }
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}
