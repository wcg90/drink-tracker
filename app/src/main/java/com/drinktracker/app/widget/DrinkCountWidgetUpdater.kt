package com.drinktracker.app.widget

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.drinktracker.app.DrinkTrackerApplication
import com.drinktracker.app.di.AppContainer
import com.drinktracker.app.domain.HistoryStatsCalculator
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.domain.RecoveryStatsCalculator
import com.drinktracker.app.domain.WeekCalculator
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

internal data class WidgetSnapshot(
    val todayIso: String,
    val cutoffHour: Int,
    val actualDrinks: Int?,
    val plannedDrinks: Int?,
    val weekActualDrinks: Int,
    val weekPlannedDrinks: Int,
    val weekPlannedDaysCount: Int,
    val weekActualDryDays: Int,
    val weekPlannedDryDays: Int,
    val currentDryStreak: Int,
    val lastNightSleepMinutes: Int?,
    val lastNightHrDeltaBpm: Int?,
    val lastNightBackToBack: Boolean,
    val lastNightHighStrain: Boolean,
)

object DrinkCountWidgetUpdater {

    const val MIDNIGHT_REFRESH_WORK_NAME = "drink_count_widget_midnight_refresh"

    internal suspend fun computeSnapshot(container: AppContainer?): WidgetSnapshot {
        val prefs = container?.userPreferencesRepository?.preferencesFlow?.first()
        val cutoffHour = prefs?.dayCutoffHour ?: LogicalClock.DEFAULT_CUTOFF_HOUR
        val today = LogicalClock.logicalDate(LocalDateTime.now(), cutoffHour)
        val todayIso = today.toString()

        if (container == null || prefs == null) {
            return WidgetSnapshot(
                todayIso = todayIso,
                cutoffHour = cutoffHour,
                actualDrinks = null,
                plannedDrinks = null,
                weekActualDrinks = 0,
                weekPlannedDrinks = 0,
                weekPlannedDaysCount = 0,
                weekActualDryDays = 0,
                weekPlannedDryDays = 0,
                currentDryStreak = 0,
                lastNightSleepMinutes = null,
                lastNightHrDeltaBpm = null,
                lastNightBackToBack = false,
                lastNightHighStrain = false,
            )
        }

        val allRecords = container.dailyRecordRepository.getAll()
        val allRecoveries = container.overnightRecoveryRepository.getAll()

        val recordsByDate = allRecords.mapNotNull { entity ->
            runCatching { LocalDate.parse(entity.date) }.getOrNull()?.let { it to entity }
        }.toMap()
        val todayRecord = recordsByDate[today]

        val weekStart = WeekCalculator.weekStartFor(today, prefs.weekStartDay)
        val weekEnd = WeekCalculator.weekEndFor(weekStart)
        val weekRecordsByDate = recordsByDate.filterKeys { date ->
            !date.isBefore(weekStart) && !date.isAfter(weekEnd)
        }
        val weekSummary = WeekCalculator.summarizeWeek(weekStart, weekRecordsByDate)

        val currentDryStreak = HistoryStatsCalculator.calculate(
            records = allRecords,
            completedWeeks = emptyList(),
            today = today,
        ).currentDryStreak

        val yesterday = today.minusDays(1)
        val recoveryByIso = allRecoveries.associateBy { it.date }
        val dryBaseline = RecoveryStatsCalculator.calculate(
            records = allRecords,
            recoveryByDate = recoveryByIso,
        ).dryNights
        val lastNight = RecoveryStatsCalculator.buildLastNightSummary(
            yesterdayDate = yesterday,
            yesterdayRecord = recordsByDate[yesterday],
            yesterdayRecovery = recoveryByIso[yesterday.toString()],
            dryBaseline = dryBaseline,
            recordsByDate = recordsByDate,
        )

        return WidgetSnapshot(
            todayIso = todayIso,
            cutoffHour = cutoffHour,
            actualDrinks = todayRecord?.actualDrinks,
            plannedDrinks = todayRecord?.plannedDrinks,
            weekActualDrinks = weekSummary.totalActualDrinks,
            weekPlannedDrinks = weekSummary.totalPlannedDrinks,
            weekPlannedDaysCount = weekSummary.plannedDaysCount,
            weekActualDryDays = weekSummary.actualDryDays,
            weekPlannedDryDays = weekSummary.plannedDryDays,
            currentDryStreak = currentDryStreak,
            lastNightSleepMinutes = lastNight?.sleepDurationMinutes,
            lastNightHrDeltaBpm = lastNight?.sleepingHrDeltaVsDry?.roundToInt(),
            lastNightBackToBack = lastNight?.isBackToBackWarning ?: false,
            lastNightHighStrain = lastNight?.isHighStrain ?: false,
        )
    }

