package com.drinktracker.app.data.healthconnect

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drinktracker.app.DrinkTrackerApplication
import kotlinx.coroutines.flow.first

class HealthConnectSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DrinkTrackerApplication ?: return Result.success()
        val container = app.container

        val syncEnabled = container.userPreferencesRepository.preferencesFlow
            .first()
            .healthConnectSyncEnabled
        val eligibility = HealthConnectSyncPolicy.evaluateWorkerEligibility(
            isAvailable = container.healthConnectSyncManager.isAvailable(),
            syncEnabled = syncEnabled,
            hasPermission = container.healthConnectSyncManager.hasWritePermission(),
        )
        if (eligibility != HealthConnectSyncPolicy.WorkerEligibility.ELIGIBLE) {
            return Result.success()
        }

        val pendingEntries = container.healthConnectSyncScheduler.getPendingEntries()
        if (pendingEntries.isEmpty()) {
            return Result.success()
        }

        var hadTransientFailure = false
        for (entry in pendingEntries) {
            val latest = container.dailyRecordRepository.getByDate(entry.date)
            val outcome = container.healthConnectSyncManager.syncDayWithOutcome(
                date = entry.date,
                previousActual = entry.maxPreviousActual,
                newActual = latest?.actualDrinks,
                updatedAt = latest?.updatedAt ?: entry.lastChangedAt,
            )
            when (outcome) {
                HealthConnectSyncOutcome.SYNCED,
                HealthConnectSyncOutcome.SKIPPED,
                -> container.healthConnectSyncScheduler.markEntrySynced(
                    date = entry.date,
                    expectedLastChangedAt = entry.lastChangedAt,
                )
                HealthConnectSyncOutcome.TRANSIENT_FAILURE -> hadTransientFailure = true
            }
        }

        return when (
            HealthConnectSyncPolicy.decideWorkerResult(
                hadTransientFailure = hadTransientFailure,
                runAttemptCount = runAttemptCount,
            )
        ) {
            HealthConnectSyncPolicy.WorkerResultDecision.SUCCESS -> Result.success()
            HealthConnectSyncPolicy.WorkerResultDecision.RETRY -> Result.retry()
            HealthConnectSyncPolicy.WorkerResultDecision.FAILURE -> Result.failure()
        }
    }
}
