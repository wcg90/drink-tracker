package com.drinktracker.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.drinktracker.app.DrinkTrackerApplication
import java.time.LocalDate

class IncrementTodayDrinkAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val app = context.applicationContext as? DrinkTrackerApplication ?: return
        val today = LocalDate.now()
        app.container.dailyRecordRepository.adjustActualDrinks(today, 1)
    }
}
