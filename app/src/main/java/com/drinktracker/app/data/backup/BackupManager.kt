package com.drinktracker.app.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
import com.drinktracker.app.data.repository.OvernightRecoveryRepository
import com.drinktracker.app.notifications.ReminderScheduler
import com.drinktracker.app.widget.DrinkCountWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.time.LocalDate

class BackupManager(
    private val context: Context,
    private val dailyRecordRepository: DailyRecordRepository,
    private val overnightRecoveryRepository: OvernightRecoveryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
) {

    fun defaultBackupFilename(date: LocalDate = LocalDate.now()): String {
        return "drink-tracker-backup-$date.json"
    }

    fun persistSafUriPermission(uri: Uri): Boolean {
        val resolver = context.contentResolver
        val readWriteFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val persistedBoth = runCatching {
            resolver.takePersistableUriPermission(uri, readWriteFlags)
        }.isSuccess
        if (!persistedBoth) {
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
        }
        return hasPersistedWritePermission(uri.toString())
    }

    fun hasPersistedWritePermission(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val targetUri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        return context.contentResolver.persistedUriPermissions.any { permission ->
            permission.uri == targetUri && permission.isWritePermission
        }
    }

    fun resolveDisplayName(uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
            ?: DEFAULT_AUTO_BACKUP_FILENAME
    }

    suspend fun exportToUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val records = dailyRecordRepository.getAll()
        val recoveryByDate = overnightRecoveryRepository.getAll().associateBy { it.date }
        val prefs = userPreferencesRepository.preferencesFlow.first()
        val payload = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = System.currentTimeMillis(),
            preferences = BackupPreferences(
                weekStartDay = prefs.weekStartDay,
                reminderEnabled = prefs.reminderEnabled,
                reminderHour = prefs.reminderHour,
                reminderMinute = prefs.reminderMinute,
                dayCutoffHour = prefs.dayCutoffHour,
            ),
            dailyRecords = records,
            overnightRecovery = recoveryByDate,
        )
        val json = BackupJsonSerializer.encode(payload)

        val resolver = context.contentResolver
        val outputStream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: runCatching { resolver.openOutputStream(uri, "w") }.getOrNull()
            ?: resolver.openOutputStream(uri)
            ?: throw IOException("Unable to open destination file for writing.")

        outputStream.use { stream ->
            stream.write(json.toByteArray(StandardCharsets.UTF_8))
            stream.flush()
        }
        records.size
    }

    suspend fun readAndValidateFromUri(uri: Uri): BackupPayload = withContext(Dispatchers.IO) {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw BackupValidationException("Unable to open selected backup file.")

        val content = inputStream.bufferedReader(StandardCharsets.UTF_8).use { reader ->
            reader.readText()
        }
        BackupJsonSerializer.decode(content)
    }

    suspend fun restore(payload: BackupPayload): Int {
        dailyRecordRepository.upsertAllInTransaction(payload.dailyRecords)
        if (payload.overnightRecovery.isNotEmpty()) {
            overnightRecoveryRepository.upsertAllInTransaction(payload.overnightRecovery.values.toList())
        }
        userPreferencesRepository.restoreBackupPreferences(
            weekStartDay = payload.preferences.weekStartDay,
            reminderEnabled = payload.preferences.reminderEnabled,
            reminderHour = payload.preferences.reminderHour,
            reminderMinute = payload.preferences.reminderMinute,
            dayCutoffHour = payload.preferences.dayCutoffHour,
        )
        reminderScheduler.syncSchedule(
            enabled = payload.preferences.reminderEnabled,
            hour = payload.preferences.reminderHour,
            minute = payload.preferences.reminderMinute,
        )
        runCatching { DrinkCountWidgetUpdater.refreshAll(context) }
        runCatching { DrinkCountWidgetUpdater.scheduleNextMidnightRefresh(context) }
        return payload.dailyRecords.size
    }

    companion object {
        const val DEFAULT_AUTO_BACKUP_FILENAME = "drink-tracker-auto-backup.json"
    }
}
