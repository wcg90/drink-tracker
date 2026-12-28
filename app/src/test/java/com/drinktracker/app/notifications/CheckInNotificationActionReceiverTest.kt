package com.drinktracker.app.notifications

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class CheckInNotificationActionReceiverTest {

    @Test
    fun `valid extra target date is preserved even after next morning cutoff rollover`() {
        val tappedNextMorning = LocalDateTime.of(2026, 12, 10, 8, 15)

        val resolved = CheckInNotificationActionReceiver.resolveActionDate(
            extraTargetDateIso = "2026-12-09",
            now = tappedNextMorning,
            cutoffHour = 4,
        )

        assertEquals(LocalDate.of(2026, 12, 9), resolved)
    }

    @Test
    fun `null or malformed extra falls back to logical date respecting cutoff hour`() {
        val afterMidnight = LocalDateTime.of(2026, 12, 10, 1, 30)
        val atCutoff = LocalDateTime.of(2026, 12, 10, 4, 0)

        assertEquals(
            LocalDate.of(2026, 12, 9),
            CheckInNotificationActionReceiver.resolveActionDate(
                extraTargetDateIso = null,
                now = afterMidnight,
                cutoffHour = 4,
            ),
        )
        assertEquals(
            LocalDate.of(2026, 12, 9),
            CheckInNotificationActionReceiver.resolveActionDate(
                extraTargetDateIso = "not-a-date",
                now = afterMidnight,
                cutoffHour = 4,
            ),
        )
        assertEquals(
            LocalDate.of(2026, 12, 10),
            CheckInNotificationActionReceiver.resolveActionDate(
                extraTargetDateIso = null,
                now = atCutoff,
                cutoffHour = 4,
            ),
        )
    }
}
