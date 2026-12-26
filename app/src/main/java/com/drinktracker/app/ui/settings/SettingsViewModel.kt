package com.drinktracker.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drinktracker.app.data.backup.BackupManager
import com.drinktracker.app.data.backup.BackupPayload
import com.drinktracker.app.data.backup.DailyAutoBackupScheduler
import com.drinktracker.app.data.healthconnect.HealthConnectStatus
import com.drinktracker.app.data.healthconnect.HealthConnectSyncManager
import com.drinktracker.app.data.healthconnect.HealthConnectSyncScheduler
import com.drinktracker.app.data.preferences.UserPreferences
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.preferences.WeekStartDay
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.data.repository.OvernightRecoveryRepository
import com.drinktracker.app.domain.GeminiAnalysisFormatter
import com.drinktracker.app.domain.GeminiAnalysisOptions
import com.drinktracker.app.domain.GeminiAnalysisPreset
import com.drinktracker.app.domain.GeminiAnalysisRange
import com.drinktracker.app.domain.GeminiAnalysisSummary
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class BulkSyncUiState(
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
)

data class RecoverySyncUiState(
    val available: Boolean = false,
    val hasAnyPermission: Boolean = false,
    val hasAllCorePermissions: Boolean = false,
    val hasBackgroundPermission: Boolean = false,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
)

data class BackupUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val pendingRestore: BackupPayload? = null,
)

