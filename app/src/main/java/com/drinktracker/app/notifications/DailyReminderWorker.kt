package com.drinktracker.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drinktracker.app.DrinkTrackerApplication
import kotlinx.coroutines.flow.first
import java.time.LocalDate

class DailyReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DrinkTrackerApplication ?: return Result.success()
        val container = app.container

        val prefs = container.userPreferencesRepository.preferencesFlow.first()
        if (!prefs.reminderEnabled) {
            return Result.success()
        }

        val todayRecord = container.dailyRecordRepository.getByDate(LocalDate.now())
        if (todayRecord?.actualDrinks == null) {
            NotificationHelper.showCheckInReminder(applicationContext)
        }

        container.reminderScheduler.syncSchedule(
            enabled = true,
            hour = prefs.reminderHour,
            minute = prefs.reminderMinute,
            forceNextDay = true,
        )

        return Result.success()
    }
}
