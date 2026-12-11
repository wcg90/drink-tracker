package com.drinktracker.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class LogicalClockTest {

    @Test
    fun `cutoff zero always uses calendar date and never enters late-night window`() {
        val afterMidnight = LocalDateTime.of(2026, 12, 7, 0, 15)
        val beforeCutoff = LocalDateTime.of(2026, 12, 7, 3, 59)

        assertEquals(LocalDate.of(2026, 12, 7), LogicalClock.logicalDate(afterMidnight, dayCutoffHour = 0))
        assertEquals(LocalDate.of(2026, 12, 7), LogicalClock.logicalDate(beforeCutoff, dayCutoffHour = 0))
        assertFalse(LogicalClock.isInLateNightWindow(afterMidnight, dayCutoffHour = 0))
    }

    @Test
    fun `cutoff 4 AM assigns midnight through 3_59 AM to previous day across month and year boundaries`() {
        val newYearsAfterMidnight = LocalDateTime.of(2027, 1, 1, 1, 30)
        val justBeforeCutoff = LocalDateTime.of(2027, 1, 1, 3, 59)
        val exactCutoff = LocalDateTime.of(2027, 1, 1, 4, 0)

        assertEquals(LocalDate.of(2026, 12, 31), LogicalClock.logicalDate(newYearsAfterMidnight, dayCutoffHour = 4))
        assertEquals(LocalDate.of(2026, 12, 31), LogicalClock.logicalDate(justBeforeCutoff, dayCutoffHour = 4))
        assertEquals(LocalDate.of(2027, 1, 1), LogicalClock.logicalDate(exactCutoff, dayCutoffHour = 4))

        assertTrue(LogicalClock.isInLateNightWindow(newYearsAfterMidnight, dayCutoffHour = 4))
        assertTrue(LogicalClock.isInLateNightWindow(justBeforeCutoff, dayCutoffHour = 4))
        assertFalse(LogicalClock.isInLateNightWindow(exactCutoff, dayCutoffHour = 4))
    }

    @Test
    fun `delayUntilNextRolloverMillis targets 5 seconds after cutoff hour`() {
        val zone = ZoneId.of("America/New_York")

        // Before 4 AM cutoff -> targets today 04:00:05
        val atTwoAm = ZonedDateTime.of(2026, 12, 7, 2, 0, 0, 0, zone)
        assertEquals(
            (2L * 3600L + 5L) * 1000L,
            LogicalClock.delayUntilNextRolloverMillis(atTwoAm, dayCutoffHour = 4),
        )

        // Right after 4 AM cutoff -> targets tomorrow 04:00:05
        val atFourZeroOne = ZonedDateTime.of(2026, 12, 7, 4, 0, 10, 0, zone)
        assertEquals(
            (24L * 3600L - 5L) * 1000L,
            LogicalClock.delayUntilNextRolloverMillis(atFourZeroOne, dayCutoffHour = 4),
        )

        // Late at night with 4 AM cutoff -> targets tomorrow 04:00:05
        val atElevenPm = ZonedDateTime.of(2026, 12, 6, 23, 0, 0, 0, zone)
        assertEquals(
            (5L * 3600L + 5L) * 1000L,
            LogicalClock.delayUntilNextRolloverMillis(atElevenPm, dayCutoffHour = 4),
        )

        // With cutoff = 0 (Midnight) -> targets tomorrow 00:00:05
        val atNoon = ZonedDateTime.of(2026, 12, 6, 12, 0, 0, 0, zone)
        assertEquals(
            (12L * 3600L + 5L) * 1000L,
            LogicalClock.delayUntilNextRolloverMillis(atNoon, dayCutoffHour = 0),
        )
    }

    @Test
    fun `sanitizeCutoffHour and formatCutoffHourLabel handle bounds and display text`() {
        assertEquals(0, LogicalClock.sanitizeCutoffHour(-2))
        assertEquals(4, LogicalClock.sanitizeCutoffHour(4))
        assertEquals(6, LogicalClock.sanitizeCutoffHour(12))

        assertEquals("Midnight", LogicalClock.formatCutoffHourLabel(0))
        assertEquals("4:00 AM", LogicalClock.formatCutoffHourLabel(4))
    }
}
