package com.drinktracker.app.data.backup

import com.drinktracker.app.data.local.DailyRecordEntity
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
              "schemaVersion": 2,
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
}
