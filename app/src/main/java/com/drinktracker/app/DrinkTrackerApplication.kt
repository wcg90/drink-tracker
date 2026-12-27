package com.drinktracker.app

import android.app.Application
import com.drinktracker.app.di.AppContainer
import com.drinktracker.app.feedback.LocalCrashReporter
import com.drinktracker.app.notifications.NotificationHelper
import com.drinktracker.app.widget.DrinkCountWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DrinkTrackerApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        LocalCrashReporter.install(this)
        container = AppContainer(this)
        NotificationHelper.createNotificationChannel(this)

        applicationScope.launch {
            val prefs = container.userPreferencesRepository.preferencesFlow.first()
            container.reminderScheduler.syncSchedule(
                enabled = prefs.reminderEnabled,
                hour = prefs.reminderHour,
                minute = prefs.reminderMinute,
            )
            container.dailyAutoBackupScheduler.syncSchedule(
                enabled = prefs.autoBackupEnabled,
                hasTargetUri = !prefs.autoBackupUri.isNullOrBlank(),
                hour = prefs.autoBackupHour,
                minute = prefs.autoBackupMinute,
            )
            runCatching { DrinkCountWidgetUpdater.refreshAll(this@DrinkTrackerApplication) }
            runCatching { DrinkCountWidgetUpdater.scheduleNextMidnightRefresh(this@DrinkTrackerApplication) }
        }
    }
}