    internal fun matchesSnapshot(prefs: Preferences, snapshot: WidgetSnapshot): Boolean {
        return prefs[DrinkCountWidgetState.KEY_DATE] == snapshot.todayIso &&
            prefs[DrinkCountWidgetState.KEY_CUTOFF_HOUR] == snapshot.cutoffHour &&
            prefs[DrinkCountWidgetState.KEY_ACTUAL_DRINKS] == snapshot.actualDrinks &&
            prefs[DrinkCountWidgetState.KEY_PLANNED_DRINKS] == snapshot.plannedDrinks &&
            prefs[DrinkCountWidgetState.KEY_WEEK_ACTUAL_DRINKS] == snapshot.weekActualDrinks &&
            prefs[DrinkCountWidgetState.KEY_WEEK_PLANNED_DRINKS] == snapshot.weekPlannedDrinks &&
            prefs[DrinkCountWidgetState.KEY_WEEK_PLANNED_DAYS_COUNT] == snapshot.weekPlannedDaysCount &&
            prefs[DrinkCountWidgetState.KEY_WEEK_ACTUAL_DRY_DAYS] == snapshot.weekActualDryDays &&
            prefs[DrinkCountWidgetState.KEY_WEEK_PLANNED_DRY_DAYS] == snapshot.weekPlannedDryDays &&
            prefs[DrinkCountWidgetState.KEY_CURRENT_DRY_STREAK] == snapshot.currentDryStreak &&
            prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_SLEEP_MINUTES] == snapshot.lastNightSleepMinutes &&
            prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_HR_DELTA_BPM] == snapshot.lastNightHrDeltaBpm &&
            prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_BACK_TO_BACK] == snapshot.lastNightBackToBack &&
            prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_HIGH_STRAIN] == snapshot.lastNightHighStrain
    }

    internal fun writeSnapshot(prefs: MutablePreferences, snapshot: WidgetSnapshot) {
        prefs[DrinkCountWidgetState.KEY_DATE] = snapshot.todayIso
        prefs[DrinkCountWidgetState.KEY_CUTOFF_HOUR] = snapshot.cutoffHour
        prefs.setOrRemove(DrinkCountWidgetState.KEY_ACTUAL_DRINKS, snapshot.actualDrinks)
        prefs.setOrRemove(DrinkCountWidgetState.KEY_PLANNED_DRINKS, snapshot.plannedDrinks)
        prefs[DrinkCountWidgetState.KEY_WEEK_ACTUAL_DRINKS] = snapshot.weekActualDrinks
        prefs[DrinkCountWidgetState.KEY_WEEK_PLANNED_DRINKS] = snapshot.weekPlannedDrinks
        prefs[DrinkCountWidgetState.KEY_WEEK_PLANNED_DAYS_COUNT] = snapshot.weekPlannedDaysCount
        prefs[DrinkCountWidgetState.KEY_WEEK_ACTUAL_DRY_DAYS] = snapshot.weekActualDryDays
        prefs[DrinkCountWidgetState.KEY_WEEK_PLANNED_DRY_DAYS] = snapshot.weekPlannedDryDays
        prefs[DrinkCountWidgetState.KEY_CURRENT_DRY_STREAK] = snapshot.currentDryStreak
        prefs.setOrRemove(DrinkCountWidgetState.KEY_LAST_NIGHT_SLEEP_MINUTES, snapshot.lastNightSleepMinutes)
        prefs.setOrRemove(DrinkCountWidgetState.KEY_LAST_NIGHT_HR_DELTA_BPM, snapshot.lastNightHrDeltaBpm)
        prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_BACK_TO_BACK] = snapshot.lastNightBackToBack
        prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_HIGH_STRAIN] = snapshot.lastNightHighStrain
    }

    private fun <T> MutablePreferences.setOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value != null) {
            this[key] = value
        } else {
            remove(key)
        }
    }

    suspend fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)
        val glanceIds = manager.getGlanceIds(DrinkCountWidget::class.java)
        if (glanceIds.isEmpty()) return

        val container = (appContext as? DrinkTrackerApplication)?.container
        val snapshot = computeSnapshot(container)

        glanceIds.forEach { glanceId ->
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    writeSnapshot(this, snapshot)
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
