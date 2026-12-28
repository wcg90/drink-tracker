package com.drinktracker.app.data.repository

import com.drinktracker.app.data.local.DailyRecordDao
import com.drinktracker.app.data.local.DailyRecordEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DailyRecordRepositoryTest {

    private class FakeDailyRecordDao : DailyRecordDao {
        private val records = MutableStateFlow<Map<String, DailyRecordEntity>>(emptyMap())

        override fun observeByDate(date: String): Flow<DailyRecordEntity?> {
            return records.map { it[date] }
        }

        override suspend fun getByDate(date: String): DailyRecordEntity? {
            return records.value[date]
        }

        override fun observeByDateRange(startDate: String, endDate: String): Flow<List<DailyRecordEntity>> {
            return records.map { map ->
                map.values.filter { it.date in startDate..endDate }.sortedBy { it.date }
            }
        }

        override suspend fun getByDateRange(startDate: String, endDate: String): List<DailyRecordEntity> {
            return records.value.values.filter { it.date in startDate..endDate }.sortedBy { it.date }
        }

        override fun observeAll(): Flow<List<DailyRecordEntity>> {
            return records.map { map -> map.values.sortedByDescending { it.date } }
        }

        override suspend fun getAllWithActualDrinks(): List<DailyRecordEntity> {
            return records.value.values.filter { it.actualDrinks != null }.sortedBy { it.date }
        }

        override suspend fun getAll(): List<DailyRecordEntity> {
            return records.value.values.sortedBy { it.date }
        }

        override suspend fun upsert(record: DailyRecordEntity) {
            records.value = records.value + (record.date to record)
        }

        override suspend fun upsertAll(records: List<DailyRecordEntity>) {
            val updated = this.records.value.toMutableMap()
            records.forEach { updated[it.date] = it }
            this.records.value = updated
        }

        override suspend fun deleteByDate(date: String) {
            records.value = records.value - date
        }
    }

    private val passthroughTransactions = object : TransactionRunner {
        override suspend fun <T> run(block: suspend () -> T): T = block()
    }

    @Test
    fun `setPlannedDrinks and setActualDrinks sanitize negatives, delete empty rows, and fire callbacks`() = runBlocking {
        val dao = FakeDailyRecordDao()
        val actualCallbacks = mutableListOf<Triple<LocalDate, Int?, Int?>>()
        val plannedCallbacks = mutableListOf<LocalDate>()

        val repo = DailyRecordRepository(
            dao = dao,
            transactionRunner = passthroughTransactions,
            onActualDrinksChanged = { date, prev, next, _ ->
                actualCallbacks.add(Triple(date, prev, next))
            },
            onPlannedDrinksChanged = { date ->
                plannedCallbacks.add(date)
            },
        )
        val date = LocalDate.of(2026, 12, 6)

        repo.setPlannedDrinks(date, -2)
        assertEquals(0, repo.getByDate(date)?.plannedDrinks)
        assertEquals(listOf(date), plannedCallbacks)

        repo.setActualDrinks(date, 3)
        assertEquals(3, repo.getByDate(date)?.actualDrinks)
        assertEquals(listOf(Triple(date, null, 3)), actualCallbacks)

        // Clearing planned preserves row because actual is still set
        repo.setPlannedDrinks(date, null)
        assertNull(repo.getByDate(date)?.plannedDrinks)
        assertEquals(3, repo.getByDate(date)?.actualDrinks)

        // Clearing actual when planned is also null deletes the row completely
        repo.setActualDrinks(date, null)
        assertNull(repo.getByDate(date))
        assertEquals(Triple(date, 3, null), actualCallbacks.last())
    }

    @Test
    fun `adjustActualDrinks and adjustPlannedDrinks initialize from null and floor at zero`() = runBlocking {
        val dao = FakeDailyRecordDao()
        val repo = DailyRecordRepository(dao = dao, transactionRunner = passthroughTransactions)
        val date = LocalDate.of(2026, 12, 6)

        repo.adjustActualDrinks(date, -1)
        assertEquals(0, repo.getByDate(date)?.actualDrinks)

        repo.adjustActualDrinks(date, 2)
        assertEquals(2, repo.getByDate(date)?.actualDrinks)

        repo.adjustActualDrinks(date, -5)
        assertEquals(0, repo.getByDate(date)?.actualDrinks)

        repo.adjustPlannedDrinks(date, 1)
        assertEquals(1, repo.getByDate(date)?.plannedDrinks)

        repo.adjustPlannedDrinks(date, -3)
        assertEquals(0, repo.getByDate(date)?.plannedDrinks)
    }

    @Test
    fun `autoPopulateWeekPlanIfEligible populates from prior week and triggers planned callbacks`() = runBlocking {
        val dao = FakeDailyRecordDao()
        val plannedCallbacks = mutableListOf<LocalDate>()
        val repo = DailyRecordRepository(
            dao = dao,
            transactionRunner = passthroughTransactions,
            onPlannedDrinksChanged = { date -> plannedCallbacks.add(date) },
        )

        val priorWeekStart = LocalDate.of(2026, 11, 23)
        val targetWeekStart = LocalDate.of(2026, 11, 30)
        val today = LocalDate.of(2026, 11, 30)

        dao.upsertAll(
            listOf(
                DailyRecordEntity(date = priorWeekStart.toString(), actualDrinks = 0, updatedAt = 1L),
                DailyRecordEntity(date = priorWeekStart.plusDays(2).toString(), actualDrinks = 2, updatedAt = 1L),
                DailyRecordEntity(date = priorWeekStart.plusDays(3).toString(), actualDrinks = null, updatedAt = 1L),
            ),
        )

        val populated = repo.autoPopulateWeekPlanIfEligible(targetWeekStart, today)

        assertTrue(populated)
        assertEquals(0, repo.getByDate(targetWeekStart)?.plannedDrinks)
        assertEquals(2, repo.getByDate(targetWeekStart.plusDays(2))?.plannedDrinks)
        assertNull(repo.getByDate(targetWeekStart.plusDays(3)))
        assertEquals(setOf(targetWeekStart, targetWeekStart.plusDays(2)), plannedCallbacks.toSet())

        // Second call does not overwrite existing plan
        val secondRun = repo.autoPopulateWeekPlanIfEligible(targetWeekStart, today)
        assertFalse(secondRun)
    }

    @Test
    fun `callback exceptions do not fail repository writes`() = runBlocking {
        val dao = FakeDailyRecordDao()
        val repo = DailyRecordRepository(
            dao = dao,
            transactionRunner = passthroughTransactions,
            onActualDrinksChanged = { _, _, _, _ -> error("Simulated callback failure") },
            onPlannedDrinksChanged = { error("Simulated planned callback failure") },
        )
        val date = LocalDate.of(2026, 12, 6)

        repo.setPlannedDrinks(date, 2)
        repo.setActualDrinks(date, 1)

        val saved = repo.getByDate(date)
        assertEquals(2, saved?.plannedDrinks)
        assertEquals(1, saved?.actualDrinks)
    }

    @Test
    fun `markDryDayIfUnlogged writes zero only when actualDrinks is null and preserves plannedDrinks`() = runBlocking {
        val dao = FakeDailyRecordDao()
        val actualCallbacks = mutableListOf<Triple<LocalDate, Int?, Int?>>()
        val repo = DailyRecordRepository(
            dao = dao,
            transactionRunner = passthroughTransactions,
            onActualDrinksChanged = { date, prev, next, _ ->
                actualCallbacks.add(Triple(date, prev, next))
            },
        )
        val emptyDate = LocalDate.of(2026, 12, 6)
        val plannedDate = LocalDate.of(2026, 12, 7)
        val drinkingDate = LocalDate.of(2026, 12, 8)

        // No existing row -> marks dry day and fires callback
        assertTrue(repo.markDryDayIfUnlogged(emptyDate))
        assertEquals(0, repo.getByDate(emptyDate)?.actualDrinks)
        assertNull(repo.getByDate(emptyDate)?.plannedDrinks)
        assertEquals(listOf(Triple(emptyDate, null, 0)), actualCallbacks)

        // Existing dry day -> no-op, returns false, no extra callback
        assertFalse(repo.markDryDayIfUnlogged(emptyDate))
        assertEquals(0, repo.getByDate(emptyDate)?.actualDrinks)
        assertEquals(1, actualCallbacks.size)

        // Planned-only row -> sets actualDrinks = 0 and preserves plannedDrinks
        repo.setPlannedDrinks(plannedDate, 2)
        assertTrue(repo.markDryDayIfUnlogged(plannedDate))
        assertEquals(2, repo.getByDate(plannedDate)?.plannedDrinks)
        assertEquals(0, repo.getByDate(plannedDate)?.actualDrinks)
        assertEquals(Triple(plannedDate, null, 0), actualCallbacks.last())

        // Existing drinking entry -> refuses to overwrite, returns false, no callback
        repo.setActualDrinks(drinkingDate, 3)
        val callbacksBefore = actualCallbacks.size
        assertFalse(repo.markDryDayIfUnlogged(drinkingDate))
        assertEquals(3, repo.getByDate(drinkingDate)?.actualDrinks)
        assertEquals(callbacksBefore, actualCallbacks.size)
    }
}
