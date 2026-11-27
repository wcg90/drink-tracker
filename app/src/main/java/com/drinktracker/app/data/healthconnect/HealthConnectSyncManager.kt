package com.drinktracker.app.data.healthconnect

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.LocalTimeRangeFilter
import android.health.connect.RecordIdFilter
import android.health.connect.datatypes.AlcoholConsumptionRecord
import android.health.connect.datatypes.Metadata
import android.os.Build
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class HealthConnectStatus {
    UNAVAILABLE,
    NOT_CONNECTED,
    CONNECTED,
}

class HealthConnectSyncManager(
    private val context: Context,
    private val userPreferencesRepository: UserPreferencesRepository,
) {

    fun isAvailable(): Boolean {
        return Build.VERSION.SDK_INT >= MIN_ALCOHOL_RECORD_API && getManager() != null
    }

    fun hasWritePermission(): Boolean {
        if (!isAvailable()) return false
        return ContextCompat.checkSelfPermission(
            context,
            WRITE_ALCOHOL_CONSUMPTION_PERMISSION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun checkStatus(): HealthConnectStatus {
        return when {
            !isAvailable() -> HealthConnectStatus.UNAVAILABLE
            hasWritePermission() -> HealthConnectStatus.CONNECTED
            else -> HealthConnectStatus.NOT_CONNECTED
        }
    }

    fun createManagePermissionsIntent(): Intent {
        return Intent(ACTION_MANAGE_HEALTH_PERMISSIONS).apply {
            putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
        }
    }

    suspend fun syncDay(
        date: LocalDate,
        previousActual: Int?,
        newActual: Int?,
        updatedAt: Long,
    ): Boolean {
        return runCatching {
            withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                if (Build.VERSION.SDK_INT < MIN_ALCOHOL_RECORD_API) return@withTimeoutOrNull false
                val syncEnabled = userPreferencesRepository.preferencesFlow.first().healthConnectSyncEnabled
                val operation = HealthConnectSyncPlanner.plan(
                    date = date,
                    previousActual = previousActual,
                    newActual = newActual,
                    updatedAt = updatedAt,
                    syncEnabled = syncEnabled,
                    hasPermission = hasWritePermission(),
                )
                if (operation is HealthConnectSyncOperation.NoOp) return@withTimeoutOrNull false
                executeOnApi37(operation)
                true
            } ?: false
        }.getOrDefault(false)
    }

    @RequiresApi(MIN_ALCOHOL_RECORD_API)
    private fun getManager(): HealthConnectManager? {
        return if (Build.VERSION.SDK_INT >= MIN_ALCOHOL_RECORD_API) {
            context.getSystemService(HealthConnectManager::class.java)
        } else {
            null
        }
    }

    @RequiresApi(MIN_ALCOHOL_RECORD_API)
    private suspend fun executeOnApi37(operation: HealthConnectSyncOperation) {
        val manager = getManager() ?: return
        val executor = Dispatchers.IO.asExecutor()

        when (operation) {
            HealthConnectSyncOperation.NoOp -> Unit
            is HealthConnectSyncOperation.UpsertAndPrune -> {
                val records = operation.upsertClientRecordIds.map { clientId ->
                    val metadata = Metadata.Builder()
                        .setClientRecordId(clientId)
                        .setClientRecordVersion(operation.clientRecordVersion)
                        .setRecordingMethod(Metadata.RECORDING_METHOD_MANUAL_ENTRY)
                        .build()
                    AlcoholConsumptionRecord.Builder(
                        metadata,
                        operation.date,
                        AlcoholConsumptionRecord.ALCOHOL_CONSUMPTION_BEVERAGE_TYPE_OTHER,
                    ).build()
                }
                awaitOutcome { receiver ->
                    manager.insertRecords(records, executor, receiver)
                }

                if (operation.deleteClientRecordIds.isNotEmpty()) {
                    val filters = operation.deleteClientRecordIds.map { clientId ->
                        RecordIdFilter.fromClientRecordId(AlcoholConsumptionRecord::class.java, clientId)
                    }
                    awaitOutcome { receiver ->
                        manager.deleteRecords(filters, executor, receiver)
                    }
                }
            }
            is HealthConnectSyncOperation.DeleteDay -> {
                val filters = operation.deleteClientRecordIds.map { clientId ->
                    RecordIdFilter.fromClientRecordId(AlcoholConsumptionRecord::class.java, clientId)
                }
                runCatching {
                    awaitOutcome { receiver ->
                        manager.deleteRecords(filters, executor, receiver)
                    }
                }
                val timeRangeFilter = LocalTimeRangeFilter.Builder()
                    .setStartTime(operation.date.atStartOfDay())
                    .setEndTime(operation.date.plusDays(1).atStartOfDay())
                    .build()
                runCatching {
                    awaitOutcome { receiver ->
                        manager.deleteRecords(
                            AlcoholConsumptionRecord::class.java,
                            timeRangeFilter,
                            executor,
                            receiver,
                        )
                    }
                }
            }
        }
    }

    @RequiresApi(MIN_ALCOHOL_RECORD_API)
    private suspend fun <T> awaitOutcome(
        block: (OutcomeReceiver<T, HealthConnectException>) -> Unit,
    ): T = suspendCancellableCoroutine { continuation ->
        val receiver = object : OutcomeReceiver<T, HealthConnectException> {
            override fun onResult(result: T) {
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            }

            override fun onError(error: HealthConnectException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(error)
                }
            }
        }
        block(receiver)
    }

    companion object {
        const val MIN_ALCOHOL_RECORD_API = 37
        const val WRITE_ALCOHOL_CONSUMPTION_PERMISSION =
            "android.permission.health.WRITE_ALCOHOL_CONSUMPTION"
        private const val ACTION_MANAGE_HEALTH_PERMISSIONS =
            "android.health.connect.action.MANAGE_HEALTH_PERMISSIONS"
        const val SYNC_TIMEOUT_MS = 5_000L
    }
}
