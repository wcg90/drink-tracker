package com.drinktracker.app.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class DrinkCountWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DrinkCountWidget()

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        DrinkCountWidgetUpdater.cancelMidnightRefresh(context)
    }
}
