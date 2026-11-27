package com.drinktracker.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Today
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector? = null,
) {
    Today(route = "today", label = "Today", icon = Icons.Outlined.Today),
    WeekPlan(route = "week_plan", label = "Week Plan", icon = Icons.Outlined.CalendarMonth),
    History(route = "history", label = "History", icon = Icons.Outlined.History),
    Settings(route = "settings", label = "Settings", icon = null);

    companion object {
        val bottomTabs = listOf(Today, WeekPlan, History)

        fun fromRoute(route: String?): AppDestination {
            return entries.firstOrNull { it.route == route } ?: Today
        }
    }
}
