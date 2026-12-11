package com.drinktracker.app.domain

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime

object LogicalClock {

    const val MIN_CUTOFF_HOUR = 0
    const val MAX_CUTOFF_HOUR = 6
    const val DEFAULT_CUTOFF_HOUR = 4
    val SUPPORTED_CUTOFF_HOURS = listOf(0, 2, 3, 4, 5)

    fun sanitizeCutoffHour(cutoffHour: Int): Int {
        return cutoffHour.coerceIn(MIN_CUTOFF_HOUR, MAX_CUTOFF_HOUR)
    }

    fun logicalDate(
        now: LocalDateTime = LocalDateTime.now(),
        dayCutoffHour: Int,
    ): LocalDate {
        val cutoff = sanitizeCutoffHour(dayCutoffHour)
        return if (cutoff > 0 && now.hour < cutoff) {
            now.toLocalDate().minusDays(1)
        } else {
            now.toLocalDate()
        }
    }

    fun logicalDate(
        now: ZonedDateTime,
        dayCutoffHour: Int,
    ): LocalDate {
        return logicalDate(now.toLocalDateTime(), dayCutoffHour)
    }

    fun isInLateNightWindow(
        now: LocalDateTime = LocalDateTime.now(),
        dayCutoffHour: Int,
    ): Boolean {
        val cutoff = sanitizeCutoffHour(dayCutoffHour)
        return cutoff > 0 && now.hour < cutoff
    }

    fun delayUntilNextRolloverMillis(
        now: ZonedDateTime,
        dayCutoffHour: Int,
    ): Long {
        val cutoff = sanitizeCutoffHour(dayCutoffHour)
        val todayCutoff = now.toLocalDate().atTime(cutoff, 0).atZone(now.zone).plusSeconds(5)
        val target = if (now.isBefore(todayCutoff)) {
            todayCutoff
        } else {
            now.toLocalDate().plusDays(1).atTime(cutoff, 0).atZone(now.zone).plusSeconds(5)
        }
        return Duration.between(now, target).toMillis().coerceAtLeast(1_000L)
    }

    fun formatCutoffHourLabel(cutoffHour: Int): String {
        val cutoff = sanitizeCutoffHour(cutoffHour)
        return if (cutoff == 0) "Midnight" else "$cutoff:00 AM"
    }
}
