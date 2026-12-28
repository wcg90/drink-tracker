package com.drinktracker.app.notifications

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.domain.LastNightRecoverySummary
import com.drinktracker.app.domain.RecoveryStatsCalculator
import com.drinktracker.app.domain.WeekSummary
import kotlin.math.roundToInt

data class ReminderContent(
    val title: String,
    val body: String,
)

object CheckInReminderContentBuilder {

    fun build(
        todayRecord: DailyRecordEntity?,
        yesterdayRecord: DailyRecordEntity?,
        weekSummary: WeekSummary?,
        currentDryStreak: Int,
        lastNightRecovery: LastNightRecoverySummary?,
        hasAnyPriorRecords: Boolean,
    ): ReminderContent {
        val todayPlanned = todayRecord?.plannedDrinks
        val backToBack = lastNightRecovery?.isBackToBackWarning == true

        val title: String
        val primaryBody: String

        when {
            todayPlanned == 0 -> {
                title = "Planned Dry Day"
                primaryBody = when {
                    backToBack -> {
                        val hrDelta = lastNightRecovery?.sleepingHrDeltaVsDry
                        if (hrDelta != null && hrDelta >= RecoveryStatsCalculator.ELEVATED_HR_DELTA_BPM) {
                            "Last night's sleep HR was +${hrDelta.roundToInt()} bpm — protect tonight's recovery."
                        } else {
                            "Take a recovery night after drinking yesterday."
                        }
                    }
                    currentDryStreak >= 2 -> {
                        "Keep your ${currentDryStreak}-day dry streak going."
                    }
                    weekSummary != null && weekSummary.plannedDryDays > 0 -> {
                        val projectedDryDays = weekSummary.actualDryDays + 1
                        if (projectedDryDays <= weekSummary.plannedDryDays) {
                            "Log today to hit $projectedDryDays/${weekSummary.plannedDryDays} planned dry days this week."
                        } else {
                            "Already hit ${weekSummary.actualDryDays}/${weekSummary.plannedDryDays} planned dry days — ready to log another?"
                        }
                    }
                    else -> {
                        "Ready to mark today as a Dry Day?"
                    }
                }
            }
            todayPlanned != null && todayPlanned > 0 -> {
                title = "Daily Check-In · Planned: $todayPlanned"
                val base = if (weekSummary != null && weekSummary.plannedDaysCount > 0) {
                    val remaining = weekSummary.totalPlannedDrinks - weekSummary.totalActualDrinks
                    when {
                        remaining > 0 -> "$remaining of ${weekSummary.totalPlannedDrinks} weekly drinks remaining."
                        remaining == 0 -> "Weekly plan reached (${weekSummary.totalActualDrinks}/${weekSummary.totalPlannedDrinks})."
                        else -> "Over weekly plan (${weekSummary.totalActualDrinks}/${weekSummary.totalPlannedDrinks})."
                    }
                } else {
                    "Take a moment to log today's drinks."
                }
                primaryBody = if (backToBack) {
                    "$base Heads up: you drank yesterday."
                } else {
                    base
                }
            }
            else -> {
                title = "Daily Check-In"
                primaryBody = when {
                    backToBack -> {
                        "You drank yesterday — log today's drinks or take a recovery night."
                    }
                    currentDryStreak >= 2 -> {
                        "You're on a ${currentDryStreak}-day dry streak. Log today to keep it rolling."
                    }
                    weekSummary != null && weekSummary.plannedDaysCount > 0 -> {
                        if (weekSummary.totalPlannedDrinks > 0) {
                            "${weekSummary.totalActualDrinks}/${weekSummary.totalPlannedDrinks} drinks logged so far this week."
                        } else {
                            "${weekSummary.actualDryDays}/${weekSummary.plannedDryDays} planned dry days logged so far this week."
                        }
                    }
                    else -> {
                        "Take a moment to log today's drinks or mark a dry day."
                    }
                }
            }
        }

        val fullBody = if (hasAnyPriorRecords && yesterdayRecord?.actualDrinks == null) {
            "$primaryBody Yesterday is still unlogged."
        } else {
            primaryBody
        }

        return ReminderContent(title = title, body = fullBody)
    }
}
