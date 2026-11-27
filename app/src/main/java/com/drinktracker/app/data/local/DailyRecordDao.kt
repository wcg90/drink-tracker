package com.drinktracker.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyRecordDao {
    @Query("SELECT * FROM daily_records WHERE date = :date LIMIT 1")
    fun observeByDate(date: String): Flow<DailyRecordEntity?>

    @Query("SELECT * FROM daily_records WHERE date = :date LIMIT 1")
    suspend fun getByDate(date: String): DailyRecordEntity?

    @Query("SELECT * FROM daily_records WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC")
    fun observeByDateRange(startDate: String, endDate: String): Flow<List<DailyRecordEntity>>

    @Query("SELECT * FROM daily_records WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC")
    suspend fun getByDateRange(startDate: String, endDate: String): List<DailyRecordEntity>

    @Query("SELECT * FROM daily_records ORDER BY date DESC")
    fun observeAll(): Flow<List<DailyRecordEntity>>

    @Upsert
    suspend fun upsert(record: DailyRecordEntity)

    @Query("DELETE FROM daily_records WHERE date = :date")
    suspend fun deleteByDate(date: String)
}
