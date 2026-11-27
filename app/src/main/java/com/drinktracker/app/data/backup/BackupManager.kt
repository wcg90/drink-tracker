package com.drinktracker.app.data.backup

import android.content.Context
import android.net.Uri
import com.drinktracker.app.data.preferences.UserPreferencesRepository
import com.drinktracker.app.data.repository.DailyRecordRepository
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
    private val userPreferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
) {

    fun defaultBackupFilename(date: LocalDate = LocalDate.now()): String {
        return "drink-tracker-backup-$date.json"
    }

    suspend fun exportToUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val records = dailyRecordRepository.getAll()
        val prefs = userPreferencesRepository.preferencesFlow.first()
        val payload = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = System.currentTimeMillis(),
            preferences = BackupPreferences(
                weekStartDay = prefs.weekStartDay,
                reminderEnabled = prefs.reminderEnabled,
                reminderHour = prefs.reminderHour,
                reminderMinute = prefs.reminderMinute,
            ),
            dailyRecords = records,
        )
        val json = BackupJsonSerializer.encode(payload)

        val resolver = context.contentResolver
        val outputStream = resolver.openOutputStream(uri, "wt")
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
        userPreferencesRepository.restoreBackupPreferences(
            weekStartDay = payload.preferences.weekStartDay,
            reminderEnabled = payload.preferences.reminderEnabled,
            reminderHour = payload.preferences.reminderHour,
            reminderMinute = payload.preferences.reminderMinute,
        )
        reminderScheduler.syncSchedule(
            enabled = payload.preferences.reminderEnabled,
            hour = payload.preferences.reminderHour,
            minute = payload.preferences.reminderMinute,
        )
        runCatching { DrinkCountWidgetUpdater.refreshAll(context) }
        return payload.dailyRecords.size
    }
}
