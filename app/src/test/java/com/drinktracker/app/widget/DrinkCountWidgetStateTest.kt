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
}
