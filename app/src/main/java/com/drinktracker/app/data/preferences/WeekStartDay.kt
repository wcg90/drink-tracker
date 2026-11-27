package com.drinktracker.app.data.preferences

import java.time.DayOfWeek

enum class WeekStartDay(val dayOfWeek: DayOfWeek) {
    MONDAY(DayOfWeek.MONDAY),
    SUNDAY(DayOfWeek.SUNDAY),
}
