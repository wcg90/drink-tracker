package com.drinktracker.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface OvernightRecoveryDao {
    @Query("SELECT * FROM overnight_recovery ORDER BY date DESC")
    fun observeAll(): Flow<List<OvernightRecoveryEntity>>

    @Query("SELECT * FROM overnight_recovery WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC")
    fun observeByDateRange(startDate: String, endDate: String): Flow<List<OvernightRecoveryEntity>>

    @Query("SELECT * FROM overnight_recovery WHERE date = :date LIMIT 1")
    fun observeByDate(date: String): Flow<OvernightRecoveryEntity?>

    @Query("SELECT * FROM overnight_recovery ORDER BY date ASC")
    suspend fun getAll(): List<OvernightRecoveryEntity>

    @Query("SELECT * FROM overnight_recovery WHERE date = :date LIMIT 1")
    suspend fun getByDate(date: String): OvernightRecoveryEntity?

    @Upsert
    suspend fun upsert(record: OvernightRecoveryEntity)

    @Upsert
    suspend fun upsertAll(records: List<OvernightRecoveryEntity>)

    @Query("DELETE FROM overnight_recovery WHERE date = :date")
    suspend fun deleteByDate(date: String)
}
