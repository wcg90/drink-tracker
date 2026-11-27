package com.drinktracker.app.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class ReminderScheduler(private val context: Context) {

    fun syncSchedule(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false,
    ) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val delayMillis = calculateInitialDelayMillis(
            hour = hour,
            minute = minute,
            forceNextDay = forceNextDay,
        )

        val workRequest = OneTimeWorkRequestBuilder<DailyReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            workRequest,
        )
    }

    private fun calculateInitialDelayMillis(
        hour: Int,
        minute: Int,
        forceNextDay: Boolean,
    ): Long {
        val now = ZonedDateTime.now()
        var target = now
            .withHour(hour.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)

        if (forceNextDay || !target.isAfter(now)) {
            target = target.plusDays(1)
        }

        return Duration.between(now, target).toMillis().coerceAtLeast(1_000L)
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "daily_drink_checkin_reminder"
    }
}
