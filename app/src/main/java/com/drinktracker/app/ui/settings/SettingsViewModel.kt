package com.drinktracker.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drinktracker.app.data.backup.BackupManager
import com.drinktracker.app.data.backup.BackupPayload
import com.drinktracker.app.data.healthconnect.HealthConnectStatus
import com.drinktracker.app.data.healthconnect.HealthConnectSyncManager
import com.drinktracker.app.data.preferences.UserPreferences
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.preferences.WeekStartDay
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class BulkSyncUiState(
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
    private val userPreferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
    private val healthConnectSyncManager: HealthConnectSyncManager,
    private val backupManager: BackupManager,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = userPreferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UserPreferences(),
        )

    private val _healthConnectStatus = MutableStateFlow(healthConnectSyncManager.checkStatus())
    val healthConnectStatus: StateFlow<HealthConnectStatus> = _healthConnectStatus.asStateFlow()

    private val _bulkSyncState = MutableStateFlow(BulkSyncUiState())
    val bulkSyncState: StateFlow<BulkSyncUiState> = _bulkSyncState.asStateFlow()

    private val _backupState = MutableStateFlow(BackupUiState())
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    fun refreshHealthConnectStatus() {
        _healthConnectStatus.value = healthConnectSyncManager.checkStatus()
    }

    fun setWeekStartDay(weekStartDay: WeekStartDay) {
        viewModelScope.launch {
            userPreferencesRepository.setWeekStartDay(weekStartDay)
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
                )
                if (synced) {
                    syncedCount += 1
                }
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

    fun exportBackup(uri: Uri) {
        if (_backupState.value.isBusy) return
        viewModelScope.launch {
            _backupState.value = BackupUiState(isBusy = true)
            runCatching {
                backupManager.exportToUri(uri)
            }.onSuccess { count ->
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
