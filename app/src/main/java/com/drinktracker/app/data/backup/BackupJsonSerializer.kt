package com.drinktracker.app.data.backup

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.preferences.WeekStartDay
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate

object BackupJsonSerializer {

    private const val KEY_SCHEMA_VERSION = "schemaVersion"
    private const val KEY_EXPORTED_AT = "exportedAt"
    private const val KEY_PREFERENCES = "preferences"
    private const val KEY_WEEK_START_DAY = "weekStartDay"
    private const val KEY_REMINDER_ENABLED = "reminderEnabled"
    private const val KEY_REMINDER_HOUR = "reminderHour"
    private const val KEY_REMINDER_MINUTE = "reminderMinute"
    private const val KEY_DAILY_RECORDS = "dailyRecords"
    private const val KEY_DATE = "date"
    private const val KEY_PLANNED_DRINKS = "plannedDrinks"
    private const val KEY_ACTUAL_DRINKS = "actualDrinks"
    private const val KEY_UPDATED_AT = "updatedAt"

    fun encode(payload: BackupPayload): String {
        val prefsJson = JSONObject().apply {
            put(KEY_WEEK_START_DAY, payload.preferences.weekStartDay.name)
            put(KEY_REMINDER_ENABLED, payload.preferences.reminderEnabled)
            put(KEY_REMINDER_HOUR, payload.preferences.reminderHour)
            put(KEY_REMINDER_MINUTE, payload.preferences.reminderMinute)
        }

        val recordsArray = JSONArray()
        for (record in payload.dailyRecords) {
            val recordJson = JSONObject().apply {
                put(KEY_DATE, record.date)
                put(KEY_PLANNED_DRINKS, record.plannedDrinks ?: JSONObject.NULL)
                put(KEY_ACTUAL_DRINKS, record.actualDrinks ?: JSONObject.NULL)
                put(KEY_UPDATED_AT, record.updatedAt)
            }
            recordsArray.put(recordJson)
        }

        val root = JSONObject().apply {
            put(KEY_SCHEMA_VERSION, payload.schemaVersion)
            put(KEY_EXPORTED_AT, payload.exportedAt)
            put(KEY_PREFERENCES, prefsJson)
            put(KEY_DAILY_RECORDS, recordsArray)
        }
        return root.toString(2)
    }

