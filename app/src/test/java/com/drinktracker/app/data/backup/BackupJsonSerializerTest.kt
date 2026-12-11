package com.drinktracker.app.data.backup

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import com.drinktracker.app.data.preferences.WeekStartDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupJsonSerializerTest {

    @Test
    fun `encode and decode preserves schemaVersion, preferences, null and zero drink counts`() {
        val original = BackupPayload(
            schemaVersion = 1,
            exportedAt = 1764270000000L,
            preferences = BackupPreferences(
                weekStartDay = WeekStartDay.SUNDAY,
                reminderEnabled = false,
                reminderHour = 21,
                reminderMinute = 30,
                dayCutoffHour = 4,
            ),
            dailyRecords = listOf(
                DailyRecordEntity(date = "2026-11-24", plannedDrinks = null, actualDrinks = null, updatedAt = 100L),
                DailyRecordEntity(date = "2026-11-25", plannedDrinks = 0, actualDrinks = 0, updatedAt = 200L),
                DailyRecordEntity(date = "2026-11-26", plannedDrinks = 2, actualDrinks = null, updatedAt = 300L),
                DailyRecordEntity(date = "2026-11-27", plannedDrinks = null, actualDrinks = 3, updatedAt = 400L),
            ),
        )

        val json = BackupJsonSerializer.encode(original)
        val decoded = BackupJsonSerializer.decode(json)

        assertEquals(original, decoded)
        assertNull(decoded.dailyRecords[0].plannedDrinks)
        assertNull(decoded.dailyRecords[0].actualDrinks)
        assertEquals(0, decoded.dailyRecords[1].plannedDrinks)
        assertEquals(0, decoded.dailyRecords[1].actualDrinks)
        assertEquals(2, decoded.dailyRecords[2].plannedDrinks)
        assertNull(decoded.dailyRecords[2].actualDrinks)
        assertNull(decoded.dailyRecords[3].plannedDrinks)
        assertEquals(3, decoded.dailyRecords[3].actualDrinks)
    }

    @Test
    fun `decode rejects malformed json and empty input`() {
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode("")
        }
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode("{ not valid json")
        }
    }

    @Test
    fun `decode rejects unsupported schema version or missing fields`() {
        val unsupportedVersion = """
            {
              "schemaVersion": 3,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": []
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(unsupportedVersion)
        }

        val missingSchema = """
            {
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": []
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(missingSchema)
        }
    }

    @Test
    fun `decode rejects invalid preferences`() {
        val badWeekStart = """
            {
              "schemaVersion": 1,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "TUESDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": []
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(badWeekStart)
        }

        val badHour = """
            {
              "schemaVersion": 1,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 25,
                "reminderMinute": 0
              },
              "dailyRecords": []
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(badHour)
        }
    }

    @Test
    fun `decode rejects invalid dates, negative counts, wrong types, and duplicate dates`() {
        val badDate = """
            {
              "schemaVersion": 1,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": [
                { "date": "2026-02-30", "plannedDrinks": 1, "actualDrinks": 0, "updatedAt": 10 }
              ]
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(badDate)
        }

        val negativeCount = """
            {
              "schemaVersion": 1,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": [
                { "date": "2026-11-27", "plannedDrinks": -1, "actualDrinks": 0, "updatedAt": 10 }
              ]
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(negativeCount)
        }

        val stringCount = """
            {
              "schemaVersion": 1,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": [
                { "date": "2026-11-27", "plannedDrinks": "2", "actualDrinks": 0, "updatedAt": 10 }
              ]
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(stringCount)
        }

        val duplicateDates = """
            {
              "schemaVersion": 1,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": [
                { "date": "2026-11-27", "plannedDrinks": 1, "actualDrinks": 0, "updatedAt": 10 },
                { "date": "2026-11-27", "plannedDrinks": 2, "actualDrinks": 1, "updatedAt": 20 }
              ]
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(duplicateDates)
        }
    }

    @Test
    fun `decode defaults dayCutoffHour to zero for legacy backups and rejects out of range cutoff`() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": []
            }
        """.trimIndent()
        val legacyDecoded = BackupJsonSerializer.decode(legacyJson)
        assertEquals(0, legacyDecoded.preferences.dayCutoffHour)

        val invalidCutoffJson = """
            {
              "schemaVersion": 1,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0,
                "dayCutoffHour": 9
              },
              "dailyRecords": []
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(invalidCutoffJson)
        }
    }

    @Test
    fun `encode and decode v2 preserves overnightRecovery and extraRecoveryRecords`() {
        val original = BackupPayload(
            schemaVersion = 2,
            exportedAt = 1796596073165L,
            preferences = BackupPreferences(
                weekStartDay = WeekStartDay.MONDAY,
                reminderEnabled = true,
                reminderHour = 20,
                reminderMinute = 0,
                dayCutoffHour = 2,
            ),
            dailyRecords = listOf(
                DailyRecordEntity(date = "2026-12-05", plannedDrinks = 12, actualDrinks = 20, updatedAt = 500L),
                DailyRecordEntity(date = "2026-12-06", plannedDrinks = 0, actualDrinks = 0, updatedAt = 600L),
            ),
            overnightRecovery = mapOf(
                "2026-12-05" to OvernightRecoveryEntity(
                    date = "2026-12-05",
                    sleepDurationMinutes = 264,
                    deepSleepMinutes = 77,
                    remSleepMinutes = 19,
                    sleepSegments = 2,
                    sleepingHrAvgBpm = 84.69,
                    sleepingHrP10Bpm = 79.0,
                    sleepingHrMinBpm = 75,
                    restingHeartRateBpm = 73,
                    hrvRmssdMs = 11.95,
                    respiratoryRateBpm = 17.0,
                    sourcePackage = "com.fitbit.FitbitMobile",
                    syncedAt = 900L,
                ),
                "2026-11-01" to OvernightRecoveryEntity(
                    date = "2026-11-01",
                    sleepDurationMinutes = 479,
                    restingHeartRateBpm = 77,
                    syncedAt = 800L,
                ),
            ),
        )

        val json = BackupJsonSerializer.encode(original)
        val decoded = BackupJsonSerializer.decode(json)

        assertEquals(original, decoded)
    }

    @Test
    fun `decode rejects invalid overnightRecovery fields and duplicate extraRecoveryRecords`() {
        val negativeRecovery = """
            {
              "schemaVersion": 2,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": [
                {
                  "date": "2026-12-05",
                  "plannedDrinks": 12,
                  "actualDrinks": 20,
                  "updatedAt": 100,
                  "overnightRecovery": {
                    "sleepingHrAvgBpm": -5.0,
                    "syncedAt": 200
                  }
                }
              ]
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(negativeRecovery)
        }

        val duplicateExtra = """
            {
              "schemaVersion": 2,
              "exportedAt": 1764270000000,
              "preferences": {
                "weekStartDay": "MONDAY",
                "reminderEnabled": true,
                "reminderHour": 20,
                "reminderMinute": 0
              },
              "dailyRecords": [
                {
                  "date": "2026-12-05",
                  "plannedDrinks": 12,
                  "actualDrinks": 20,
                  "updatedAt": 100,
                  "overnightRecovery": { "syncedAt": 200 }
                }
              ],
              "extraRecoveryRecords": [
                { "date": "2026-12-05", "syncedAt": 300 }
              ]
            }
        """.trimIndent()
        assertThrows(BackupValidationException::class.java) {
            BackupJsonSerializer.decode(duplicateExtra)
        }
    }
}
