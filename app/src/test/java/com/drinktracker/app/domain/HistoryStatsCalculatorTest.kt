package com.drinktracker.app.domain

import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.preferences.WeekStartDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HistoryStatsCalculatorTest {

    private fun record(date: LocalDate, planned: Int?, actual: Int?): DailyRecordEntity {
        return DailyRecordEntity(
            date = date.toString(),
            plannedDrinks = planned,
            actualDrinks = actual,
            updatedAt = 0L,
        )
    }

    @Test
    fun `empty history returns zero streaks and null averages`() {
        val today = LocalDate.of(2026, 11, 27)
        val stats = HistoryStatsCalculator.calculate(
            records = emptyList(),
            completedWeeks = emptyList(),
            today = today,
        )

        assertEquals(0, stats.totalDryDays)
        assertEquals(0, stats.totalDrinkingDays)
        assertEquals(0, stats.currentDryStreak)
        assertEquals(0, stats.longestDryStreak)
        assertNull(stats.rollingFourWeekAverage)
        assertNull(stats.rollingFourWeekAvgDrinkingDays)
        assertNull(stats.planHitRatePercent)
        assertEquals(0, stats.plannedWeeksHit)
        assertEquals(0, stats.plannedWeeksTotal)
        assertTrue(stats.recentWeeklyTotals.isEmpty())
    }

    @Test
    fun `totalDryDays counts only logged zero drink days up to today`() {
        val today = LocalDate.of(2026, 11, 27)
        val records = listOf(
            record(today.minusDays(4), planned = 0, actual = 0),
            record(today.minusDays(3), planned = 0, actual = null),
            record(today.minusDays(2), planned = 2, actual = 1),
            record(today.minusDays(1), planned = 1, actual = 0),
            record(today, planned = 0, actual = 0),
            record(today.plusDays(1), planned = 0, actual = 0),
        )

        val stats = HistoryStatsCalculator.calculate(
            records = records,
            completedWeeks = emptyList(),
            today = today,
        )

        assertEquals(3, stats.totalDryDays)
        assertEquals(1, stats.totalDrinkingDays)
    }

    @Test
    fun `currentDryStreak counts through today or yesterday if today is unlogged`() {
        val today = LocalDate.of(2026, 11, 27)

        // Active through today
        val withTodayDry = listOf(
            record(today.minusDays(3), planned = 1, actual = 2),
            record(today.minusDays(2), planned = 0, actual = 0),
            record(today.minusDays(1), planned = 0, actual = 0),
            record(today, planned = 0, actual = 0),
        )
        assertEquals(
            3,
            HistoryStatsCalculator.calculate(withTodayDry, emptyList(), today).currentDryStreak,
        )

        // Today unlogged, streak active through yesterday
        val withTodayUnlogged = listOf(
            record(today.minusDays(2), planned = 0, actual = 0),
            record(today.minusDays(1), planned = 0, actual = 0),
            record(today, planned = 0, actual = null),
        )
        assertEquals(
            2,
            HistoryStatsCalculator.calculate(withTodayUnlogged, emptyList(), today).currentDryStreak,
        )
    }

    @Test
    fun `unlogged gaps and drink days break dry streaks while longest streak is preserved`() {
        val today = LocalDate.of(2026, 11, 27)
        val records = listOf(
            // Older 4-day streak (Nov 10..13)
            record(today.minusDays(17), planned = 0, actual = 0),
            record(today.minusDays(16), planned = 0, actual = 0),
            record(today.minusDays(15), planned = 0, actual = 0),
            record(today.minusDays(14), planned = 0, actual = 0),
            // Gap on minusDays(13) -> breaks streak
            record(today.minusDays(12), planned = 0, actual = 0),
            record(today.minusDays(11), planned = 0, actual = null), // unlogged gap
            record(today.minusDays(10), planned = 0, actual = 0),
            // Recent 2-day streak broken by drinks today
            record(today.minusDays(2), planned = 0, actual = 0),
            record(today.minusDays(1), planned = 0, actual = 0),
            record(today, planned = 1, actual = 1),
        )

        val stats = HistoryStatsCalculator.calculate(
            records = records,
            completedWeeks = emptyList(),
            today = today,
        )

        assertEquals(0, stats.currentDryStreak)
        assertEquals(4, stats.longestDryStreak)
        assertEquals(8, stats.totalDryDays)
    }

    @Test
    fun `unlogged gap yesterday makes current streak zero when today is unlogged`() {
        val today = LocalDate.of(2026, 11, 27)
        val records = listOf(
            record(today.minusDays(3), planned = 0, actual = 0),
            record(today.minusDays(2), planned = 0, actual = 0),
            // yesterday unlogged
        )

        val stats = HistoryStatsCalculator.calculate(
            records = records,
            completedWeeks = emptyList(),
            today = today,
        )

        assertEquals(0, stats.currentDryStreak)
        assertEquals(2, stats.longestDryStreak)
    }

    @Test
    fun `rollingFourWeekAverage averages up to 4 most recent logged weeks and ignores planned-only weeks`() {
        val today = LocalDate.of(2026, 12, 7) // Monday
        // Week 1 (Nov 2): 10 drinks
        // Week 2 (Nov 9): 8 drinks
        // Week 3 (Nov 16): 4 drinks
        // Week 4 (Nov 23): planned only, 0 logged days -> excluded from rolling avg
        // Week 5 (Nov 30): 0 drinks (dry week logged) -> included as 0
        val w1 = LocalDate.of(2026, 11, 2)
        val w2 = LocalDate.of(2026, 11, 9)
        val w3 = LocalDate.of(2026, 11, 16)
        val w4 = LocalDate.of(2026, 11, 23)
        val w5 = LocalDate.of(2026, 11, 30)

        val records = listOf(
            record(w1, planned = 6, actual = 10),
            record(w2, planned = 6, actual = 8),
            record(w3, planned = 6, actual = 4),
            record(w4, planned = 4, actual = null),
            record(w5, planned = 2, actual = 0),
        )
        val completed = WeekCalculator.buildCompletedWeeks(records, today, WeekStartDay.MONDAY)

        val stats = HistoryStatsCalculator.calculate(records, completed, today)

        // Most recent 4 logged weeks are w5 (0), w3 (4), w2 (8), w1 (10) -> 22 / 4 = 5.5
        assertEquals(5.5, stats.rollingFourWeekAverage!!, 0.001)
    }

    @Test
    fun `rollingFourWeekAverage caps at 4 most recent logged weeks`() {
        val today = LocalDate.of(2026, 12, 14) // Monday
        val weeks = listOf(
            LocalDate.of(2026, 11, 2) to 20, // oldest (should be excluded)
            LocalDate.of(2026, 11, 9) to 4,
            LocalDate.of(2026, 11, 16) to 6,
            LocalDate.of(2026, 11, 23) to 8,
            LocalDate.of(2026, 11, 30) to 2,
        )
        val records = weeks.map { (start, actual) -> record(start, planned = 5, actual = actual) }
        val completed = WeekCalculator.buildCompletedWeeks(records, today, WeekStartDay.MONDAY)

        val stats = HistoryStatsCalculator.calculate(records, completed, today)

        // (4 + 6 + 8 + 2) / 4 = 5.0
        assertEquals(5.0, stats.rollingFourWeekAverage!!, 0.001)
    }

    @Test
    fun `planHitRatePercent and recentWeeklyTotals track planned weeks and chronological order`() {
        val today = LocalDate.of(2026, 12, 7) // Monday
        val w1 = LocalDate.of(2026, 11, 9)  // actual 4 <= planned 4 (hit)
        val w2 = LocalDate.of(2026, 11, 16) // actual 7 > planned 5 (over plan)
        val w3 = LocalDate.of(2026, 11, 23) // unplanned, actual 3 (excluded from hit rate)
        val w4 = LocalDate.of(2026, 11, 30) // actual 2 <= planned 4 (hit)

        val records = listOf(
            record(w1, planned = 4, actual = 4),
            record(w2, planned = 5, actual = 7),
            record(w3, planned = null, actual = 3),
            record(w4, planned = 4, actual = 2),
        )
        val completed = WeekCalculator.buildCompletedWeeks(records, today, WeekStartDay.MONDAY)

        val stats = HistoryStatsCalculator.calculate(
            records = records,
            completedWeeks = completed,
            today = today,
            maxRecentWeeks = 3,
        )

        // 2 hits out of 3 planned weeks -> 67%
        assertEquals(2, stats.plannedWeeksHit)
        assertEquals(3, stats.plannedWeeksTotal)
        assertEquals(67, stats.planHitRatePercent)

        // Recent weekly totals capped at 3 and ordered chronologically (oldest -> newest)
        assertEquals(listOf(w2, w3, w4), stats.recentWeeklyTotals.map { it.weekStart })
        assertTrue(stats.recentWeeklyTotals[0].isOverPlan)
        assertFalse(stats.recentWeeklyTotals[1].hasPlan)
        assertFalse(stats.recentWeeklyTotals[1].isOverPlan)
        assertFalse(stats.recentWeeklyTotals[2].isOverPlan)
    }

    @Test
    fun `drinking days metrics and rolling average track planned and actual drinking days`() {
        val today = LocalDate.of(2026, 12, 7) // Monday
        val w1 = LocalDate.of(2026, 11, 23) // planned 1 day, actual 2 drinking days (over drinking days, within total drinks)
        val w2 = LocalDate.of(2026, 11, 30) // planned 2 days, actual 1 drinking day (under drinking days, over total drinks)

        val records = listOf(
            // w1: planned 4 drinks on Mon only (1 drinking day), actual 2+2 on Mon & Tue (2 drinking days)
            record(w1, planned = 4, actual = 2),
            record(w1.plusDays(1), planned = 0, actual = 2),
            record(w1.plusDays(2), planned = 0, actual = 0),
            // w2: planned 2+2 (2 drinking days), actual 5+0 (1 drinking day)
            record(w2, planned = 2, actual = 5),
            record(w2.plusDays(1), planned = 2, actual = 0),
        )
        val completed = WeekCalculator.buildCompletedWeeks(records, today, WeekStartDay.MONDAY)

        val stats = HistoryStatsCalculator.calculate(
            records = records,
            completedWeeks = completed,
            today = today,
        )

        assertEquals(2, stats.totalDryDays)
        assertEquals(3, stats.totalDrinkingDays)
        // w1 (2 drinking days) + w2 (1 drinking day) -> avg 1.5
        assertEquals(1.5, stats.rollingFourWeekAvgDrinkingDays!!, 0.001)

        assertEquals(2, stats.recentWeeklyTotals.size)
        val week1Point = stats.recentWeeklyTotals[0]
        assertEquals(1, week1Point.plannedDrinkingDays)
        assertEquals(2, week1Point.actualDrinkingDays)
        assertFalse(week1Point.isOverPlan)
        assertTrue(week1Point.isOverPlannedDrinkingDays)

        val week2Point = stats.recentWeeklyTotals[1]
        assertEquals(2, week2Point.plannedDrinkingDays)
        assertEquals(1, week2Point.actualDrinkingDays)
        assertTrue(week2Point.isOverPlan)
        assertFalse(week2Point.isOverPlannedDrinkingDays)
    }

    @Test
    fun `calculateDayOfWeekStats respects week start order and timeframe filtering`() {
        val today = LocalDate.of(2026, 12, 13) // Sunday
        val records = listOf(
            // Old Friday (> 30d ago) should be excluded in DAYS_30
            record(LocalDate.of(2026, 10, 23), planned = 2, actual = 10),
            // Recent Fridays (Dec 4 = 2, Dec 11 = 6) -> avg 4.0
            record(LocalDate.of(2026, 12, 4), planned = 3, actual = 2),
            record(LocalDate.of(2026, 12, 11), planned = 4, actual = 6),
            // Recent Monday (Dec 7 = 0)
            record(LocalDate.of(2026, 12, 7), planned = 0, actual = 0),
        )

        val mondayStart = HistoryStatsCalculator.calculateDayOfWeekStats(
            records = records,
            today = today,
            timeframe = HistoryTimeframe.DAYS_30,
            weekStartDay = WeekStartDay.MONDAY,
        )
        assertEquals(7, mondayStart.size)
        assertEquals(java.time.DayOfWeek.MONDAY, mondayStart.first().dayOfWeek)
        assertEquals(100, mondayStart[0].dryPercent)
        assertEquals(0.0, mondayStart[0].avgDrinks!!, 0.01)

        val friday = mondayStart[4]
        assertEquals(java.time.DayOfWeek.FRIDAY, friday.dayOfWeek)
        assertEquals(2, friday.loggedDays)
        assertEquals(4.0, friday.avgDrinks!!, 0.01)
        assertEquals(2, friday.plannedDays)
        assertEquals(1, friday.planHitDays)

        val sundayStart = HistoryStatsCalculator.calculateDayOfWeekStats(
            records = records,
            today = today,
            timeframe = HistoryTimeframe.ALL_TIME,
            weekStartDay = WeekStartDay.SUNDAY,
        )
        assertEquals(java.time.DayOfWeek.SUNDAY, sundayStart.first().dayOfWeek)
        val allTimeFriday = sundayStart[5]
        assertEquals(3, allTimeFriday.loggedDays)
        assertEquals(6.0, allTimeFriday.avgDrinks!!, 0.01)
    }
}
