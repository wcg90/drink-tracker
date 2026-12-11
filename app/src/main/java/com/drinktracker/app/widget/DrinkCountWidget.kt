package com.drinktracker.app.widget

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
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
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.drinktracker.app.DrinkTrackerApplication
import com.drinktracker.app.MainActivity
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.ui.theme.DarkColorScheme
import com.drinktracker.app.ui.theme.LightColorScheme
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime

class DrinkCountWidget : GlanceAppWidget() {

    companion object {
        private val COMPACT_SIZE = DpSize(40.dp, 40.dp)
        private val EXPANDED_SIZE = DpSize(110.dp, 40.dp)
    }

    override val stateDefinition = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, EXPANDED_SIZE),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as? DrinkTrackerApplication)?.container
        val cutoffHour = container
            ?.userPreferencesRepository
            ?.preferencesFlow
            ?.first()
            ?.dayCutoffHour
            ?: LogicalClock.DEFAULT_CUTOFF_HOUR
        val today = LogicalClock.logicalDate(LocalDateTime.now(), cutoffHour)
        val todayIso = today.toString()
        val todayRecord = container
            ?.dailyRecordRepository
            ?.getByDate(today)
        val actualDrinks = todayRecord?.actualDrinks
        val plannedDrinks = todayRecord?.plannedDrinks

        val currentPrefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        if (currentPrefs[DrinkCountWidgetState.KEY_DATE] != todayIso ||
            currentPrefs[DrinkCountWidgetState.KEY_ACTUAL_DRINKS] != actualDrinks ||
            currentPrefs[DrinkCountWidgetState.KEY_PLANNED_DRINKS] != plannedDrinks ||
            currentPrefs[DrinkCountWidgetState.KEY_CUTOFF_HOUR] != cutoffHour
        ) {
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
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

        runCatching { DrinkCountWidgetUpdater.scheduleNextMidnightRefresh(context) }

        provideContent {
            DrinkTrackerGlanceTheme {
                val prefs = currentState<Preferences>()
                val effectiveCutoff = prefs[DrinkCountWidgetState.KEY_CUTOFF_HOUR]
                    ?: LogicalClock.DEFAULT_CUTOFF_HOUR
                val currentDay = LogicalClock.logicalDate(LocalDateTime.now(), effectiveCutoff)
                val displayCount = DrinkCountWidgetState.resolveDisplayCount(
                    storedDate = prefs[DrinkCountWidgetState.KEY_DATE],
                    storedActualDrinks = prefs[DrinkCountWidgetState.KEY_ACTUAL_DRINKS],
                    today = currentDay,
                )
                val plannedCount = DrinkCountWidgetState.resolvePlannedCount(
                    storedDate = prefs[DrinkCountWidgetState.KEY_DATE],
                    storedPlannedDrinks = prefs[DrinkCountWidgetState.KEY_PLANNED_DRINKS],
                    today = currentDay,
                )
                if (LocalSize.current.width >= EXPANDED_SIZE.width) {
                    ExpandedDrinkCountWidgetContent(
                        actualDrinks = displayCount,
                        plannedDrinks = plannedCount,
                    )
                } else {
                    CompactDrinkCountWidgetContent(actualDrinks = displayCount)
                }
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
private fun CompactDrinkCountWidgetContent(actualDrinks: Int?) {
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

@Composable
private fun ExpandedDrinkCountWidgetContent(
    actualDrinks: Int?,
    plannedDrinks: Int?,
) {
    val isOverPlan = DrinkCountWidgetState.isOverPlan(actualDrinks, plannedDrinks)
    val canDecrement = DrinkCountWidgetState.canDecrement(actualDrinks)

    val containerColor = if (isOverPlan) {
        GlanceTheme.colors.errorContainer
    } else {
        GlanceTheme.colors.primaryContainer
    }
    val contentColor = if (isOverPlan) {
        GlanceTheme.colors.onErrorContainer
    } else {
        GlanceTheme.colors.onPrimaryContainer
    }
    val activeButtonContainer = if (isOverPlan) {
        GlanceTheme.colors.error
    } else {
        GlanceTheme.colors.primary
    }
    val activeButtonContent = if (isOverPlan) {
        GlanceTheme.colors.onError
    } else {
        GlanceTheme.colors.onPrimary
    }

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val decrementModifier = GlanceModifier
            .size(36.dp)
            .cornerRadius(18.dp)
            .background(
                if (canDecrement) activeButtonContainer else GlanceTheme.colors.surfaceVariant,
            )
            .let { base ->
                if (canDecrement) {
                    base.clickable(actionRunCallback<DecrementTodayDrinkAction>())
                } else {
                    base
                }
            }

        Box(
            modifier = decrementModifier,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "-1",
                maxLines = 1,
                style = TextStyle(
                    color = if (canDecrement) activeButtonContent else GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }

        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .fillMaxHeight()
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = DrinkCountWidgetState.formatExpandedCount(actualDrinks, plannedDrinks),
                maxLines = 1,
                style = TextStyle(
                    color = contentColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = if (isOverPlan) "Over plan" else "Today",
                maxLines = 1,
                style = TextStyle(
                    color = contentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }

        Box(
            modifier = GlanceModifier
                .size(36.dp)
                .cornerRadius(18.dp)
                .background(activeButtonContainer)
                .clickable(actionRunCallback<IncrementTodayDrinkAction>()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "+1",
                maxLines = 1,
                style = TextStyle(
                    color = activeButtonContent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}
