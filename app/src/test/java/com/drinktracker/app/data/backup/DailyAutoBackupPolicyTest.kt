package com.drinktracker.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyAutoBackupPolicyTest {

    private val zone = ZoneId.of("America/New_York")

    @Test
    fun `calculateInitialDelayMillis schedules same day when target time is in future`() {
        val now = ZonedDateTime.of(2026, 12, 6, 8, 30, 0, 0, zone)
        val delayMs = DailyAutoBackupPolicy.calculateInitialDelayMillis(
            now = now,
            hour = 10,
            minute = 0,
            forceNextDay = false,
        )
        assertEquals(90L * 60L * 1000L, delayMs)
    }

    @Test
    fun `calculateInitialDelayMillis rolls to next day when time passed or forceNextDay is true`() {
        val now = ZonedDateTime.of(2026, 12, 6, 11, 0, 0, 0, zone)
        val passedDelay = DailyAutoBackupPolicy.calculateInitialDelayMillis(
            now = now,
            hour = 10,
            minute = 0,
            forceNextDay = false,
        )
        assertEquals(23L * 60L * 60L * 1000L, passedDelay)

        val exactNow = ZonedDateTime.of(2026, 12, 6, 10, 0, 0, 0, zone)
        val forcedDelay = DailyAutoBackupPolicy.calculateInitialDelayMillis(
            now = exactNow,
            hour = 10,
            minute = 0,
            forceNextDay = true,
        )
        assertEquals(24L * 60L * 60L * 1000L, forcedDelay)
    }

    @Test
    fun `decideWorkerOutcome handles security errors without retrying and retries transient errors`() {
        assertEquals(
            DailyAutoBackupPolicy.AutoBackupWorkerDecision.SUCCESS,
            DailyAutoBackupPolicy.decideWorkerOutcome(
                isSecurityError = false,
                isTransientError = false,
                runAttemptCount = 0,
            ),
        )
        assertEquals(
            DailyAutoBackupPolicy.AutoBackupWorkerDecision.FAILURE_PERM_EXPIRED,
            DailyAutoBackupPolicy.decideWorkerOutcome(
                isSecurityError = true,
                isTransientError = false,
                runAttemptCount = 0,
            ),
        )
        assertEquals(
            DailyAutoBackupPolicy.AutoBackupWorkerDecision.RETRY,
            DailyAutoBackupPolicy.decideWorkerOutcome(
                isSecurityError = false,
                isTransientError = true,
                runAttemptCount = 1,
            ),
        )
        assertEquals(
            DailyAutoBackupPolicy.AutoBackupWorkerDecision.FAILURE_TRANSIENT_EXHAUSTED,
            DailyAutoBackupPolicy.decideWorkerOutcome(
                isSecurityError = false,
                isTransientError = true,
                runAttemptCount = DailyAutoBackupPolicy.MAX_RETRY_ATTEMPTS,
            ),
        )
    }
}
