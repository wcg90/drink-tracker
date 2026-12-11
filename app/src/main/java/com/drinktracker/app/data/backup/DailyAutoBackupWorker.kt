package com.drinktracker.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drinktracker.app.DrinkTrackerApplication
import com.drinktracker.app.domain.LogicalClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime

class DailyAutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DrinkTrackerApplication ?: return Result.success()
        val container = app.container
        val prefs = container.userPreferencesRepository.preferencesFlow.first()

        val uriString = prefs.autoBackupUri
        if (!prefs.autoBackupEnabled || uriString.isNullOrBlank()) {
            return Result.success()
        }

        val today = LogicalClock.logicalDate(LocalDateTime.now(), prefs.dayCutoffHour)
        if (prefs.healthConnectRecoverySyncEnabled &&
            container.healthConnectSyncManager.hasAnyRecoveryReadPermission() &&
            container.healthConnectSyncManager.hasBackgroundRecoveryReadPermission()
        ) {
            runCatching {
                container.healthConnectSyncManager.syncRecoveryRange(
                    startDate = today.minusDays(3),
                    endDate = today.minusDays(1),
                    recoveryRepository = container.overnightRecoveryRepository,
                )
            }
        }

        var isSecurityError = false
        var errorMessage: String? = null
        try {
            val targetUri = Uri.parse(uriString)
            container.backupManager.exportToUri(targetUri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            isSecurityError = true
            errorMessage = PERMISSION_EXPIRED_MESSAGE
        } catch (e: Exception) {
            errorMessage = e.message?.takeIf { it.isNotBlank() } ?: "Automatic backup failed."
        }

        return when (
            DailyAutoBackupPolicy.decideWorkerOutcome(
                isSecurityError = isSecurityError,
                isTransientError = errorMessage != null && !isSecurityError,
                runAttemptCount = runAttemptCount,
            )
        ) {
            DailyAutoBackupPolicy.AutoBackupWorkerDecision.SUCCESS -> {
                container.userPreferencesRepository.recordAutoBackupResult(
                    timestamp = System.currentTimeMillis(),
                    error = null,
                )
                container.dailyAutoBackupScheduler.syncSchedule(
                    enabled = true,
                    hasTargetUri = true,
                    hour = prefs.autoBackupHour,
                    minute = prefs.autoBackupMinute,
                    forceNextDay = true,
                )
                Result.success()
            }
            DailyAutoBackupPolicy.AutoBackupWorkerDecision.RETRY -> Result.retry()
            DailyAutoBackupPolicy.AutoBackupWorkerDecision.FAILURE_PERM_EXPIRED -> {
                container.userPreferencesRepository.recordAutoBackupResult(
                    timestamp = null,
                    error = PERMISSION_EXPIRED_MESSAGE,
                )
                Result.failure()
            }
            DailyAutoBackupPolicy.AutoBackupWorkerDecision.FAILURE_TRANSIENT_EXHAUSTED -> {
                container.userPreferencesRepository.recordAutoBackupResult(
                    timestamp = null,
                    error = errorMessage,
                )
                container.dailyAutoBackupScheduler.syncSchedule(
                    enabled = true,
                    hasTargetUri = true,
                    hour = prefs.autoBackupHour,
                    minute = prefs.autoBackupMinute,
                    forceNextDay = true,
                )
                Result.failure()
            }
        }
    }

    companion object {
        private const val PERMISSION_EXPIRED_MESSAGE =
            "Backup file access expired. Re-select your Drive file in Settings."
    }
}
