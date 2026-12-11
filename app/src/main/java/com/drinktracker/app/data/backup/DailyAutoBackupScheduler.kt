package com.drinktracker.app.data.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object DailyAutoBackupPolicy {
    const val UNIQUE_WORK_NAME = "daily_auto_backup_work"
    const val MAX_RETRY_ATTEMPTS = 3
    private const val MIN_DELAY_MILLIS = 1_000L

    enum class AutoBackupWorkerDecision {
        SUCCESS,
        RETRY,
        FAILURE_PERM_EXPIRED,
        FAILURE_TRANSIENT_EXHAUSTED,
    }

    fun calculateInitialDelayMillis(
        now: ZonedDateTime,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false,
    ): Long {
        var target = now
            .withHour(hour.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)

        if (forceNextDay || !target.isAfter(now)) {
            target = target.plusDays(1)
        }

        return Duration.between(now, target).toMillis().coerceAtLeast(MIN_DELAY_MILLIS)
    }

    fun decideWorkerOutcome(
        isSecurityError: Boolean,
        isTransientError: Boolean,
        runAttemptCount: Int,
    ): AutoBackupWorkerDecision {
        return when {
            isSecurityError -> AutoBackupWorkerDecision.FAILURE_PERM_EXPIRED
            !isTransientError -> AutoBackupWorkerDecision.SUCCESS
            runAttemptCount >= MAX_RETRY_ATTEMPTS -> AutoBackupWorkerDecision.FAILURE_TRANSIENT_EXHAUSTED
            else -> AutoBackupWorkerDecision.RETRY
        }
    }
}

class DailyAutoBackupScheduler(private val context: Context) {

    fun syncSchedule(
        enabled: Boolean,
        hasTargetUri: Boolean,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false,
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled || !hasTargetUri) {
            workManager.cancelUniqueWork(DailyAutoBackupPolicy.UNIQUE_WORK_NAME)
            return
        }

        val delayMillis = DailyAutoBackupPolicy.calculateInitialDelayMillis(
            now = ZonedDateTime.now(),
            hour = hour,
            minute = minute,
            forceNextDay = forceNextDay,
        )

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DailyAutoBackupWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniqueWork(
            DailyAutoBackupPolicy.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
