package com.drinktracker.app.data.repository

import androidx.room.withTransaction
import com.drinktracker.app.data.local.DailyRecordDao
import com.drinktracker.app.data.local.DailyRecordEntity
import com.drinktracker.app.data.local.DrinkTrackerDatabase
import com.drinktracker.app.domain.WeekCalculator
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

internal interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T
}

class DailyRecordRepository internal constructor(
    private val dao: DailyRecordDao,
    private val transactionRunner: TransactionRunner,
    private val onActualDrinksChanged: suspend (
        date: LocalDate,
        previousActual: Int?,
        newActual: Int?,
        updatedAt: Long,
    ) -> Unit = { _, _, _, _ -> },
    private val onPlannedDrinksChanged: suspend (date: LocalDate) -> Unit = {},
) {

    constructor(
        database: DrinkTrackerDatabase,
        dao: DailyRecordDao = database.dailyRecordDao(),
        onActualDrinksChanged: suspend (
            date: LocalDate,
            previousActual: Int?,
            newActual: Int?,
            updatedAt: Long,
        ) -> Unit = { _, _, _, _ -> },
        onPlannedDrinksChanged: suspend (date: LocalDate) -> Unit = {},
    ) : this(
        dao = dao,
        transactionRunner = object : TransactionRunner {
            override suspend fun <T> run(block: suspend () -> T): T {
                return database.withTransaction { block() }
            }
        },
        onActualDrinksChanged = onActualDrinksChanged,
        onPlannedDrinksChanged = onPlannedDrinksChanged,
    )

    fun observeByDate(date: LocalDate): Flow<DailyRecordEntity?> {
        return dao.observeByDate(date.toString())
    }

    suspend fun getByDate(date: LocalDate): DailyRecordEntity? {
        return dao.getByDate(date.toString())
    }

    fun observeByDateRange(startDate: LocalDate, endDate: LocalDate): Flow<List<DailyRecordEntity>> {
        return dao.observeByDateRange(startDate.toString(), endDate.toString())
    }

    fun observeAll(): Flow<List<DailyRecordEntity>> {
        return dao.observeAll()
    }

    suspend fun getAllWithActualDrinks(): List<DailyRecordEntity> {
        return dao.getAllWithActualDrinks()
    }

    suspend fun getAll(): List<DailyRecordEntity> {
        return dao.getAll()
    }

    suspend fun upsertAllInTransaction(records: List<DailyRecordEntity>) {
        transactionRunner.run {
            dao.upsertAll(records)
        }
    }

    suspend fun setPlannedDrinks(date: LocalDate, plannedDrinks: Int?) {
        val sanitized = plannedDrinks?.coerceAtLeast(0)
        updateRecordField(date) { existing ->
            val now = System.currentTimeMillis()
            (existing ?: DailyRecordEntity(date = date.toString(), updatedAt = now))
                .copy(plannedDrinks = sanitized, updatedAt = now)
        }
        runCatching { onPlannedDrinksChanged(date) }
    }

    suspend fun setActualDrinks(date: LocalDate, actualDrinks: Int?) {
        val sanitized = actualDrinks?.coerceAtLeast(0)
        val (previous, updated) = updateRecordField(date) { existing ->
            val now = System.currentTimeMillis()
            (existing ?: DailyRecordEntity(date = date.toString(), updatedAt = now))
                .copy(actualDrinks = sanitized, updatedAt = now)
        }
        runCatching {
            onActualDrinksChanged(
                date,
                previous?.actualDrinks,
                updated.actualDrinks,
                updated.updatedAt,
            )
        }
    }

    suspend fun markDryDayIfUnlogged(date: LocalDate): Boolean {
        val isoDate = date.toString()
        val updated = transactionRunner.run {
            val existing = dao.getByDate(isoDate)
            if (existing?.actualDrinks != null) {
                return@run null
            }
            val now = System.currentTimeMillis()
            val entity = (existing ?: DailyRecordEntity(date = isoDate, updatedAt = now))
                .copy(actualDrinks = 0, updatedAt = now)
            dao.upsert(entity)
            entity
        } ?: return false
        runCatching {
            onActualDrinksChanged(
                date,
                null,
                0,
                updated.updatedAt,
            )
        }
        return true
    }

    suspend fun adjustPlannedDrinks(date: LocalDate, delta: Int) {
        updateRecordField(date) { existing ->
            val current = existing?.plannedDrinks
            val next = when {
                current == null && delta > 0 -> delta
                current == null && delta <= 0 -> 0
                else -> ((current ?: 0) + delta).coerceAtLeast(0)
            }
            val now = System.currentTimeMillis()
            (existing ?: DailyRecordEntity(date = date.toString(), updatedAt = now))
                .copy(plannedDrinks = next, updatedAt = now)
        }
        runCatching { onPlannedDrinksChanged(date) }
    }

    suspend fun adjustActualDrinks(date: LocalDate, delta: Int) {
        val (previous, updated) = updateRecordField(date) { existing ->
            val current = existing?.actualDrinks
            val next = when {
                current == null && delta > 0 -> delta
                current == null && delta <= 0 -> 0
                else -> ((current ?: 0) + delta).coerceAtLeast(0)
            }
            val now = System.currentTimeMillis()
            (existing ?: DailyRecordEntity(date = date.toString(), updatedAt = now))
                .copy(actualDrinks = next, updatedAt = now)
        }
        runCatching {
            onActualDrinksChanged(
                date,
                previous?.actualDrinks,
                updated.actualDrinks,
                updated.updatedAt,
            )
        }
    }

    suspend fun autoPopulateWeekPlanIfEligible(weekStart: LocalDate, today: LocalDate): Boolean {
        if (!weekStart.minusDays(1).isBefore(today)) {
            return false
        }

        val weekEnd = WeekCalculator.weekEndFor(weekStart)
        val priorWeekStart = weekStart.minusDays(7)
        val priorWeekEnd = weekStart.minusDays(1)

        val populatedDates = transactionRunner.run {
            val targetRecords = dao.getByDateRange(weekStart.toString(), weekEnd.toString())
            val priorRecords = dao.getByDateRange(priorWeekStart.toString(), priorWeekEnd.toString())
            val planToPersist = WeekCalculator.computeAutoPopulatedPlan(
                weekStart = weekStart,
                today = today,
                targetWeekRecords = targetRecords,
                priorWeekRecords = priorRecords,
            )
            if (planToPersist.isEmpty()) {
                return@run emptySet<LocalDate>()
            }

            val targetByIso = targetRecords.associateBy { it.date }
            val now = System.currentTimeMillis()
            for ((date, plannedDrinks) in planToPersist) {
                val isoDate = date.toString()
                val existing = targetByIso[isoDate]
                dao.upsert(
                    (existing ?: DailyRecordEntity(date = isoDate, updatedAt = now))
                        .copy(plannedDrinks = plannedDrinks, updatedAt = now),
                )
            }
            planToPersist.keys.toSet()
        }
        populatedDates.forEach { populatedDate ->
            runCatching { onPlannedDrinksChanged(populatedDate) }
        }
        return populatedDates.isNotEmpty()
    }

    private suspend fun updateRecordField(
        date: LocalDate,
        transform: (DailyRecordEntity?) -> DailyRecordEntity,
    ): Pair<DailyRecordEntity?, DailyRecordEntity> {
        val isoDate = date.toString()
        return transactionRunner.run {
            val existing = dao.getByDate(isoDate)
            val updated = transform(existing)
            if (updated.plannedDrinks == null && updated.actualDrinks == null) {
                dao.deleteByDate(isoDate)
            } else {
                dao.upsert(updated)
            }
            existing to updated
        }
    }
}
