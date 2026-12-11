package com.drinktracker.app.data.healthconnect

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.HealthPermissions
import android.health.connect.LocalTimeRangeFilter
import android.health.connect.ReadRecordsRequestUsingFilters
import android.health.connect.RecordIdFilter
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.AlcoholConsumptionRecord
import android.health.connect.datatypes.HeartRateRecord
import android.health.connect.datatypes.HeartRateVariabilityRmssdRecord
import android.health.connect.datatypes.Metadata
import android.health.connect.datatypes.Record
import android.health.connect.datatypes.RespiratoryRateRecord
import android.health.connect.datatypes.RestingHeartRateRecord
import android.health.connect.datatypes.SleepSessionRecord
import android.os.Build
import android.os.OutcomeReceiver
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.OvernightRecoveryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class HealthConnectStatus {
    UNAVAILABLE,
    NOT_CONNECTED,
    CONNECTED,
}

enum class HealthConnectSyncOutcome {
    SYNCED,
    SKIPPED,
    TRANSIENT_FAILURE,
}

class HealthConnectSyncManager(
    private val context: Context,
    private val userPreferencesRepository: UserPreferencesRepository,
) {

    fun isAvailable(): Boolean {
        return Build.VERSION.SDK_INT >= MIN_ALCOHOL_RECORD_API && getManager() != null
    }

    fun isRecoveryReadAvailable(): Boolean {
        return Build.VERSION.SDK_INT >= MIN_RECOVERY_READ_API && getManagerApi34() != null
    }

    fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            permission,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasWritePermission(): Boolean {
        if (!isAvailable()) return false
        return hasPermission(WRITE_ALCOHOL_CONSUMPTION_PERMISSION)
    }

    fun hasAnyRecoveryReadPermission(): Boolean {
        if (!isRecoveryReadAvailable()) return false
        return METRIC_RECOVERY_READ_PERMISSIONS.any(::hasPermission)
    }

    fun hasAllCoreRecoveryReadPermissions(): Boolean {
        if (!isRecoveryReadAvailable()) return false
        return CORE_RECOVERY_READ_PERMISSIONS.all(::hasPermission)
    }

    fun hasBackgroundRecoveryReadPermission(): Boolean {
        if (!isRecoveryReadAvailable()) return false
        return hasPermission(READ_BACKGROUND_PERMISSION)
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
        replaceExistingDay: Boolean = false,
    ): Boolean {
        return syncDayWithOutcome(
            date = date,
            previousActual = previousActual,
            newActual = newActual,
            updatedAt = updatedAt,
            replaceExistingDay = replaceExistingDay,
        ) == HealthConnectSyncOutcome.SYNCED
    }

    suspend fun syncDayWithOutcome(
        date: LocalDate,
        previousActual: Int?,
        newActual: Int?,
        updatedAt: Long,
        replaceExistingDay: Boolean = false,
    ): HealthConnectSyncOutcome {
        if (Build.VERSION.SDK_INT < MIN_ALCOHOL_RECORD_API || !isAvailable()) {
            return HealthConnectSyncOutcome.SKIPPED
        }
        val syncEnabled = try {
            userPreferencesRepository.preferencesFlow.first().healthConnectSyncEnabled
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return HealthConnectSyncOutcome.TRANSIENT_FAILURE
        }
        val operation = HealthConnectSyncPlanner.plan(
            date = date,
            previousActual = previousActual,
            newActual = newActual,
            updatedAt = updatedAt,
            syncEnabled = syncEnabled,
            hasPermission = hasWritePermission(),
            replaceExistingDay = replaceExistingDay,
        )
        if (operation is HealthConnectSyncOperation.NoOp) {
            return HealthConnectSyncOutcome.SKIPPED
        }
        return try {
            val completed = withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                executeOnApi37(operation)
                true
            }
            if (completed == true) {
                HealthConnectSyncOutcome.SYNCED
            } else {
                HealthConnectSyncOutcome.TRANSIENT_FAILURE
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            HealthConnectSyncOutcome.TRANSIENT_FAILURE
        }
    }

    suspend fun syncRecentRecoveryIfStale(
        recoveryRepository: OvernightRecoveryRepository,
        logicalToday: LocalDate,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val prefs = try {
            userPreferencesRepository.preferencesFlow.first()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return false
        }
        if (!prefs.healthConnectRecoverySyncEnabled ||
            !isRecoveryReadAvailable() ||
            !hasAnyRecoveryReadPermission()
        ) {
            return false
        }

        val yesterday = logicalToday.minusDays(1)
        val yesterdayMissing = recoveryRepository.getByDate(yesterday) == null
        val minIntervalMs = if (yesterdayMissing) {
            FOREGROUND_STALE_MISSING_YESTERDAY_MS
        } else {
            FOREGROUND_STALE_INTERVAL_MS
        }
        val lastSync = prefs.lastRecoverySyncAt
        if (lastSync != null && (nowMillis - lastSync) < minIntervalMs) {
            return false
        }

        return try {
            syncRecoveryRange(
                startDate = logicalToday.minusDays(3),
                endDate = yesterday,
                recoveryRepository = recoveryRepository,
            )
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun syncRecoveryRange(
        startDate: LocalDate,
        endDate: LocalDate,
        recoveryRepository: OvernightRecoveryRepository,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Int {
        if (endDate.isBefore(startDate)) return 0
        val records = readRecoveryForDateRange(
            startDrinkDate = startDate,
            endDrinkDate = endDate,
            zoneId = zoneId,
        )
        if (records.isNotEmpty()) {
            recoveryRepository.upsertAllInTransaction(records)
        }
        userPreferencesRepository.setLastRecoverySyncAt(System.currentTimeMillis())
        return records.size
    }

    suspend fun readRecoveryForDateRange(
        startDrinkDate: LocalDate,
        endDrinkDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<OvernightRecoveryEntity> {
        if (Build.VERSION.SDK_INT < MIN_RECOVERY_READ_API ||
            !isRecoveryReadAvailable() ||
            !hasAnyRecoveryReadPermission() ||
            endDrinkDate.isBefore(startDrinkDate)
        ) {
            return emptyList()
        }
        return readRecoveryApi34(startDrinkDate, endDrinkDate, zoneId)
    }

    @RequiresApi(MIN_RECOVERY_READ_API)
    private suspend fun readRecoveryApi34(
        startDrinkDate: LocalDate,
        endDrinkDate: LocalDate,
        zoneId: ZoneId,
    ): List<OvernightRecoveryEntity> {
        val manager = getManagerApi34() ?: return emptyList()
        val windowStart = startDrinkDate.atTime(15, 0).atZone(zoneId).toInstant()
        val windowEnd = endDrinkDate.plusDays(1).atTime(15, 0).atZone(zoneId).toInstant()

        val sleepSessions = if (hasPermission(READ_SLEEP_PERMISSION)) {
            runCatching {
                readAllRecords(manager, SleepSessionRecord::class.java, windowStart, windowEnd)
            }.onFailure {
                Log.w(TAG, "Failed reading SleepSessionRecord from Health Connect", it)
            }.getOrDefault(emptyList()).map { record ->
                val startOff = record.startZoneOffset ?: zoneId.rules.getOffset(record.startTime)
                val endOff = record.endZoneOffset ?: zoneId.rules.getOffset(record.endTime)
                SleepSessionInput(
                    startTime = record.startTime,
                    startOffset = startOff,
                    endTime = record.endTime,
                    endOffset = endOff,
                    sourcePackage = record.metadata.dataOrigin.packageName.orEmpty(),
                    stages = record.stages.map { stage ->
                        SleepStageInput(
                            startTime = stage.startTime,
                            endTime = stage.endTime,
                            type = mapSleepStageType(stage.type),
                        )
                    },
                )
            }
        } else {
            emptyList()
        }

        val hrSamples = if (hasPermission(READ_HEART_RATE_PERMISSION) && sleepSessions.isNotEmpty()) {
            val overnightByDate = linkedMapOf<LocalDate, MutableList<SleepSessionInput>>()
            var cursor = startDrinkDate
            while (!cursor.isAfter(endDrinkDate)) {
                val matched = sleepSessions.filter {
                    HealthConnectRecoveryAggregator.isOvernightSessionForDrinkDate(it, cursor)
                }
                val selected = HealthConnectRecoveryAggregator.selectSleepSourceSessions(matched)
                if (selected.isNotEmpty()) {
                    overnightByDate[cursor] = selected.toMutableList()
                }
                cursor = cursor.plusDays(1)
            }

            val collected = ArrayList<HeartRateSampleInput>()
            for ((_, nightSessions) in overnightByDate) {
                val minStart = nightSessions.minOf { it.startTime }
                val maxEnd = nightSessions.maxOf { it.endTime }
                val hrRecords = runCatching {
                    readAllRecords(manager, HeartRateRecord::class.java, minStart, maxEnd)
                }.onFailure {
                    Log.w(TAG, "Failed reading HeartRateRecord from Health Connect", it)
                }.getOrDefault(emptyList())
                for (hrRecord in hrRecords) {
                    val pkg = hrRecord.metadata.dataOrigin.packageName.orEmpty()
                    for (sample in hrRecord.samples) {
                        collected.add(
                            HeartRateSampleInput(
                                time = sample.time,
                                bpm = sample.beatsPerMinute,
                                sourcePackage = pkg,
                            ),
                        )
                    }
                }
            }
            collected
        } else {
            emptyList()
        }

        val rhrRecords = if (hasPermission(READ_RESTING_HEART_RATE_PERMISSION)) {
            runCatching {
                readAllRecords(manager, RestingHeartRateRecord::class.java, windowStart, windowEnd)
            }.onFailure {
                Log.w(TAG, "Failed reading RestingHeartRateRecord from Health Connect", it)
            }.getOrDefault(emptyList()).map { record ->
                InstantMetricInput(
                    time = record.time,
                    offset = record.zoneOffset ?: zoneId.rules.getOffset(record.time),
                    value = record.beatsPerMinute.toDouble(),
                    sourcePackage = record.metadata.dataOrigin.packageName.orEmpty(),
                )
            }
        } else {
            emptyList()
        }

        val hrvRecords = if (hasPermission(READ_HRV_PERMISSION)) {
            runCatching {
                readAllRecords(manager, HeartRateVariabilityRmssdRecord::class.java, windowStart, windowEnd)
            }.onFailure {
                Log.w(TAG, "Failed reading HeartRateVariabilityRmssdRecord from Health Connect", it)
            }.getOrDefault(emptyList()).map { record ->
                InstantMetricInput(
                    time = record.time,
                    offset = record.zoneOffset ?: zoneId.rules.getOffset(record.time),
                    value = record.heartRateVariabilityMillis,
                    sourcePackage = record.metadata.dataOrigin.packageName.orEmpty(),
                )
            }
        } else {
            emptyList()
        }

        val respRecords = if (hasPermission(READ_RESPIRATORY_RATE_PERMISSION)) {
            runCatching {
                readAllRecords(manager, RespiratoryRateRecord::class.java, windowStart, windowEnd)
            }.onFailure {
                Log.w(TAG, "Failed reading RespiratoryRateRecord from Health Connect", it)
            }.getOrDefault(emptyList()).map { record ->
                InstantMetricInput(
                    time = record.time,
                    offset = record.zoneOffset ?: zoneId.rules.getOffset(record.time),
                    value = record.rate,
                    sourcePackage = record.metadata.dataOrigin.packageName.orEmpty(),
                )
            }
        } else {
            emptyList()
        }

        val syncedAt = System.currentTimeMillis()
        val aggregated = ArrayList<OvernightRecoveryEntity>()
        var dateCursor = startDrinkDate
        while (!dateCursor.isAfter(endDrinkDate)) {
            val entity = HealthConnectRecoveryAggregator.aggregateForDate(
                drinkDate = dateCursor,
                sleepSessions = sleepSessions,
                hrSamples = hrSamples,
                rhrRecords = rhrRecords,
                hrvRecords = hrvRecords,
                respRecords = respRecords,
                syncedAt = syncedAt,
            )
            if (entity != null) {
                aggregated.add(entity)
            }
            dateCursor = dateCursor.plusDays(1)
        }
        return aggregated
    }

    @RequiresApi(MIN_RECOVERY_READ_API)
    private fun mapSleepStageType(stageType: Int): Int {
        return when (stageType) {
            SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING ->
                HealthConnectRecoveryAggregator.STAGE_TYPE_SLEEPING
            SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_LIGHT ->
                HealthConnectRecoveryAggregator.STAGE_TYPE_SLEEPING_LIGHT
            SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_DEEP ->
                HealthConnectRecoveryAggregator.STAGE_TYPE_SLEEPING_DEEP
            SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_REM ->
                HealthConnectRecoveryAggregator.STAGE_TYPE_SLEEPING_REM
            else -> HealthConnectRecoveryAggregator.STAGE_TYPE_OTHER
        }
    }

    @RequiresApi(MIN_RECOVERY_READ_API)
    private suspend fun <T : Record> readAllRecords(
        manager: HealthConnectManager,
        recordClass: Class<T>,
        startTime: Instant,
        endTime: Instant,
    ): List<T> {
        val executor = Dispatchers.IO.asExecutor()
        val timeFilter = TimeInstantRangeFilter.Builder()
            .setStartTime(startTime)
            .setEndTime(endTime)
            .build()
        val results = ArrayList<T>()
        var pageToken: Long? = null
        var pagesRead = 0
        while (pagesRead < MAX_READ_PAGES) {
            val builder = ReadRecordsRequestUsingFilters.Builder(recordClass)
                .setTimeRangeFilter(timeFilter)
                .setPageSize(READ_PAGE_SIZE)
            if (pageToken == null) {
                builder.setAscending(true)
            } else {
                builder.setPageToken(pageToken)
            }
            val response = awaitOutcome { receiver ->
                manager.readRecords(builder.build(), executor, receiver)
            }
            results.addAll(response.records)
            pagesRead += 1
            val nextToken = response.nextPageToken
            if (nextToken <= 0L || nextToken == pageToken) {
                break
            }
            pageToken = nextToken
        }
        return results
    }

    @RequiresApi(MIN_RECOVERY_READ_API)
    private fun getManagerApi34(): HealthConnectManager? {
        return if (Build.VERSION.SDK_INT >= MIN_RECOVERY_READ_API) {
            context.getSystemService(HealthConnectManager::class.java)
        } else {
            null
        }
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
                if (operation.replaceExistingDay) {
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

    @RequiresApi(MIN_RECOVERY_READ_API)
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
        const val MIN_RECOVERY_READ_API = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        const val WRITE_ALCOHOL_CONSUMPTION_PERMISSION =
            "android.permission.health.WRITE_ALCOHOL_CONSUMPTION"
        const val READ_SLEEP_PERMISSION = HealthPermissions.READ_SLEEP
        const val READ_HEART_RATE_PERMISSION = HealthPermissions.READ_HEART_RATE
        const val READ_RESTING_HEART_RATE_PERMISSION = HealthPermissions.READ_RESTING_HEART_RATE
        const val READ_HRV_PERMISSION = HealthPermissions.READ_HEART_RATE_VARIABILITY
        const val READ_RESPIRATORY_RATE_PERMISSION = HealthPermissions.READ_RESPIRATORY_RATE
        const val READ_BACKGROUND_PERMISSION = HealthPermissions.READ_HEALTH_DATA_IN_BACKGROUND
        const val READ_HISTORY_PERMISSION = HealthPermissions.READ_HEALTH_DATA_HISTORY

        val METRIC_RECOVERY_READ_PERMISSIONS = arrayOf(
            READ_SLEEP_PERMISSION,
            READ_HEART_RATE_PERMISSION,
            READ_RESTING_HEART_RATE_PERMISSION,
            READ_HRV_PERMISSION,
            READ_RESPIRATORY_RATE_PERMISSION,
        )

        val CORE_RECOVERY_READ_PERMISSIONS = arrayOf(
            READ_SLEEP_PERMISSION,
            READ_HEART_RATE_PERMISSION,
            READ_RESTING_HEART_RATE_PERMISSION,
            READ_HRV_PERMISSION,
        )

        val ALL_RECOVERY_READ_PERMISSIONS = arrayOf(
            READ_SLEEP_PERMISSION,
            READ_HEART_RATE_PERMISSION,
            READ_RESTING_HEART_RATE_PERMISSION,
            READ_HRV_PERMISSION,
            READ_RESPIRATORY_RATE_PERMISSION,
            READ_BACKGROUND_PERMISSION,
            READ_HISTORY_PERMISSION,
        )

        private const val TAG = "HealthConnectSync"
        private const val ACTION_MANAGE_HEALTH_PERMISSIONS =
            "android.health.connect.action.MANAGE_HEALTH_PERMISSIONS"
        const val SYNC_TIMEOUT_MS = 5_000L
        private const val READ_PAGE_SIZE = 1000
        private const val MAX_READ_PAGES = 50
        private const val FOREGROUND_STALE_MISSING_YESTERDAY_MS = 15L * 60L * 1000L
        private const val FOREGROUND_STALE_INTERVAL_MS = 2L * 60L * 60L * 1000L
    }
}
