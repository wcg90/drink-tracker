package com.drinktracker.app.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.drinktracker.app.DrinkTrackerApplication
import com.drinktracker.app.domain.LogicalClock
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object DrinkCountWidgetUpdater {

    const val MIDNIGHT_REFRESH_WORK_NAME = "drink_count_widget_midnight_refresh"

    suspend fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val container = (appContext as? DrinkTrackerApplication)?.container
        val cutoffHour = container
            ?.userPreferencesRepository
            ?.preferencesFlow
            ?.first()
            ?.dayCutoffHour
            ?: LogicalClock.DEFAULT_CUTOFF_HOUR
        val today = LogicalClock.logicalDate(LocalDateTime.now(), cutoffHour)
        val todayRecord = container
            ?.dailyRecordRepository
            ?.getByDate(today)
        val actualDrinks = todayRecord?.actualDrinks
        val plannedDrinks = todayRecord?.plannedDrinks

        val manager = GlanceAppWidgetManager(appContext)
        val glanceIds = manager.getGlanceIds(DrinkCountWidget::class.java)
        val todayIso = today.toString()

        glanceIds.forEach { glanceId ->
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[DrinkCountWidgetState.KEY_DATE] = todayIso
                    this[DrinkCountWidgetState.KEY_CUTOFF_HOUR] = cutoffHour
                    if (actualDrinks != null) {
                        this[DrinkCountWidgetState.KEY_ACTUAL_DRINKS] = actualDrinks
                    } else {
                        remove(DrinkCountWidgetState.KEY_ACTUAL_DRINKS)
                    }
                    if (plannedDrinks != null) {
                        this[DrinkCountWidgetState.KEY_PLANNED_DRINKS] = plannedDrinks
                    } else {
                        remove(DrinkCountWidgetState.KEY_PLANNED_DRINKS)
                    }
                }
            }
        }

        DrinkCountWidget().updateAll(appContext)
    }

    fun calculateDelayUntilNextMidnightMillis(
        now: ZonedDateTime,
        dayCutoffHour: Int = 0,
    ): Long {
        return LogicalClock.delayUntilNextRolloverMillis(now, dayCutoffHour)
    }

    suspend fun scheduleNextMidnightRefresh(context: Context) {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)
        val glanceIds = manager.getGlanceIds(DrinkCountWidget::class.java)
        if (glanceIds.isEmpty()) {
            cancelMidnightRefresh(appContext)
            return
        }

        val cutoffHour = (appContext as? DrinkTrackerApplication)
            ?.container
            ?.userPreferencesRepository
            ?.preferencesFlow
            ?.first()
            ?.dayCutoffHour
            ?: LogicalClock.DEFAULT_CUTOFF_HOUR

        val delayMillis = calculateDelayUntilNextMidnightMillis(
            now = ZonedDateTime.now(),
            dayCutoffHour = cutoffHour,
        )
        val request = OneTimeWorkRequestBuilder<WidgetMidnightRefreshWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            MIDNIGHT_REFRESH_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelMidnightRefresh(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(MIDNIGHT_REFRESH_WORK_NAME)
    }
}
