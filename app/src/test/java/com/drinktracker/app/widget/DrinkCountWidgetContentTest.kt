package com.drinktracker.app.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.hasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import org.junit.Test

class DrinkCountWidgetContentTest {

    @Test
    fun compact_rendersUnloggedAndLoggedCounts() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(60.dp, 60.dp))
        provideComposable {
            DrinkTrackerGlanceTheme {
                CompactDrinkCountWidgetContent(actualDrinks = 0)
            }
        }
        onNode(hasText("0")).assertExists()
        onNode(hasRunCallbackClickAction<IncrementTodayDrinkAction>()).assertExists()
    }

    @Test
    fun expanded_unloggedOffersLogDryDayAction() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(160.dp, 60.dp))
        provideComposable {
            DrinkTrackerGlanceTheme {
                ExpandedDrinkCountWidgetContent(actualDrinks = null, plannedDrinks = 0)
            }
        }
        onNode(hasText("Today")).assertExists()
        onNode(hasRunCallbackClickAction<LogDryDayAction>()).assertExists()
        onNode(hasRunCallbackClickAction<IncrementTodayDrinkAction>()).assertExists()
    }

    @Test
    fun expanded_loggedDrinksSwitchesLeftActionToDecrement() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(160.dp, 60.dp))
        provideComposable {
            DrinkTrackerGlanceTheme {
                ExpandedDrinkCountWidgetContent(actualDrinks = 2, plannedDrinks = 1)
            }
        }
        onNode(hasText("Drinks")).assertExists()
        onNode(hasText("Over plan")).assertExists()
        onNode(hasRunCallbackClickAction<LogDryDayAction>()).assertDoesNotExist()
        onNode(hasRunCallbackClickAction<DecrementTodayDrinkAction>()).assertExists()
    }

    @Test
    fun expanded_loggedDryDayRendersDryLabelAndStreakOrWeeklyContext() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(160.dp, 60.dp))
        provideComposable {
            DrinkTrackerGlanceTheme {
                ExpandedDrinkCountWidgetContent(
                    actualDrinks = 0,
                    plannedDrinks = 0,
                    weekActual = 2,
                    weekPlanned = 4,
                    weekPlannedDaysCount = 5,
                    dryStreak = 3,
                )
            }
        }
        onNode(hasText("Drinks")).assertExists()
        onNode(hasText("Dry")).assertExists()
        onNode(hasText("3d streak")).assertExists()
        onNode(hasText("0 / 0")).assertDoesNotExist()
    }

    @Test
    fun wide_rendersWeeklySummaryAndDryStreak() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(280.dp, 60.dp))
        provideComposable {
            DrinkTrackerGlanceTheme {
                WideDrinkCountWidgetContent(
                    actualDrinks = 0,
                    plannedDrinks = 0,
                    weekActual = 2,
                    weekPlanned = 4,
                    weekPlannedDaysCount = 5,
                    weekActualDryDays = 3,
                    weekPlannedDryDays = 4,
                    dryStreak = 2,
                )
            }
        }
        onNode(hasText("Today")).assertExists()
        onNode(hasText("2 / 4 wk")).assertExists()
        onNode(hasRunCallbackClickAction<LogDryDayAction>()).assertDoesNotExist()
        onNode(hasRunCallbackClickAction<DecrementTodayDrinkAction>()).assertDoesNotExist()
    }

    @Test
    fun dashboard_rendersOverPlanAndRecoverySignals() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(260.dp, 150.dp))
        provideComposable {
            DrinkTrackerGlanceTheme {
                DashboardDrinkCountWidgetContent(
                    actualDrinks = 3,
                    plannedDrinks = 2,
                    weekActual = 5,
                    weekPlanned = 4,
                    weekPlannedDaysCount = 5,
                    weekActualDryDays = 2,
                    weekPlannedDryDays = 4,
                    dryStreak = 0,
                    lastNightSleepMinutes = 410,
                    lastNightHrDeltaBpm = 4,
                    lastNightBackToBack = true,
                    lastNightHighStrain = false,
                )
            }
        }
        onNode(hasRunCallbackClickAction<DecrementTodayDrinkAction>()).assertExists()
        onNode(hasRunCallbackClickAction<LogDryDayAction>()).assertDoesNotExist()
    }
}
