package com.drinktracker.app.widget

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalDate

object DrinkCountWidgetState {
    val KEY_DATE = stringPreferencesKey("widget_date")
    val KEY_ACTUAL_DRINKS = intPreferencesKey("widget_actual_drinks")
    val KEY_PLANNED_DRINKS = intPreferencesKey("widget_planned_drinks")
    val KEY_CUTOFF_HOUR = intPreferencesKey("widget_day_cutoff_hour")

    val KEY_WEEK_ACTUAL_DRINKS = intPreferencesKey("widget_week_actual_drinks")
    val KEY_WEEK_PLANNED_DRINKS = intPreferencesKey("widget_week_planned_drinks")
    val KEY_WEEK_PLANNED_DAYS_COUNT = intPreferencesKey("widget_week_planned_days_count")
    val KEY_WEEK_ACTUAL_DRY_DAYS = intPreferencesKey("widget_week_actual_dry_days")
    val KEY_WEEK_PLANNED_DRY_DAYS = intPreferencesKey("widget_week_planned_dry_days")
    val KEY_CURRENT_DRY_STREAK = intPreferencesKey("widget_current_dry_streak")

    val KEY_LAST_NIGHT_SLEEP_MINUTES = intPreferencesKey("widget_last_night_sleep_minutes")
    val KEY_LAST_NIGHT_HR_DELTA_BPM = intPreferencesKey("widget_last_night_hr_delta_bpm")
    val KEY_LAST_NIGHT_BACK_TO_BACK = booleanPreferencesKey("widget_last_night_back_to_back")
    val KEY_LAST_NIGHT_HIGH_STRAIN = booleanPreferencesKey("widget_last_night_high_strain")

    fun resolveDisplayCount(
        storedDate: String?,
        storedActualDrinks: Int?,
        today: LocalDate,
    ): Int? {
        return resolveIntIfSameDay(storedDate, storedActualDrinks, today)
    }

    fun resolvePlannedCount(
        storedDate: String?,
        storedPlannedDrinks: Int?,
        today: LocalDate,
    ): Int? {
        return resolveIntIfSameDay(storedDate, storedPlannedDrinks, today)
    }

    fun resolveIntIfSameDay(
        storedDate: String?,
        value: Int?,
        today: LocalDate,
    ): Int? {
        return if (storedDate == today.toString()) value else null
    }

    fun resolveBooleanIfSameDay(
        storedDate: String?,
        value: Boolean?,
        today: LocalDate,
    ): Boolean {
        return storedDate == today.toString() && value == true
    }

    fun shouldShowDryButton(actualDrinks: Int?): Boolean {
        return actualDrinks == null
    }

    fun isOverPlan(actualDrinks: Int?, plannedDrinks: Int?): Boolean {
        return actualDrinks != null && plannedDrinks != null && actualDrinks > plannedDrinks
    }

    fun canDecrement(actualDrinks: Int?): Boolean {
        return actualDrinks != null && actualDrinks > 0
    }

    fun formatDisplayCount(actualDrinks: Int?): String {
        return actualDrinks?.toString() ?: "—"
    }

    fun formatExpandedCount(actualDrinks: Int?, plannedDrinks: Int?): String {
        val actualText = formatDisplayCount(actualDrinks)
        return if (plannedDrinks != null) "$actualText / $plannedDrinks" else actualText
    }

    fun isLoggedDryDay(actualDrinks: Int?, plannedDrinks: Int?): Boolean {
        return actualDrinks == 0 && (plannedDrinks == null || plannedDrinks == 0)
    }

    fun formatExpandedHeadline(actualDrinks: Int?, plannedDrinks: Int?): String {
        return if (isLoggedDryDay(actualDrinks, plannedDrinks)) {
            "Dry"
        } else {
            formatExpandedCount(actualDrinks, plannedDrinks)
        }
    }

    fun formatExpandedSubtitle(
        actualDrinks: Int?,
        plannedDrinks: Int?,
        weekActual: Int,
        weekPlanned: Int,
        weekPlannedDaysCount: Int,
        dryStreak: Int,
    ): String {
        return when {
            isOverPlan(actualDrinks, plannedDrinks) -> "Over plan"
            isLoggedDryDay(actualDrinks, plannedDrinks) && dryStreak >= 2 -> "${dryStreak}d streak"
            weekPlannedDaysCount > 0 -> "$weekActual / $weekPlanned wk"
            else -> "Today"
        }
    }

    fun formatWeeklyDrinksText(
        weekActual: Int,
        weekPlanned: Int,
        plannedDaysCount: Int,
    ): String {
        return if (plannedDaysCount > 0) "$weekActual / $weekPlanned wk" else "$weekActual wk"
    }

    fun formatWeeklyDryText(
        actualDry: Int,
        plannedDry: Int,
        plannedDaysCount: Int,
        dryStreak: Int,
    ): String {
        val dryPart = if (plannedDaysCount > 0 && plannedDry > 0) {
            "$actualDry/$plannedDry dry"
        } else {
            "$actualDry dry"
        }
        return if (dryStreak >= 2) "$dryPart · ${dryStreak}d streak" else dryPart
    }

    fun formatLastNightBadge(
        sleepMinutes: Int?,
        hrDeltaBpm: Int?,
        isBackToBack: Boolean,
        isHighStrain: Boolean,
    ): String? {
        val parts = buildList {
            if (isBackToBack) {
                add("Drank yday")
            } else if (isHighStrain) {
                add("High strain")
            }
            sleepMinutes?.let { mins ->
                add("${mins / 60}h ${mins % 60}m")
            }
            hrDeltaBpm?.let { delta ->
                val prefix = if (delta >= 0) "+" else ""
                add("$prefix$delta bpm")
            }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    fun weeklyProgressFraction(weekActual: Int, weekPlanned: Int): Float {
        return when {
            weekPlanned > 0 -> (weekActual.toFloat() / weekPlanned.toFloat()).coerceIn(0f, 1f)
            weekActual > 0 -> 1f
            else -> 0f
        }
    }
}
