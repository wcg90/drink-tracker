package com.drinktracker.app.widget

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.drinktracker.app.DrinkTrackerApplication
import com.drinktracker.app.ui.theme.DarkColorScheme
import com.drinktracker.app.ui.theme.LightColorScheme
import java.time.LocalDate

class DrinkCountWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = LocalDate.now()
        val todayIso = today.toString()
        val actualDrinks = (context.applicationContext as? DrinkTrackerApplication)
            ?.container
            ?.dailyRecordRepository
            ?.getByDate(today)
            ?.actualDrinks

        val currentPrefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        if (currentPrefs[DrinkCountWidgetState.KEY_DATE] != todayIso ||
            currentPrefs[DrinkCountWidgetState.KEY_ACTUAL_DRINKS] != actualDrinks
        ) {
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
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

        provideContent {
            DrinkTrackerGlanceTheme {
                val prefs = currentState<Preferences>()
                val displayCount = DrinkCountWidgetState.resolveDisplayCount(
                    storedDate = prefs[DrinkCountWidgetState.KEY_DATE],
                    storedActualDrinks = prefs[DrinkCountWidgetState.KEY_ACTUAL_DRINKS],
                    today = LocalDate.now(),
                )
                DrinkCountWidgetContent(actualDrinks = displayCount)
            }
        }
    }
}

@Composable
private fun DrinkTrackerGlanceTheme(content: @Composable () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceTheme(content = content)
    } else {
        GlanceTheme(
            colors = ColorProviders(
                light = LightColorScheme,
                dark = DarkColorScheme,
            ),
            content = content,
        )
    }
}

@Composable
private fun DrinkCountWidgetContent(actualDrinks: Int?) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(GlanceTheme.colors.primaryContainer)
            .clickable(actionRunCallback<IncrementTodayDrinkAction>())
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = DrinkCountWidgetState.formatDisplayCount(actualDrinks),
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = "+1",
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}
