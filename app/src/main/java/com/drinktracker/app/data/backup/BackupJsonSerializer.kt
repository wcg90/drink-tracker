package com.drinktracker.app.data.backup

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import com.drinktracker.app.data.preferences.WeekStartDay
import com.drinktracker.app.domain.LogicalClock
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
    private const val KEY_DAY_CUTOFF_HOUR = "dayCutoffHour"
    private const val KEY_DAILY_RECORDS = "dailyRecords"
    private const val KEY_DATE = "date"
    private const val KEY_PLANNED_DRINKS = "plannedDrinks"
    private const val KEY_ACTUAL_DRINKS = "actualDrinks"
    private const val KEY_UPDATED_AT = "updatedAt"
    private const val KEY_OVERNIGHT_RECOVERY = "overnightRecovery"
    private const val KEY_EXTRA_RECOVERY_RECORDS = "extraRecoveryRecords"
    private const val KEY_SLEEP_DURATION_MINUTES = "sleepDurationMinutes"
    private const val KEY_DEEP_SLEEP_MINUTES = "deepSleepMinutes"
    private const val KEY_REM_SLEEP_MINUTES = "remSleepMinutes"
    private const val KEY_SLEEP_SEGMENTS = "sleepSegments"
    private const val KEY_SLEEPING_HR_AVG_BPM = "sleepingHrAvgBpm"
    private const val KEY_SLEEPING_HR_P10_BPM = "sleepingHrP10Bpm"
    private const val KEY_SLEEPING_HR_MIN_BPM = "sleepingHrMinBpm"
    private const val KEY_RESTING_HEART_RATE_BPM = "restingHeartRateBpm"
    private const val KEY_HRV_RMSSD_MS = "hrvRmssdMs"
    private const val KEY_RESPIRATORY_RATE_BPM = "respiratoryRateBpm"
    private const val KEY_SOURCE_PACKAGE = "sourcePackage"
    private const val KEY_SYNCED_AT = "syncedAt"

    fun encode(payload: BackupPayload): String {
        val prefsJson = JSONObject().apply {
            put(KEY_WEEK_START_DAY, payload.preferences.weekStartDay.name)
            put(KEY_REMINDER_ENABLED, payload.preferences.reminderEnabled)
            put(KEY_REMINDER_HOUR, payload.preferences.reminderHour)
            put(KEY_REMINDER_MINUTE, payload.preferences.reminderMinute)
            put(KEY_DAY_CUTOFF_HOUR, payload.preferences.dayCutoffHour)
        }

        val dailyDates = HashSet<String>(payload.dailyRecords.size)
        val recordsArray = JSONArray()
        for (record in payload.dailyRecords) {
            dailyDates.add(record.date)
            val recovery = payload.overnightRecovery[record.date]
            val recordJson = JSONObject().apply {
                put(KEY_DATE, record.date)
                put(KEY_PLANNED_DRINKS, record.plannedDrinks ?: JSONObject.NULL)
                put(KEY_ACTUAL_DRINKS, record.actualDrinks ?: JSONObject.NULL)
                put(KEY_UPDATED_AT, record.updatedAt)
                put(KEY_OVERNIGHT_RECOVERY, recovery?.let(::encodeRecovery) ?: JSONObject.NULL)
            }
            recordsArray.put(recordJson)
        }

        val extraRecoveryEntries = payload.overnightRecovery.values
            .filter { it.date !in dailyDates }
            .sortedBy { it.date }

        val root = JSONObject().apply {
            put(KEY_SCHEMA_VERSION, payload.schemaVersion)
            put(KEY_EXPORTED_AT, payload.exportedAt)
            put(KEY_PREFERENCES, prefsJson)
            put(KEY_DAILY_RECORDS, recordsArray)
            if (extraRecoveryEntries.isNotEmpty()) {
                val extraArray = JSONArray()
                for (entry in extraRecoveryEntries) {
                    val obj = encodeRecovery(entry).apply {
                        put(KEY_DATE, entry.date)
                    }
                    extraArray.put(obj)
                }
                put(KEY_EXTRA_RECOVERY_RECORDS, extraArray)
            }
        }
        return root.toString(2)
    }

    private fun encodeRecovery(recovery: OvernightRecoveryEntity): JSONObject {
        return JSONObject().apply {
            put(KEY_SLEEP_DURATION_MINUTES, recovery.sleepDurationMinutes ?: JSONObject.NULL)
            put(KEY_DEEP_SLEEP_MINUTES, recovery.deepSleepMinutes ?: JSONObject.NULL)
            put(KEY_REM_SLEEP_MINUTES, recovery.remSleepMinutes ?: JSONObject.NULL)
            put(KEY_SLEEP_SEGMENTS, recovery.sleepSegments ?: JSONObject.NULL)
            put(KEY_SLEEPING_HR_AVG_BPM, recovery.sleepingHrAvgBpm ?: JSONObject.NULL)
            put(KEY_SLEEPING_HR_P10_BPM, recovery.sleepingHrP10Bpm ?: JSONObject.NULL)
            put(KEY_SLEEPING_HR_MIN_BPM, recovery.sleepingHrMinBpm ?: JSONObject.NULL)
            put(KEY_RESTING_HEART_RATE_BPM, recovery.restingHeartRateBpm ?: JSONObject.NULL)
            put(KEY_HRV_RMSSD_MS, recovery.hrvRmssdMs ?: JSONObject.NULL)
            put(KEY_RESPIRATORY_RATE_BPM, recovery.respiratoryRateBpm ?: JSONObject.NULL)
            put(KEY_SOURCE_PACKAGE, recovery.sourcePackage ?: JSONObject.NULL)
            put(KEY_SYNCED_AT, recovery.syncedAt)
        }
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
        if (schemaVersion !in 1..BackupPayload.CURRENT_SCHEMA_VERSION) {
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
        val dayCutoffHour = optionalNonNegativeInt(prefsObj, KEY_DAY_CUTOFF_HOUR) ?: 0
        if (dayCutoffHour !in LogicalClock.MIN_CUTOFF_HOUR..LogicalClock.MAX_CUTOFF_HOUR) {
            throw BackupValidationException("Invalid dayCutoffHour: $dayCutoffHour.")
        }

        val recordsArray = root.opt(KEY_DAILY_RECORDS) as? JSONArray
            ?: throw BackupValidationException("Missing or invalid dailyRecords list.")

        val seenDates = HashSet<String>(recordsArray.length())
        val parsedRecords = ArrayList<DailyRecordEntity>(recordsArray.length())
        val parsedRecovery = linkedMapOf<String, OvernightRecoveryEntity>()

        for (index in 0 until recordsArray.length()) {
            val item = recordsArray.opt(index) as? JSONObject
                ?: throw BackupValidationException("Record at index $index is not a JSON object.")

            val dateStr = requireIsoDate(item, KEY_DATE)
            if (!seenDates.add(dateStr)) {
                throw BackupValidationException("Duplicate record found for date: $dateStr.")
            }

            val plannedDrinks = optionalNonNegativeInt(item, KEY_PLANNED_DRINKS)
            val actualDrinks = optionalNonNegativeInt(item, KEY_ACTUAL_DRINKS)
            val updatedAt = requireLong(item, KEY_UPDATED_AT)
            if (updatedAt < 0L) {
                throw BackupValidationException("Invalid updatedAt timestamp for $dateStr.")
            }

            if (item.has(KEY_OVERNIGHT_RECOVERY) && !item.isNull(KEY_OVERNIGHT_RECOVERY)) {
                val recoveryObj = item.opt(KEY_OVERNIGHT_RECOVERY) as? JSONObject
                    ?: throw BackupValidationException("Invalid overnightRecovery object for $dateStr.")
                parsedRecovery[dateStr] = decodeRecovery(dateStr, recoveryObj)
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

        if (root.has(KEY_EXTRA_RECOVERY_RECORDS) && !root.isNull(KEY_EXTRA_RECOVERY_RECORDS)) {
            val extraArray = root.opt(KEY_EXTRA_RECOVERY_RECORDS) as? JSONArray
                ?: throw BackupValidationException("Invalid extraRecoveryRecords list.")
            for (index in 0 until extraArray.length()) {
                val item = extraArray.opt(index) as? JSONObject
                    ?: throw BackupValidationException("Extra recovery record at index $index is not a JSON object.")
                val dateStr = requireIsoDate(item, KEY_DATE)
                if (parsedRecovery.containsKey(dateStr)) {
                    throw BackupValidationException("Duplicate recovery record found for date: $dateStr.")
                }
                parsedRecovery[dateStr] = decodeRecovery(dateStr, item)
            }
        }

        return BackupPayload(
            schemaVersion = schemaVersion,
            exportedAt = exportedAt,
            preferences = BackupPreferences(
                weekStartDay = weekStartDay,
                reminderEnabled = reminderEnabled,
                reminderHour = reminderHour,
                reminderMinute = reminderMinute,
                dayCutoffHour = dayCutoffHour,
            ),
            dailyRecords = parsedRecords,
            overnightRecovery = parsedRecovery,
        )
    }

    private fun decodeRecovery(dateStr: String, obj: JSONObject): OvernightRecoveryEntity {
        val syncedAt = requireLong(obj, KEY_SYNCED_AT)
        if (syncedAt < 0L) {
            throw BackupValidationException("Invalid recovery syncedAt timestamp for $dateStr.")
        }
        return OvernightRecoveryEntity(
            date = dateStr,
            sleepDurationMinutes = optionalNonNegativeInt(obj, KEY_SLEEP_DURATION_MINUTES),
            deepSleepMinutes = optionalNonNegativeInt(obj, KEY_DEEP_SLEEP_MINUTES),
            remSleepMinutes = optionalNonNegativeInt(obj, KEY_REM_SLEEP_MINUTES),
            sleepSegments = optionalNonNegativeInt(obj, KEY_SLEEP_SEGMENTS),
            sleepingHrAvgBpm = optionalNonNegativeDouble(obj, KEY_SLEEPING_HR_AVG_BPM),
            sleepingHrP10Bpm = optionalNonNegativeDouble(obj, KEY_SLEEPING_HR_P10_BPM),
            sleepingHrMinBpm = optionalNonNegativeInt(obj, KEY_SLEEPING_HR_MIN_BPM),
            restingHeartRateBpm = optionalNonNegativeInt(obj, KEY_RESTING_HEART_RATE_BPM),
            hrvRmssdMs = optionalNonNegativeDouble(obj, KEY_HRV_RMSSD_MS),
            respiratoryRateBpm = optionalNonNegativeDouble(obj, KEY_RESPIRATORY_RATE_BPM),
            sourcePackage = optionalNonBlankString(obj, KEY_SOURCE_PACKAGE),
            syncedAt = syncedAt,
        )
    }

    private fun requireIsoDate(obj: JSONObject, key: String): String {
        val dateStr = requireString(obj, key)
        val parsedDate = runCatching { LocalDate.parse(dateStr) }.getOrNull()
        if (parsedDate == null || parsedDate.toString() != dateStr) {
            throw BackupValidationException("Invalid ISO date in record: $dateStr.")
        }
        return dateStr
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

    private fun optionalNonBlankString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) {
            return null
        }
        val value = obj.opt(key)
        if (value !is String || value.isBlank()) {
            throw BackupValidationException("Field must be a non-blank string: $key.")
        }
        return value
    }

    private fun optionalNonNegativeDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) {
            return null
        }
        val value = obj.opt(key)
        if (value !is Number) {
            throw BackupValidationException("Field must be a number: $key.")
        }
        val d = value.toDouble()
        if (d.isNaN() || d.isInfinite() || d < 0.0) {
            throw BackupValidationException("Field must be a non-negative number: $key.")
        }
        return d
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
