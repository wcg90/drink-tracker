package com.drinktracker.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DailyRecordEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class DrinkTrackerDatabase : RoomDatabase() {
    abstract fun dailyRecordDao(): DailyRecordDao

    companion object {
        private const val DATABASE_NAME = "drink_tracker.db"

        fun create(context: Context): DrinkTrackerDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                DrinkTrackerDatabase::class.java,
                DATABASE_NAME,
            ).build()
        }
    }
}
