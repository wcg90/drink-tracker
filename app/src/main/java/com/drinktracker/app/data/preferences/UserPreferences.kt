package com.drinktracker.app.data.preferences

data class UserPreferences(
    val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val healthConnectSyncEnabled: Boolean = false,
)
