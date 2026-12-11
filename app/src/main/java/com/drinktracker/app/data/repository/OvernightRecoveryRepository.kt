package com.drinktracker.app.data.repository

import androidx.room.withTransaction
import com.drinktracker.app.data.local.DrinkTrackerDatabase
import com.drinktracker.app.data.local.OvernightRecoveryDao
import com.drinktracker.app.data.local.OvernightRecoveryEntity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class OvernightRecoveryRepository(
    private val database: DrinkTrackerDatabase,
    private val dao: OvernightRecoveryDao = database.overnightRecoveryDao(),
) {
    fun observeAll(): Flow<List<OvernightRecoveryEntity>> {
        return dao.observeAll()
    }

    fun observeByDateRange(startDate: LocalDate, endDate: LocalDate): Flow<List<OvernightRecoveryEntity>> {
        return dao.observeByDateRange(startDate.toString(), endDate.toString())
    }

    fun observeByDate(date: LocalDate): Flow<OvernightRecoveryEntity?> {
        return dao.observeByDate(date.toString())
    }

    suspend fun getAll(): List<OvernightRecoveryEntity> {
        return dao.getAll()
    }

    suspend fun getByDate(date: LocalDate): OvernightRecoveryEntity? {
        return dao.getByDate(date.toString())
    }

    suspend fun upsert(record: OvernightRecoveryEntity) {
        dao.upsert(record)
    }

    suspend fun upsertAllInTransaction(records: List<OvernightRecoveryEntity>) {
        if (records.isEmpty()) return
        database.withTransaction {
            dao.upsertAll(records)
        }
    }
}
