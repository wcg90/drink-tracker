package com.drinktracker.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DailyRecordEntity::class, OvernightRecoveryEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class DrinkTrackerDatabase : RoomDatabase() {
    abstract fun dailyRecordDao(): DailyRecordDao
    abstract fun overnightRecoveryDao(): OvernightRecoveryDao

    companion object {
        private const val DATABASE_NAME = "drink_tracker.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `overnight_recovery` (
                        `date` TEXT NOT NULL,
                        `sleepDurationMinutes` INTEGER,
                        `deepSleepMinutes` INTEGER,
                        `remSleepMinutes` INTEGER,
                        `sleepSegments` INTEGER,
                        `sleepingHrAvgBpm` REAL,
                        `sleepingHrP10Bpm` REAL,
                        `sleepingHrMinBpm` INTEGER,
                        `restingHeartRateBpm` INTEGER,
                        `hrvRmssdMs` REAL,
                        `respiratoryRateBpm` REAL,
                        `sourcePackage` TEXT,
                        `syncedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`date`)
                    )
                    """.trimIndent(),
                )
            }
        }

        fun create(context: Context): DrinkTrackerDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                DrinkTrackerDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}