    fun decode(json: String): BackupPayload {
        if (json.isBlank()) {
            throw BackupValidationException("Backup file is empty.")
        }

        val root = try {
            JSONObject(json)
        } catch (e: JSONException) {
            throw BackupValidationException("Invalid JSON file.", e)
        }

        val schemaVersion = requireInt(root, KEY_SCHEMA_VERSION)
        if (schemaVersion != BackupPayload.CURRENT_SCHEMA_VERSION) {
            throw BackupValidationException("Unsupported backup schema version: $schemaVersion.")
        }

        val exportedAt = requireLong(root, KEY_EXPORTED_AT)
        if (exportedAt < 0L) {
            throw BackupValidationException("Invalid exportedAt timestamp.")
        }

        val prefsObj = root.opt(KEY_PREFERENCES) as? JSONObject
            ?: throw BackupValidationException("Missing or invalid preferences section.")

        val weekStartRaw = requireString(prefsObj, KEY_WEEK_START_DAY)
        val weekStartDay = runCatching { WeekStartDay.valueOf(weekStartRaw) }.getOrElse {
            throw BackupValidationException("Invalid weekStartDay value: $weekStartRaw.")
        }
        val reminderEnabled = requireBoolean(prefsObj, KEY_REMINDER_ENABLED)
        val reminderHour = requireInt(prefsObj, KEY_REMINDER_HOUR)
        if (reminderHour !in 0..23) {
            throw BackupValidationException("Invalid reminderHour: $reminderHour.")
        }
        val reminderMinute = requireInt(prefsObj, KEY_REMINDER_MINUTE)
        if (reminderMinute !in 0..59) {
            throw BackupValidationException("Invalid reminderMinute: $reminderMinute.")
        }

        val recordsArray = root.opt(KEY_DAILY_RECORDS) as? JSONArray
            ?: throw BackupValidationException("Missing or invalid dailyRecords list.")

        val seenDates = HashSet<String>(recordsArray.length())
        val parsedRecords = ArrayList<DailyRecordEntity>(recordsArray.length())

        for (index in 0 until recordsArray.length()) {
            val item = recordsArray.opt(index) as? JSONObject
                ?: throw BackupValidationException("Record at index $index is not a JSON object.")

            val dateStr = requireString(item, KEY_DATE)
            val parsedDate = runCatching { LocalDate.parse(dateStr) }.getOrNull()
            if (parsedDate == null || parsedDate.toString() != dateStr) {
                throw BackupValidationException("Invalid ISO date in record: $dateStr.")
            }
            if (!seenDates.add(dateStr)) {
                throw BackupValidationException("Duplicate record found for date: $dateStr.")
            }

            val plannedDrinks = optionalNonNegativeInt(item, KEY_PLANNED_DRINKS)
            val actualDrinks = optionalNonNegativeInt(item, KEY_ACTUAL_DRINKS)
            val updatedAt = requireLong(item, KEY_UPDATED_AT)
            if (updatedAt < 0L) {
                throw BackupValidationException("Invalid updatedAt timestamp for $dateStr.")
            }

            parsedRecords.add(
                DailyRecordEntity(
                    date = dateStr,
                    plannedDrinks = plannedDrinks,
                    actualDrinks = actualDrinks,
                    updatedAt = updatedAt,
                ),
            )
        }

        return BackupPayload(
            schemaVersion = schemaVersion,
            exportedAt = exportedAt,
            preferences = BackupPreferences(
                weekStartDay = weekStartDay,
                reminderEnabled = reminderEnabled,
                reminderHour = reminderHour,
                reminderMinute = reminderMinute,
            ),
            dailyRecords = parsedRecords,
        )
    }

    private fun requireString(obj: JSONObject, key: String): String {
        val value = obj.opt(key)
        if (value !is String || value.isBlank()) {
            throw BackupValidationException("Missing or invalid string field: $key.")
        }
        return value
    }

    private fun requireBoolean(obj: JSONObject, key: String): Boolean {
        val value = obj.opt(key)
        if (value !is Boolean) {
            throw BackupValidationException("Missing or invalid boolean field: $key.")
        }
        return value
    }

    private fun requireInt(obj: JSONObject, key: String): Int {
        val longVal = requireLong(obj, key)
        if (longVal < Int.MIN_VALUE || longVal > Int.MAX_VALUE) {
            throw BackupValidationException("Integer field out of range: $key.")
        }
        return longVal.toInt()
    }

    private fun requireLong(obj: JSONObject, key: String): Long {
        val value = obj.opt(key) ?: throw BackupValidationException("Missing field: $key.")
        if (value == JSONObject.NULL) {
            throw BackupValidationException("Field cannot be null: $key.")
        }
        return parseWholeNumber(value, key)
    }

    private fun optionalNonNegativeInt(obj: JSONObject, key: String): Int? {
        if (!obj.has(key) || obj.isNull(key)) {
            return null
        }
        val value = obj.opt(key)
        val longVal = parseWholeNumber(value, key)
        if (longVal < 0L || longVal > Int.MAX_VALUE) {
            throw BackupValidationException("Field must be a non-negative integer: $key.")
        }
        return longVal.toInt()
    }

    private fun parseWholeNumber(value: Any?, key: String): Long {
        return when (value) {
            is Int -> value.toLong()
            is Long -> value
            is Number -> {
                val d = value.toDouble()
                if (d.isNaN() || d.isInfinite() || d % 1.0 != 0.0) {
                    throw BackupValidationException("Field must be an integer: $key.")
                }
                value.toLong()
            }
            else -> throw BackupValidationException("Field must be an integer: $key.")
        }
    }
}
