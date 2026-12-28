package com.drinktracker.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drinktracker.app.DrinkTrackerApplication
import com.drinktracker.app.domain.HistoryStatsCalculator
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.domain.RecoveryStatsCalculator
import com.drinktracker.app.domain.WeekCalculator
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime

class DailyReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DrinkTrackerApplication ?: return Result.success()
        val container = app.container

        val prefs = container.userPreferencesRepository.preferencesFlow.first()
        if (!prefs.reminderEnabled) {
            return Result.success()
        }

        val logicalToday = LogicalClock.logicalDate(LocalDateTime.now(), prefs.dayCutoffHour)
        val todayRecord = container.dailyRecordRepository.getByDate(logicalToday)
        if (todayRecord?.actualDrinks == null) {
            val allRecords = container.dailyRecordRepository.getAll()
            val allRecoveries = container.overnightRecoveryRepository.getAll()

            val recordsByDate = allRecords.mapNotNull { entity ->
                runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { it to entity }
            }.toMap()
            val weekStart = WeekCalculator.weekStartFor(logicalToday, prefs.weekStartDay)
            val weekEnd = WeekCalculator.weekEndFor(weekStart)
            val weekRecordsByDate = recordsByDate.filterKeys { date ->
                !date.isBefore(weekStart) && !date.isAfter(weekEnd)
            }
            val weekSummary = WeekCalculator.summarizeWeek(weekStart, weekRecordsByDate)
            val currentDryStreak = HistoryStatsCalculator.calculate(
                records = allRecords,
                completedWeeks = emptyList(),
                today = logicalToday,
            ).currentDryStreak

            val yesterday = logicalToday.minusDays(1)
            val yesterdayRecord = recordsByDate[yesterday]
            val recoveryByIso = allRecoveries.associateBy { it.date }
            val dryBaseline = RecoveryStatsCalculator.calculate(
                records = allRecords,
                recoveryByDate = recoveryByIso,
            ).dryNights
            val lastNightRecovery = RecoveryStatsCalculator.buildLastNightSummary(
                yesterdayDate = yesterday,
                yesterdayRecord = yesterdayRecord,
                yesterdayRecovery = recoveryByIso[yesterday.toString()],
                dryBaseline = dryBaseline,
                recordsByDate = recordsByDate,
            )
            val hasAnyPriorRecords = recordsByDate.entries.any { (date, entity) ->
                date.isBefore(logicalToday) && entity.actualDrinks != null
            }

            val content = CheckInReminderContentBuilder.build(
                todayRecord = todayRecord,
                yesterdayRecord = yesterdayRecord,
                weekSummary = weekSummary,
                currentDryStreak = currentDryStreak,
                lastNightRecovery = lastNightRecovery,
                hasAnyPriorRecords = hasAnyPriorRecords,
            )
            NotificationHelper.showCheckInReminder(
                context = applicationContext,
                title = content.title,
                body = content.body,
                targetDate = logicalToday,
            )
        }

        container.reminderScheduler.syncSchedule(
            enabled = true,
            hour = prefs.reminderHour,
            minute = prefs.reminderMinute,
            forceNextDay = true,
        )

        return Result.success()
    }
}
