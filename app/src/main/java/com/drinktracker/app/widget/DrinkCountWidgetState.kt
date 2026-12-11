package com.drinktracker.app.widget

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalDate

object DrinkCountWidgetState {
    val KEY_DATE = stringPreferencesKey("widget_date")
    val KEY_ACTUAL_DRINKS = intPreferencesKey("widget_actual_drinks")
    val KEY_PLANNED_DRINKS = intPreferencesKey("widget_planned_drinks")
    val KEY_CUTOFF_HOUR = intPreferencesKey("widget_day_cutoff_hour")

    fun resolveDisplayCount(
        storedDate: String?,
        storedActualDrinks: Int?,
        today: LocalDate,
    ): Int? {
        return if (storedDate == today.toString()) storedActualDrinks else null
    }

    fun resolvePlannedCount(
        storedDate: String?,
        storedPlannedDrinks: Int?,
        today: LocalDate,
    ): Int? {
        return if (storedDate == today.toString()) storedPlannedDrinks else null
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
}
