package com.drinktracker.app.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.drinktracker.app.DrinkTrackerApplication
import java.time.LocalDate

object DrinkCountWidgetUpdater {

    suspend fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val today = LocalDate.now()
        val actualDrinks = (appContext as? DrinkTrackerApplication)
            ?.container
            ?.dailyRecordRepository
            ?.getByDate(today)
            ?.actualDrinks

        val manager = GlanceAppWidgetManager(appContext)
        val glanceIds = manager.getGlanceIds(DrinkCountWidget::class.java)
        val todayIso = today.toString()

        glanceIds.forEach { glanceId ->
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[DrinkCountWidgetState.KEY_DATE] = todayIso
                    if (actualDrinks != null) {
                        this[DrinkCountWidgetState.KEY_ACTUAL_DRINKS] = actualDrinks
                    } else {
                        remove(DrinkCountWidgetState.KEY_ACTUAL_DRINKS)
                    }
                }
            }
        }

        DrinkCountWidget().updateAll(appContext)
    }
}
