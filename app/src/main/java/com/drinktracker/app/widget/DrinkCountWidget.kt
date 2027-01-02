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
import androidx.glance.appwidget.LinearProgressIndicator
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
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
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
import java.time.LocalDateTime

class DrinkCountWidget : GlanceAppWidget() {

    companion object {
        private val COMPACT_SIZE = DpSize(40.dp, 40.dp)
        private val EXPANDED_SIZE = DpSize(110.dp, 40.dp)
        private val WIDE_SIZE = DpSize(240.dp, 40.dp)
        private val DASHBOARD_SIZE = DpSize(220.dp, 110.dp)
    }

    override val stateDefinition = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, EXPANDED_SIZE, WIDE_SIZE, DASHBOARD_SIZE),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as? DrinkTrackerApplication)?.container
        val snapshot = DrinkCountWidgetUpdater.computeSnapshot(container)

        val currentPrefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        if (!DrinkCountWidgetUpdater.matchesSnapshot(currentPrefs, snapshot)) {
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
                prefs.toMutablePreferences().apply {
                    DrinkCountWidgetUpdater.writeSnapshot(this, snapshot)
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
                val storedDate = prefs[DrinkCountWidgetState.KEY_DATE]

                val displayCount = DrinkCountWidgetState.resolveDisplayCount(
                    storedDate = storedDate,
                    storedActualDrinks = prefs[DrinkCountWidgetState.KEY_ACTUAL_DRINKS],
                    today = currentDay,
                )
                val plannedCount = DrinkCountWidgetState.resolvePlannedCount(
                    storedDate = storedDate,
                    storedPlannedDrinks = prefs[DrinkCountWidgetState.KEY_PLANNED_DRINKS],
                    today = currentDay,
                )
                val weekActual = DrinkCountWidgetState.resolveIntIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_WEEK_ACTUAL_DRINKS],
                    currentDay,
                ) ?: 0
                val weekPlanned = DrinkCountWidgetState.resolveIntIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_WEEK_PLANNED_DRINKS],
                    currentDay,
                ) ?: 0
                val weekPlannedDaysCount = DrinkCountWidgetState.resolveIntIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_WEEK_PLANNED_DAYS_COUNT],
                    currentDay,
                ) ?: 0
                val weekActualDryDays = DrinkCountWidgetState.resolveIntIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_WEEK_ACTUAL_DRY_DAYS],
                    currentDay,
                ) ?: 0
                val weekPlannedDryDays = DrinkCountWidgetState.resolveIntIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_WEEK_PLANNED_DRY_DAYS],
                    currentDay,
                ) ?: 0
                val currentDryStreak = DrinkCountWidgetState.resolveIntIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_CURRENT_DRY_STREAK],
                    currentDay,
                ) ?: 0
                val lastNightSleep = DrinkCountWidgetState.resolveIntIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_SLEEP_MINUTES],
                    currentDay,
                )
                val lastNightHrDelta = DrinkCountWidgetState.resolveIntIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_HR_DELTA_BPM],
                    currentDay,
                )
                val lastNightBackToBack = DrinkCountWidgetState.resolveBooleanIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_BACK_TO_BACK],
                    currentDay,
                )
                val lastNightHighStrain = DrinkCountWidgetState.resolveBooleanIfSameDay(
                    storedDate,
                    prefs[DrinkCountWidgetState.KEY_LAST_NIGHT_HIGH_STRAIN],
                    currentDay,
                )

                val size = LocalSize.current
                when {
                    size.height >= DASHBOARD_SIZE.height && size.width >= DASHBOARD_SIZE.width -> {
                        DashboardDrinkCountWidgetContent(
                            actualDrinks = displayCount,
                            plannedDrinks = plannedCount,
                            weekActual = weekActual,
                            weekPlanned = weekPlanned,
                            weekPlannedDaysCount = weekPlannedDaysCount,
                            weekActualDryDays = weekActualDryDays,
                            weekPlannedDryDays = weekPlannedDryDays,
                            dryStreak = currentDryStreak,
                            lastNightSleepMinutes = lastNightSleep,
                            lastNightHrDeltaBpm = lastNightHrDelta,
                            lastNightBackToBack = lastNightBackToBack,
                            lastNightHighStrain = lastNightHighStrain,
                        )
                    }
                    size.width >= WIDE_SIZE.width -> {
                        WideDrinkCountWidgetContent(
                            actualDrinks = displayCount,
                            plannedDrinks = plannedCount,
                            weekActual = weekActual,
                            weekPlanned = weekPlanned,
                            weekPlannedDaysCount = weekPlannedDaysCount,
                            weekActualDryDays = weekActualDryDays,
                            weekPlannedDryDays = weekPlannedDryDays,
                            dryStreak = currentDryStreak,
                        )
                    }
                    size.width >= EXPANDED_SIZE.width -> {
                        ExpandedDrinkCountWidgetContent(
                            actualDrinks = displayCount,
                            plannedDrinks = plannedCount,
                            weekActual = weekActual,
                            weekPlanned = weekPlanned,
                            weekPlannedDaysCount = weekPlannedDaysCount,
                            dryStreak = currentDryStreak,
                        )
                    }
                    else -> {
                        CompactDrinkCountWidgetContent(actualDrinks = displayCount)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DrinkTrackerGlanceTheme(content: @Composable () -> Unit) {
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
internal fun CompactDrinkCountWidgetContent(actualDrinks: Int?) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(GlanceTheme.colors.widgetBackground)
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
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = "+1",
                maxLines = 1,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

@Composable
internal fun ExpandedDrinkCountWidgetContent(
    actualDrinks: Int?,
    plannedDrinks: Int?,
    weekActual: Int = 0,
    weekPlanned: Int = 0,
    weekPlannedDaysCount: Int = 0,
    dryStreak: Int = 0,
) {
    val isOverPlan = DrinkCountWidgetState.isOverPlan(actualDrinks, plannedDrinks)
    val containerColor = if (isOverPlan) GlanceTheme.colors.errorContainer else GlanceTheme.colors.widgetBackground
    val contentColor = if (isOverPlan) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurface
    val secondaryColor = if (isOverPlan) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurfaceVariant

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmartLeftActionButton(actualDrinks = actualDrinks, isOverPlan = isOverPlan)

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
                text = "Drinks",
                maxLines = 1,
                style = TextStyle(
                    color = secondaryColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            Text(
                text = DrinkCountWidgetState.formatExpandedHeadline(actualDrinks, plannedDrinks),
                maxLines = 1,
                style = TextStyle(
                    color = contentColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = DrinkCountWidgetState.formatExpandedSubtitle(
                    actualDrinks = actualDrinks,
                    plannedDrinks = plannedDrinks,
                    weekActual = weekActual,
                    weekPlanned = weekPlanned,
                    weekPlannedDaysCount = weekPlannedDaysCount,
                    dryStreak = dryStreak,
                ),
                maxLines = 1,
                style = TextStyle(
                    color = secondaryColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }

        IncrementActionButton(isOverPlan = isOverPlan)
    }
}

@Composable
internal fun WideDrinkCountWidgetContent(
    actualDrinks: Int?,
    plannedDrinks: Int?,
    weekActual: Int,
    weekPlanned: Int,
    weekPlannedDaysCount: Int,
    weekActualDryDays: Int,
    weekPlannedDryDays: Int,
    dryStreak: Int,
) {
    val isOverPlan = DrinkCountWidgetState.isOverPlan(actualDrinks, plannedDrinks)
    val isWeekOver = weekPlannedDaysCount > 0 && weekActual > weekPlanned
    val containerColor = if (isOverPlan) GlanceTheme.colors.errorContainer else GlanceTheme.colors.widgetBackground
    val contentColor = if (isOverPlan) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurface
    val secondaryColor = if (isOverPlan) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurfaceVariant

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmartLeftActionButton(actualDrinks = actualDrinks, isOverPlan = isOverPlan)

        Spacer(modifier = GlanceModifier.width(6.dp))

        Column(
            modifier = GlanceModifier
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = DrinkCountWidgetState.formatExpandedHeadline(actualDrinks, plannedDrinks),
                maxLines = 1,
                style = TextStyle(
                    color = contentColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = if (isOverPlan) "Over" else "Today",
                maxLines = 1,
                style = TextStyle(
                    color = secondaryColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }

        Spacer(modifier = GlanceModifier.width(6.dp))

        IncrementActionButton(isOverPlan = isOverPlan)

        Spacer(modifier = GlanceModifier.width(10.dp))

        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .fillMaxHeight()
                .clickable(actionStartActivity<MainActivity>()),
            horizontalAlignment = Alignment.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = DrinkCountWidgetState.formatWeeklyDrinksText(weekActual, weekPlanned, weekPlannedDaysCount),
                maxLines = 1,
                style = TextStyle(
                    color = if (isWeekOver) GlanceTheme.colors.error else contentColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = DrinkCountWidgetState.formatWeeklyDryText(
                    actualDry = weekActualDryDays,
                    plannedDry = weekPlannedDryDays,
                    plannedDaysCount = weekPlannedDaysCount,
                    dryStreak = dryStreak,
                ),
                maxLines = 1,
                style = TextStyle(
                    color = secondaryColor,
                    fontSize = 11.sp,
                ),
            )
        }
    }
}

@Composable
internal fun DashboardDrinkCountWidgetContent(
    actualDrinks: Int?,
    plannedDrinks: Int?,
    weekActual: Int,
    weekPlanned: Int,
    weekPlannedDaysCount: Int,
    weekActualDryDays: Int,
    weekPlannedDryDays: Int,
    dryStreak: Int,
    lastNightSleepMinutes: Int?,
    lastNightHrDeltaBpm: Int?,
    lastNightBackToBack: Boolean,
    lastNightHighStrain: Boolean,
) {
    val isOverPlan = DrinkCountWidgetState.isOverPlan(actualDrinks, plannedDrinks)
    val isWeekOver = weekPlannedDaysCount > 0 && weekActual > weekPlanned
    val containerColor = if (isOverPlan) GlanceTheme.colors.errorContainer else GlanceTheme.colors.widgetBackground
    val contentColor = if (isOverPlan) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurface
    val secondaryColor = if (isOverPlan) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurfaceVariant
    val progressColor = if (isWeekOver) GlanceTheme.colors.error else GlanceTheme.colors.primary

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(containerColor)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmartLeftActionButton(actualDrinks = actualDrinks, isOverPlan = isOverPlan)

            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = DrinkCountWidgetState.formatExpandedHeadline(actualDrinks, plannedDrinks),
                    maxLines = 1,
                    style = TextStyle(
                        color = contentColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = if (isOverPlan) "Over plan today" else "Today",
                    maxLines = 1,
                    style = TextStyle(
                        color = secondaryColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }

            IncrementActionButton(isOverPlan = isOverPlan)
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = DrinkCountWidgetState.formatWeeklyDrinksText(weekActual, weekPlanned, weekPlannedDaysCount),
                    maxLines = 1,
                    style = TextStyle(
                        color = if (isWeekOver) GlanceTheme.colors.error else contentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                Text(
                    text = DrinkCountWidgetState.formatWeeklyDryText(
                        actualDry = weekActualDryDays,
                        plannedDry = weekPlannedDryDays,
                        plannedDaysCount = weekPlannedDaysCount,
                        dryStreak = dryStreak,
                    ),
                    maxLines = 1,
                    style = TextStyle(
                        color = secondaryColor,
                        fontSize = 11.sp,
                    ),
                )
            }

            Spacer(modifier = GlanceModifier.height(4.dp))

            LinearProgressIndicator(
                progress = DrinkCountWidgetState.weeklyProgressFraction(weekActual, weekPlanned),
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = progressColor,
                backgroundColor = GlanceTheme.colors.surfaceVariant,
            )
        }

        val lastNightBadge = DrinkCountWidgetState.formatLastNightBadge(
            sleepMinutes = lastNightSleepMinutes,
            hrDeltaBpm = lastNightHrDeltaBpm,
            isBackToBack = lastNightBackToBack,
            isHighStrain = lastNightHighStrain,
        )
        if (lastNightBadge != null) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            val badgeBg = if (lastNightBackToBack || lastNightHighStrain) {
                GlanceTheme.colors.errorContainer
            } else {
                GlanceTheme.colors.surfaceVariant
            }
            val badgeFg = if (lastNightBackToBack || lastNightHighStrain) {
                GlanceTheme.colors.onErrorContainer
            } else {
                GlanceTheme.colors.onSurfaceVariant
            }
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .cornerRadius(10.dp)
                    .background(badgeBg)
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = lastNightBadge,
                    maxLines = 1,
                    style = TextStyle(
                        color = badgeFg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SmartLeftActionButton(
    actualDrinks: Int?,
    isOverPlan: Boolean,
) {
    val showDry = DrinkCountWidgetState.shouldShowDryButton(actualDrinks)
    val canDecrement = DrinkCountWidgetState.canDecrement(actualDrinks)

    val activeContainer = if (isOverPlan) GlanceTheme.colors.error else GlanceTheme.colors.primary
    val activeContent = if (isOverPlan) GlanceTheme.colors.onError else GlanceTheme.colors.onPrimary

    when {
        showDry -> {
            Box(
                modifier = GlanceModifier
                    .width(42.dp)
                    .height(36.dp)
                    .cornerRadius(18.dp)
                    .background(GlanceTheme.colors.primary)
                    .clickable(actionRunCallback<LogDryDayAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Dry",
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
        canDecrement -> {
            Box(
                modifier = GlanceModifier
                    .size(36.dp)
                    .cornerRadius(18.dp)
                    .background(activeContainer)
                    .clickable(actionRunCallback<DecrementTodayDrinkAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "-1",
                    maxLines = 1,
                    style = TextStyle(
                        color = activeContent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
        else -> {
            Box(
                modifier = GlanceModifier
                    .size(36.dp)
                    .cornerRadius(18.dp)
                    .background(GlanceTheme.colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "-1",
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }
}

@Composable
private fun IncrementActionButton(isOverPlan: Boolean) {
    val activeContainer = if (isOverPlan) GlanceTheme.colors.error else GlanceTheme.colors.primary
    val activeContent = if (isOverPlan) GlanceTheme.colors.onError else GlanceTheme.colors.onPrimary

    Box(
        modifier = GlanceModifier
            .size(36.dp)
            .cornerRadius(18.dp)
            .background(activeContainer)
            .clickable(actionRunCallback<IncrementTodayDrinkAction>()),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+1",
            maxLines = 1,
            style = TextStyle(
                color = activeContent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}