class SettingsViewModel(
    private val dailyRecordRepository: DailyRecordRepository,
    private val overnightRecoveryRepository: OvernightRecoveryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
    private val healthConnectSyncManager: HealthConnectSyncManager,
    private val healthConnectSyncScheduler: HealthConnectSyncScheduler,
    private val backupManager: BackupManager,
    private val dailyAutoBackupScheduler: DailyAutoBackupScheduler,
    private val onDayCutoffChanged: suspend () -> Unit = {},
    private val onWidgetStateInvalidated: suspend () -> Unit = {},
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = userPreferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UserPreferences(),
        )

    private val _healthConnectStatus = MutableStateFlow(healthConnectSyncManager.checkStatus())
    val healthConnectStatus: StateFlow<HealthConnectStatus> = _healthConnectStatus.asStateFlow()

    private val _recoverySyncState = MutableStateFlow(buildRecoveryReadState())
    val recoverySyncState: StateFlow<RecoverySyncUiState> = _recoverySyncState.asStateFlow()

    private val _bulkSyncState = MutableStateFlow(BulkSyncUiState())
    val bulkSyncState: StateFlow<BulkSyncUiState> = _bulkSyncState.asStateFlow()

    private val _backupState = MutableStateFlow(BackupUiState())
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    private val currentDateTime = MutableStateFlow(LocalDateTime.now())

    private val _geminiAnalysisOptions = MutableStateFlow(GeminiAnalysisOptions())
    val geminiAnalysisOptions: StateFlow<GeminiAnalysisOptions> = _geminiAnalysisOptions.asStateFlow()

    val geminiAnalysisSummary: StateFlow<GeminiAnalysisSummary> = combine(
        dailyRecordRepository.observeAll(),
        overnightRecoveryRepository.observeAll(),
        userPreferencesRepository.preferencesFlow,
        currentDateTime,
        _geminiAnalysisOptions,
    ) { records, recoveries, prefs, dateTime, options ->
        val logicalToday = LogicalClock.logicalDate(dateTime, prefs.dayCutoffHour)
        val recoveryByDate = recoveries.associateBy { it.date }
        GeminiAnalysisFormatter.prepare(
            records = records,
            recoveryByDate = recoveryByDate,
            options = options,
            today = logicalToday,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = GeminiAnalysisSummary(),
    )

    fun refreshDate() {
        val now = LocalDateTime.now()
        if (currentDateTime.value != now) {
            currentDateTime.value = now
        }
    }

    fun setGeminiRange(range: GeminiAnalysisRange) {
        _geminiAnalysisOptions.value = _geminiAnalysisOptions.value.copy(range = range)
    }

    fun setGeminiPreset(preset: GeminiAnalysisPreset) {
        _geminiAnalysisOptions.value = _geminiAnalysisOptions.value.copy(preset = preset)
    }

    fun setGeminiIncludeRecovery(include: Boolean) {
        _geminiAnalysisOptions.value = _geminiAnalysisOptions.value.copy(
            includeRecoveryMetrics = include,
        )
    }

    fun refreshHealthConnectStatus() {
        _healthConnectStatus.value = healthConnectSyncManager.checkStatus()
        _recoverySyncState.value = buildRecoveryReadState(
            isSyncing = _recoverySyncState.value.isSyncing,
            statusMessage = _recoverySyncState.value.statusMessage,
        )
    }

    private fun buildRecoveryReadState(
        isSyncing: Boolean = false,
        statusMessage: String? = null,
    ): RecoverySyncUiState {
        return RecoverySyncUiState(
            available = healthConnectSyncManager.isRecoveryReadAvailable(),
            hasAnyPermission = healthConnectSyncManager.hasAnyRecoveryReadPermission(),
            hasAllCorePermissions = healthConnectSyncManager.hasAllCoreRecoveryReadPermissions(),
            hasBackgroundPermission = healthConnectSyncManager.hasBackgroundRecoveryReadPermission(),
            isSyncing = isSyncing,
            statusMessage = statusMessage,
        )
    }

    fun setWeekStartDay(weekStartDay: WeekStartDay) {
        viewModelScope.launch {
            userPreferencesRepository.setWeekStartDay(weekStartDay)
            runCatching { onWidgetStateInvalidated() }
        }
    }

    fun setDayCutoffHour(hour: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setDayCutoffHour(hour)
            runCatching { onDayCutoffChanged() }
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setReminderEnabled(enabled)
            val current = userPreferencesRepository.preferencesFlow.first()
            reminderScheduler.syncSchedule(
                enabled = enabled,
                hour = current.reminderHour,
                minute = current.reminderMinute,
            )
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setReminderTime(hour, minute)
            val current = userPreferencesRepository.preferencesFlow.first()
            if (current.reminderEnabled) {
                reminderScheduler.syncSchedule(
                    enabled = true,
                    hour = hour,
                    minute = minute,
                )
            }
        }
    }

    fun setHealthConnectSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setHealthConnectSyncEnabled(enabled)
            if (!enabled) {
                healthConnectSyncScheduler.cancelPending()
            }
        }
    }

    fun setHealthConnectRecoverySyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setHealthConnectRecoverySyncEnabled(enabled)
            if (enabled && healthConnectSyncManager.hasAnyRecoveryReadPermission()) {
                syncRecoveryWindow(daysBack = 14)
            }
        }
    }

    fun syncPastRecovery() {
        if (_recoverySyncState.value.isSyncing) return
        viewModelScope.launch {
            val prefs = userPreferencesRepository.preferencesFlow.first()
            val logicalToday = LogicalClock.logicalDate(LocalDateTime.now(), prefs.dayCutoffHour)
            val earliestLogged = dailyRecordRepository.getAll()
                .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
                .minOrNull()
            val defaultStart = logicalToday.minusDays(45)
            val startDate = if (earliestLogged != null && earliestLogged.isBefore(defaultStart)) {
                earliestLogged
            } else {
                defaultStart
            }
            val endDate = logicalToday.minusDays(1)
            syncRecoveryDates(startDate, endDate)
        }
    }

    private suspend fun syncRecoveryWindow(daysBack: Long) {
        if (_recoverySyncState.value.isSyncing) return
        val prefs = userPreferencesRepository.preferencesFlow.first()
        val logicalToday = LogicalClock.logicalDate(LocalDateTime.now(), prefs.dayCutoffHour)
        syncRecoveryDates(logicalToday.minusDays(daysBack), logicalToday.minusDays(1))
    }

    private suspend fun syncRecoveryDates(startDate: LocalDate, endDate: LocalDate) {
        if (!healthConnectSyncManager.hasAnyRecoveryReadPermission()) {
            _recoverySyncState.value = buildRecoveryReadState(
                isSyncing = false,
                statusMessage = "Grant Health Connect read permissions first.",
            )
            return
        }
        _recoverySyncState.value = buildRecoveryReadState(isSyncing = true, statusMessage = null)
        runCatching {
            healthConnectSyncManager.syncRecoveryRange(
                startDate = startDate,
                endDate = endDate,
                recoveryRepository = overnightRecoveryRepository,
            )
        }.onSuccess { count ->
            runCatching { onWidgetStateInvalidated() }
            val nightWord = if (count == 1) "night" else "nights"
            _recoverySyncState.value = buildRecoveryReadState(
                isSyncing = false,
                statusMessage = "Synced $count $nightWord of overnight recovery",
            )
        }.onFailure { error ->
            _recoverySyncState.value = buildRecoveryReadState(
                isSyncing = false,
                statusMessage = error.message ?: "Recovery sync failed.",
            )
        }
    }

    fun createManageHealthConnectIntent(): Intent {
        return healthConnectSyncManager.createManagePermissionsIntent()
    }

    fun syncAllPastData() {
        if (_bulkSyncState.value.isSyncing) return
        viewModelScope.launch {
            _bulkSyncState.value = BulkSyncUiState(isSyncing = true, statusMessage = null)
            val records = dailyRecordRepository.getAllWithActualDrinks()
            if (records.isEmpty()) {
                _bulkSyncState.value = BulkSyncUiState(
                    isSyncing = false,
                    statusMessage = "No logged days to sync",
                )
                return@launch
            }

            var syncedCount = 0
            for (record in records) {
                val parsedDate = runCatching { LocalDate.parse(record.date) }.getOrNull() ?: continue
                val synced = healthConnectSyncManager.syncDay(
                    date = parsedDate,
                    previousActual = null,
                    newActual = record.actualDrinks,
                    updatedAt = record.updatedAt,
                    replaceExistingDay = true,
                )
                if (synced) {
                    syncedCount += 1
                    healthConnectSyncScheduler.markEntrySynced(parsedDate, record.updatedAt)
                }
            }

            if (healthConnectSyncScheduler.getPendingEntries().isEmpty()) {
                healthConnectSyncScheduler.cancelPending()
            }

            val totalCount = records.size
            val message = if (syncedCount == totalCount) {
                val dayWord = if (syncedCount == 1) "day" else "days"
                "Synced $syncedCount $dayWord to Health Connect"
            } else {
                "Synced $syncedCount of $totalCount days to Health Connect"
            }
            _bulkSyncState.value = BulkSyncUiState(
                isSyncing = false,
                statusMessage = message,
            )
        }
    }

    fun defaultBackupFilename(): String {
        return backupManager.defaultBackupFilename()
    }

    fun defaultAutoBackupFilename(): String {
        return BackupManager.DEFAULT_AUTO_BACKUP_FILENAME
    }

    fun onAutoBackupTargetSelected(uri: Uri) {
        viewModelScope.launch {
            val persisted = backupManager.persistSafUriPermission(uri)
            if (!persisted) {
                _backupState.value = BackupUiState(
                    isBusy = false,
                    statusMessage = "Selected provider didn't grant persistent access. Please pick a file in Google Drive.",
                    isError = true,
                )
                return@launch
            }
            val displayName = backupManager.resolveDisplayName(uri)
            userPreferencesRepository.setAutoBackupTarget(uri.toString(), displayName)
            userPreferencesRepository.setAutoBackupEnabled(true)
            val prefs = userPreferencesRepository.preferencesFlow.first()
            dailyAutoBackupScheduler.syncSchedule(
                enabled = true,
                hasTargetUri = true,
                hour = prefs.autoBackupHour,
                minute = prefs.autoBackupMinute,
            )
            runAutoBackupNow()
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoBackupEnabled(enabled)
            val prefs = userPreferencesRepository.preferencesFlow.first()
            dailyAutoBackupScheduler.syncSchedule(
                enabled = enabled,
                hasTargetUri = !prefs.autoBackupUri.isNullOrBlank(),
                hour = prefs.autoBackupHour,
                minute = prefs.autoBackupMinute,
            )
        }
    }

    fun setAutoBackupTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoBackupTime(hour, minute)
            val prefs = userPreferencesRepository.preferencesFlow.first()
            dailyAutoBackupScheduler.syncSchedule(
                enabled = prefs.autoBackupEnabled,
                hasTargetUri = !prefs.autoBackupUri.isNullOrBlank(),
                hour = hour,
                minute = minute,
            )
        }
    }

    fun runAutoBackupNow() {
        if (_backupState.value.isBusy) return
        viewModelScope.launch {
            val prefs = userPreferencesRepository.preferencesFlow.first()
            val uriString = prefs.autoBackupUri
            if (uriString.isNullOrBlank()) {
                _backupState.value = BackupUiState(
                    isBusy = false,
                    statusMessage = "Choose a Google Drive backup file first.",
                    isError = true,
                )
                return@launch
            }

            _backupState.value = BackupUiState(isBusy = true)
            if (prefs.healthConnectRecoverySyncEnabled &&
                healthConnectSyncManager.hasAnyRecoveryReadPermission()
            ) {
                val logicalToday = LogicalClock.logicalDate(LocalDateTime.now(), prefs.dayCutoffHour)
                runCatching {
                    healthConnectSyncManager.syncRecoveryRange(
                        startDate = logicalToday.minusDays(3),
                        endDate = logicalToday.minusDays(1),
                        recoveryRepository = overnightRecoveryRepository,
                    )
                }
            }

            runCatching {
                backupManager.exportToUri(Uri.parse(uriString))
            }.onSuccess { count ->
                userPreferencesRepository.recordAutoBackupResult(
                    timestamp = System.currentTimeMillis(),
                    error = null,
                )
                val dayWord = if (count == 1) "day" else "days"
                val targetName = prefs.autoBackupDisplayName ?: "Drive"
                _backupState.value = BackupUiState(
                    isBusy = false,
                    statusMessage = "Backed up $count $dayWord to $targetName",
                    isError = false,
                )
            }.onFailure { error ->
                val message = if (error is SecurityException) {
                    "Backup file access expired. Re-select your Drive file."
                } else {
                    error.message ?: "Automatic backup failed."
                }
                userPreferencesRepository.recordAutoBackupResult(
                    timestamp = null,
                    error = message,
                )
                _backupState.value = BackupUiState(
                    isBusy = false,
                    statusMessage = message,
                    isError = true,
                )
            }
        }
    }

    fun exportBackup(uri: Uri) {
        if (_backupState.value.isBusy) return
        viewModelScope.launch {
            _backupState.value = BackupUiState(isBusy = true)
            runCatching {
                backupManager.exportToUri(uri)
            }.onSuccess { count ->
                runCatching { onWidgetStateInvalidated() }
                val dayWord = if (count == 1) "day" else "days"
                _backupState.value = BackupUiState(
                    isBusy = false,
                    statusMessage = "Exported $count $dayWord to backup",
                    isError = false,
                )
            }.onFailure { error ->
                _backupState.value = BackupUiState(
                    isBusy = false,
                    statusMessage = error.message ?: "Export failed.",
                    isError = true,
                )
            }
        }
    }

    fun prepareImport(uri: Uri) {
        if (_backupState.value.isBusy) return
        viewModelScope.launch {
            _backupState.value = BackupUiState(isBusy = true)
            runCatching {
                backupManager.readAndValidateFromUri(uri)
            }.onSuccess { payload ->
                _backupState.value = BackupUiState(
                    isBusy = false,
                    pendingRestore = payload,
                )
            }.onFailure { error ->
                _backupState.value = BackupUiState(
                    isBusy = false,
                    statusMessage = error.message ?: "Invalid backup file.",
                    isError = true,
                )
            }
        }
    }

    fun dismissRestoreDialog() {
        _backupState.value = _backupState.value.copy(pendingRestore = null)
    }

    fun confirmRestore() {
        val payload = _backupState.value.pendingRestore ?: return
        if (_backupState.value.isBusy) return
        viewModelScope.launch {
            _backupState.value = BackupUiState(isBusy = true, pendingRestore = null)
            runCatching {
                backupManager.restore(payload)
            }.onSuccess { count ->
                runCatching { onWidgetStateInvalidated() }
                val dayWord = if (count == 1) "day" else "days"
                _backupState.value = BackupUiState(
                    isBusy = false,
                    statusMessage = "Restored $count $dayWord",
                    isError = false,
                )
            }.onFailure { error ->
                _backupState.value = BackupUiState(
                    isBusy = false,
                    statusMessage = error.message ?: "Restore failed.",
                    isError = true,
                )
            }
        }
    }
}
