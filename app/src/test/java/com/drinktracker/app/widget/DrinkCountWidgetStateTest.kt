package com.drinktracker.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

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
}
