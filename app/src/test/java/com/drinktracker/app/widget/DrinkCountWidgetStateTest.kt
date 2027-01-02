package com.drinktracker.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DrinkCountWidgetStateTest {

    @Test
    fun `formatDisplayCount formats null as em dash and integers as digits`() {
        assertEquals("—", DrinkCountWidgetState.formatDisplayCount(null))
        assertEquals("0", DrinkCountWidgetState.formatDisplayCount(0))
        assertEquals("3", DrinkCountWidgetState.formatDisplayCount(3))
    }

    @Test
    fun `resolveDisplayCount returns stored count only when stored date matches today`() {
        val today = LocalDate.of(2026, 11, 27)
        val yesterday = today.minusDays(1)

        assertEquals(2, DrinkCountWidgetState.resolveDisplayCount(today.toString(), 2, today))
        assertEquals(0, DrinkCountWidgetState.resolveDisplayCount(today.toString(), 0, today))
        assertNull(DrinkCountWidgetState.resolveDisplayCount(yesterday.toString(), 2, today))
        assertNull(DrinkCountWidgetState.resolveDisplayCount(null, 2, today))
        assertNull(DrinkCountWidgetState.resolveDisplayCount(today.toString(), null, today))
    }

    @Test
    fun `resolvePlannedCount returns stored plan only when stored date matches today`() {
        val today = LocalDate.of(2026, 11, 27)
        val yesterday = today.minusDays(1)

        assertEquals(2, DrinkCountWidgetState.resolvePlannedCount(today.toString(), 2, today))
        assertEquals(0, DrinkCountWidgetState.resolvePlannedCount(today.toString(), 0, today))
        assertNull(DrinkCountWidgetState.resolvePlannedCount(yesterday.toString(), 2, today))
        assertNull(DrinkCountWidgetState.resolvePlannedCount(null, 2, today))
        assertNull(DrinkCountWidgetState.resolvePlannedCount(today.toString(), null, today))
    }

    @Test
    fun `isOverPlan is true only when both counts are present and actual exceeds planned`() {
        assertTrue(DrinkCountWidgetState.isOverPlan(actualDrinks = 3, plannedDrinks = 2))
        assertTrue(DrinkCountWidgetState.isOverPlan(actualDrinks = 1, plannedDrinks = 0))

        assertFalse(DrinkCountWidgetState.isOverPlan(actualDrinks = 2, plannedDrinks = 2))
        assertFalse(DrinkCountWidgetState.isOverPlan(actualDrinks = 1, plannedDrinks = 2))
        assertFalse(DrinkCountWidgetState.isOverPlan(actualDrinks = 0, plannedDrinks = 0))
        assertFalse(DrinkCountWidgetState.isOverPlan(actualDrinks = 3, plannedDrinks = null))
        assertFalse(DrinkCountWidgetState.isOverPlan(actualDrinks = null, plannedDrinks = 2))
        assertFalse(DrinkCountWidgetState.isOverPlan(actualDrinks = null, plannedDrinks = null))
    }

    @Test
    fun `canDecrement is true only when actual drinks is positive`() {
        assertFalse(DrinkCountWidgetState.canDecrement(null))
        assertFalse(DrinkCountWidgetState.canDecrement(0))
        assertTrue(DrinkCountWidgetState.canDecrement(1))
        assertTrue(DrinkCountWidgetState.canDecrement(4))
    }

    @Test
    fun `formatExpandedCount shows actual over planned when planned is set and actual alone when unplanned`() {
        assertEquals("2 / 3", DrinkCountWidgetState.formatExpandedCount(actualDrinks = 2, plannedDrinks = 3))
        assertEquals("0 / 0", DrinkCountWidgetState.formatExpandedCount(actualDrinks = 0, plannedDrinks = 0))
        assertEquals("— / 2", DrinkCountWidgetState.formatExpandedCount(actualDrinks = null, plannedDrinks = 2))
        assertEquals("3", DrinkCountWidgetState.formatExpandedCount(actualDrinks = 3, plannedDrinks = null))
        assertEquals("—", DrinkCountWidgetState.formatExpandedCount(actualDrinks = null, plannedDrinks = null))
    }

    @Test
    fun `dry day headline and subtitle format cleanly`() {
        assertTrue(DrinkCountWidgetState.isLoggedDryDay(actualDrinks = 0, plannedDrinks = 0))
        assertTrue(DrinkCountWidgetState.isLoggedDryDay(actualDrinks = 0, plannedDrinks = null))
        assertFalse(DrinkCountWidgetState.isLoggedDryDay(actualDrinks = 0, plannedDrinks = 2))
        assertFalse(DrinkCountWidgetState.isLoggedDryDay(actualDrinks = null, plannedDrinks = 0))
        assertFalse(DrinkCountWidgetState.isLoggedDryDay(actualDrinks = 1, plannedDrinks = 0))

        assertEquals("Dry", DrinkCountWidgetState.formatExpandedHeadline(actualDrinks = 0, plannedDrinks = 0))
        assertEquals("Dry", DrinkCountWidgetState.formatExpandedHeadline(actualDrinks = 0, plannedDrinks = null))
        assertEquals("0 / 2", DrinkCountWidgetState.formatExpandedHeadline(actualDrinks = 0, plannedDrinks = 2))
        assertEquals("2 / 1", DrinkCountWidgetState.formatExpandedHeadline(actualDrinks = 2, plannedDrinks = 1))

        assertEquals(
            "Over plan",
            DrinkCountWidgetState.formatExpandedSubtitle(
                actualDrinks = 2,
                plannedDrinks = 1,
                weekActual = 3,
                weekPlanned = 4,
                weekPlannedDaysCount = 5,
                dryStreak = 0,
            ),
        )
        assertEquals(
            "3d streak",
            DrinkCountWidgetState.formatExpandedSubtitle(
                actualDrinks = 0,
                plannedDrinks = 0,
                weekActual = 1,
                weekPlanned = 4,
                weekPlannedDaysCount = 5,
                dryStreak = 3,
            ),
        )
        assertEquals(
            "1 / 4 wk",
            DrinkCountWidgetState.formatExpandedSubtitle(
                actualDrinks = 0,
                plannedDrinks = 0,
                weekActual = 1,
                weekPlanned = 4,
                weekPlannedDaysCount = 5,
                dryStreak = 1,
            ),
        )
        assertEquals(
            "Today",
            DrinkCountWidgetState.formatExpandedSubtitle(
                actualDrinks = 0,
                plannedDrinks = 0,
                weekActual = 0,
                weekPlanned = 0,
                weekPlannedDaysCount = 0,
                dryStreak = 0,
            ),
        )
    }

    @Test
    fun `calculateDelayUntilNextMidnightMillis targets 5 seconds after next midnight`() {
        val zone = ZoneId.of("America/New_York")
        val midday = ZonedDateTime.of(2026, 12, 6, 12, 0, 0, 0, zone)
        assertEquals(
            (12L * 3600L + 5L) * 1000L,
            DrinkCountWidgetUpdater.calculateDelayUntilNextMidnightMillis(midday),
        )

        val rightBeforeMidnight = ZonedDateTime.of(2026, 12, 6, 23, 59, 59, 0, zone)
        assertEquals(
            6_000L,
            DrinkCountWidgetUpdater.calculateDelayUntilNextMidnightMillis(rightBeforeMidnight),
        )
    }

    @Test
    fun `shouldShowDryButton is true only when today is unlogged`() {
        assertTrue(DrinkCountWidgetState.shouldShowDryButton(null))
        assertFalse(DrinkCountWidgetState.shouldShowDryButton(0))
        assertFalse(DrinkCountWidgetState.shouldShowDryButton(2))
    }

    @Test
    fun `weekly text and progress fraction helpers format accurately`() {
        assertEquals("4 / 6 wk", DrinkCountWidgetState.formatWeeklyDrinksText(4, 6, plannedDaysCount = 5))
        assertEquals("4 wk", DrinkCountWidgetState.formatWeeklyDrinksText(4, 0, plannedDaysCount = 0))

        assertEquals("3/4 dry · 5d streak", DrinkCountWidgetState.formatWeeklyDryText(3, 4, plannedDaysCount = 7, dryStreak = 5))
        assertEquals("3 dry", DrinkCountWidgetState.formatWeeklyDryText(3, 0, plannedDaysCount = 0, dryStreak = 1))

        assertEquals(0.5f, DrinkCountWidgetState.weeklyProgressFraction(3, 6), 0.001f)
        assertEquals(1f, DrinkCountWidgetState.weeklyProgressFraction(8, 6), 0.001f)
        assertEquals(1f, DrinkCountWidgetState.weeklyProgressFraction(2, 0), 0.001f)
        assertEquals(0f, DrinkCountWidgetState.weeklyProgressFraction(0, 0), 0.001f)
    }

    @Test
    fun `formatLastNightBadge includes warning, sleep duration, and HR delta when present`() {
        assertEquals(
            "Drank yday · 5h 30m · +6 bpm",
            DrinkCountWidgetState.formatLastNightBadge(
                sleepMinutes = 330,
                hrDeltaBpm = 6,
                isBackToBack = true,
                isHighStrain = false,
            ),
        )
        assertEquals(
            "High strain · 6h 0m · +9 bpm",
            DrinkCountWidgetState.formatLastNightBadge(
                sleepMinutes = 360,
                hrDeltaBpm = 9,
                isBackToBack = false,
                isHighStrain = true,
            ),
        )
        assertEquals(
            "7h 15m · -2 bpm",
            DrinkCountWidgetState.formatLastNightBadge(
                sleepMinutes = 435,
                hrDeltaBpm = -2,
                isBackToBack = false,
                isHighStrain = false,
            ),
        )
        assertNull(
            DrinkCountWidgetState.formatLastNightBadge(
                sleepMinutes = null,
                hrDeltaBpm = null,
                isBackToBack = false,
                isHighStrain = false,
            ),
        )
    }

    @Test
    fun `resolveBooleanIfSameDay returns true only for matching date`() {
        val today = LocalDate.of(2026, 12, 10)
        assertTrue(DrinkCountWidgetState.resolveBooleanIfSameDay(today.toString(), true, today))
        assertFalse(DrinkCountWidgetState.resolveBooleanIfSameDay(today.toString(), false, today))
        assertFalse(DrinkCountWidgetState.resolveBooleanIfSameDay(today.minusDays(1).toString(), true, today))
        assertFalse(DrinkCountWidgetState.resolveBooleanIfSameDay(null, true, today))
    }
}
