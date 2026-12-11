package com.drinktracker.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.drinktracker.app.DrinkTrackerApplication
import com.drinktracker.app.domain.LogicalClock
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime

class DecrementTodayDrinkAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val app = context.applicationContext as? DrinkTrackerApplication ?: return
        val cutoffHour = app.container.userPreferencesRepository.preferencesFlow.first().dayCutoffHour
        val today = LogicalClock.logicalDate(LocalDateTime.now(), cutoffHour)
        val currentActual = app.container.dailyRecordRepository.getByDate(today)?.actualDrinks
        if (DrinkCountWidgetState.canDecrement(currentActual)) {
            app.container.dailyRecordRepository.adjustActualDrinks(today, -1)
        }
    }
}
