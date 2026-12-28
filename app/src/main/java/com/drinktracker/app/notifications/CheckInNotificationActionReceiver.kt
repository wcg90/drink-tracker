package com.drinktracker.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.drinktracker.app.DrinkTrackerApplication
import com.drinktracker.app.domain.LogicalClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

class CheckInNotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != ACTION_LOG_DRY_DAY && action != ACTION_ADD_ONE_DRINK) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? DrinkTrackerApplication ?: return@launch
                val cutoffHour = app.container.userPreferencesRepository.preferencesFlow
                    .first()
                    .dayCutoffHour
                val targetDate = resolveActionDate(
                    extraTargetDateIso = intent.getStringExtra(EXTRA_TARGET_DATE),
                    now = LocalDateTime.now(),
                    cutoffHour = cutoffHour,
                )
                when (action) {
                    ACTION_LOG_DRY_DAY -> {
                        app.container.dailyRecordRepository.markDryDayIfUnlogged(targetDate)
                    }
                    ACTION_ADD_ONE_DRINK -> {
                        app.container.dailyRecordRepository.adjustActualDrinks(targetDate, 1)
                    }
                }
                NotificationHelper.cancelCheckInReminder(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_LOG_DRY_DAY = "com.drinktracker.app.action.NOTIFICATION_LOG_DRY_DAY"
        const val ACTION_ADD_ONE_DRINK = "com.drinktracker.app.action.NOTIFICATION_ADD_ONE_DRINK"
        const val EXTRA_TARGET_DATE = "com.drinktracker.app.extra.NOTIFICATION_TARGET_DATE"

        internal fun resolveActionDate(
            extraTargetDateIso: String?,
            now: LocalDateTime,
            cutoffHour: Int,
        ): LocalDate {
            val parsed = extraTargetDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            return parsed ?: LogicalClock.logicalDate(now, cutoffHour)
        }
    }
}
