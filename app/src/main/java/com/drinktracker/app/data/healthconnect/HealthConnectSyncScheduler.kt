package com.drinktracker.app.data.healthconnect

import android.content.Context
import android.content.SharedPreferences
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

object HealthConnectSyncPolicy {
    const val UNIQUE_WORK_NAME = "health_connect_debounced_sync"
    const val DEBOUNCE_DELAY_MINUTES = 3L
    const val MAX_RETRY_ATTEMPTS = 3

    enum class WorkerEligibility {
        ELIGIBLE,
        SKIP_UNAVAILABLE,
        SKIP_DISABLED,
        SKIP_NO_PERMISSION,
    }

    enum class WorkerResultDecision {
        SUCCESS,
        RETRY,
        FAILURE,
    }

    fun shouldSchedule(
        isAvailable: Boolean,
        syncEnabled: Boolean,
        hasPermission: Boolean,
    ): Boolean {
        return evaluateWorkerEligibility(
            isAvailable = isAvailable,
            syncEnabled = syncEnabled,
            hasPermission = hasPermission,
        ) == WorkerEligibility.ELIGIBLE
    }

    fun evaluateWorkerEligibility(
        isAvailable: Boolean,
        syncEnabled: Boolean,
        hasPermission: Boolean,
    ): WorkerEligibility {
        return when {
            !isAvailable -> WorkerEligibility.SKIP_UNAVAILABLE
            !syncEnabled -> WorkerEligibility.SKIP_DISABLED
            !hasPermission -> WorkerEligibility.SKIP_NO_PERMISSION
            else -> WorkerEligibility.ELIGIBLE
        }
    }

    fun mergePreviousActual(existingMax: Int?, newPrevious: Int?): Int? {
        return when {
            existingMax == null -> newPrevious
            newPrevious == null -> existingMax
            else -> maxOf(existingMax, newPrevious)
        }
    }

    fun decideWorkerResult(
        hadTransientFailure: Boolean,
        runAttemptCount: Int,
    ): WorkerResultDecision {
        return when {
            !hadTransientFailure -> WorkerResultDecision.SUCCESS
            runAttemptCount >= MAX_RETRY_ATTEMPTS -> WorkerResultDecision.FAILURE
            else -> WorkerResultDecision.RETRY
        }
    }
}

data class PendingHealthConnectSyncEntry(
    val date: LocalDate,
    val maxPreviousActual: Int?,
    val lastChangedAt: Long,
)

interface PendingHealthConnectSyncStore {
    fun recordChange(date: LocalDate, previousActual: Int?, changedAt: Long)
    fun getAll(): List<PendingHealthConnectSyncEntry>
    fun removeIfUnchanged(date: LocalDate, expectedLastChangedAt: Long)
    fun clear()
}

interface HealthConnectWorkEnqueuer {
    fun enqueueDebounced(uniqueWorkName: String, delayMinutes: Long)
    fun cancel(uniqueWorkName: String)
}

class SharedPreferencesPendingHealthConnectSyncStore(
    context: Context,
) : PendingHealthConnectSyncStore {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    @Synchronized
    override fun recordChange(date: LocalDate, previousActual: Int?, changedAt: Long) {
        val key = date.toString()
        val existing = prefs.getString(key, null)?.let { decode(date, it) }
        val mergedMaxPrevious = HealthConnectSyncPolicy.mergePreviousActual(
            existingMax = existing?.maxPreviousActual,
            newPrevious = previousActual,
        )
        val effectiveChangedAt = maxOf(existing?.lastChangedAt ?: Long.MIN_VALUE, changedAt)
        prefs.edit()
            .putString(key, encode(mergedMaxPrevious, effectiveChangedAt))
            .apply()
    }

    @Synchronized
    override fun getAll(): List<PendingHealthConnectSyncEntry> {
        return prefs.all.entries.mapNotNull { (key, rawValue) ->
            val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: return@mapNotNull null
            val encoded = rawValue as? String ?: return@mapNotNull null
            decode(date, encoded)
        }.sortedBy { it.date }
    }

    @Synchronized
    override fun removeIfUnchanged(date: LocalDate, expectedLastChangedAt: Long) {
        val key = date.toString()
        val existing = prefs.getString(key, null)?.let { decode(date, it) } ?: return
        if (existing.lastChangedAt == expectedLastChangedAt) {
            prefs.edit().remove(key).apply()
        }
    }

    @Synchronized
    override fun clear() {
        prefs.edit().clear().apply()
    }

    private fun encode(maxPreviousActual: Int?, lastChangedAt: Long): String {
        val prevPart = maxPreviousActual?.toString() ?: ""
        return "$prevPart|$lastChangedAt"
    }

    private fun decode(date: LocalDate, encoded: String): PendingHealthConnectSyncEntry? {
        val parts = encoded.split('|')
        if (parts.size != 2) return null
        val maxPrev = if (parts[0].isEmpty()) null else parts[0].toIntOrNull()
        val changedAt = parts[1].toLongOrNull() ?: return null
        return PendingHealthConnectSyncEntry(
            date = date,
            maxPreviousActual = maxPrev,
            lastChangedAt = changedAt,
        )
    }

    companion object {
        private const val PREFS_NAME = "health_connect_pending_sync"
    }
}

class WorkManagerHealthConnectEnqueuer(
    private val context: Context,
) : HealthConnectWorkEnqueuer {

    override fun enqueueDebounced(uniqueWorkName: String, delayMinutes: Long) {
        val request = OneTimeWorkRequestBuilder<HealthConnectSyncWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            uniqueWorkName,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancel(uniqueWorkName: String) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(uniqueWorkName)
    }
}

class HealthConnectSyncScheduler(
    private val isEligible: suspend () -> Boolean,
    private val pendingStore: PendingHealthConnectSyncStore,
    private val workEnqueuer: HealthConnectWorkEnqueuer,
) {

    constructor(
        context: Context,
        userPreferencesRepository: UserPreferencesRepository,
        healthConnectSyncManager: HealthConnectSyncManager,
    ) : this(
        isEligible = {
            val syncEnabled = userPreferencesRepository.preferencesFlow.first().healthConnectSyncEnabled
            HealthConnectSyncPolicy.shouldSchedule(
                isAvailable = healthConnectSyncManager.isAvailable(),
                syncEnabled = syncEnabled,
                hasPermission = healthConnectSyncManager.hasWritePermission(),
            )
        },
        pendingStore = SharedPreferencesPendingHealthConnectSyncStore(context),
        workEnqueuer = WorkManagerHealthConnectEnqueuer(context),
    )

    suspend fun scheduleDebouncedSync(
        date: LocalDate,
        previousActual: Int?,
        updatedAt: Long,
    ): Boolean {
        if (!isEligible()) {
            return false
        }
        pendingStore.recordChange(
            date = date,
            previousActual = previousActual,
            changedAt = updatedAt,
        )
        workEnqueuer.enqueueDebounced(
            uniqueWorkName = HealthConnectSyncPolicy.UNIQUE_WORK_NAME,
            delayMinutes = HealthConnectSyncPolicy.DEBOUNCE_DELAY_MINUTES,
        )
        return true
    }

    fun getPendingEntries(): List<PendingHealthConnectSyncEntry> {
        return pendingStore.getAll()
    }

    fun markEntrySynced(date: LocalDate, expectedLastChangedAt: Long) {
        pendingStore.removeIfUnchanged(date, expectedLastChangedAt)
    }

    fun cancelPending() {
        pendingStore.clear()
        workEnqueuer.cancel(HealthConnectSyncPolicy.UNIQUE_WORK_NAME)
    }
}
