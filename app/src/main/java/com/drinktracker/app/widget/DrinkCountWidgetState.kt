package com.drinktracker.app.widget

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalDate

object DrinkCountWidgetState {
    val KEY_DATE = stringPreferencesKey("widget_date")
    val KEY_ACTUAL_DRINKS = intPreferencesKey("widget_actual_drinks")

    fun resolveDisplayCount(
        storedDate: String?,
        storedActualDrinks: Int?,
        today: LocalDate,
    ): Int? {
        return if (storedDate == today.toString()) storedActualDrinks else null
    }

    fun formatDisplayCount(actualDrinks: Int?): String {
        return actualDrinks?.toString() ?: "—"
    }
}
