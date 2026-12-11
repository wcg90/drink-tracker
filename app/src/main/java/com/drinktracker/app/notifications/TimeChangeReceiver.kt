package com.drinktracker.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.drinktracker.app.DrinkTrackerApplication
import com.drinktracker.app.widget.DrinkCountWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TimeChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_DATE_CHANGED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? DrinkTrackerApplication ?: return@launch
                val prefs = app.container.userPreferencesRepository.preferencesFlow.first()
                app.container.reminderScheduler.syncSchedule(
                    enabled = prefs.reminderEnabled,
                    hour = prefs.reminderHour,
                    minute = prefs.reminderMinute,
                )
                app.container.dailyAutoBackupScheduler.syncSchedule(
                    enabled = prefs.autoBackupEnabled,
                    hasTargetUri = !prefs.autoBackupUri.isNullOrBlank(),
                    hour = prefs.autoBackupHour,
                    minute = prefs.autoBackupMinute,
                )
                runCatching { DrinkCountWidgetUpdater.refreshAll(context) }
                runCatching { DrinkCountWidgetUpdater.scheduleNextMidnightRefresh(context) }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
