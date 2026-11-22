package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [RaceRecordEntity::class], version = 3, exportSchema = false)
abstract class WattLoopDatabase : RoomDatabase() {
    abstract fun raceRecordDao(): RaceRecordDao

    companion object {
        @Volatile
        private var INSTANCE: WattLoopDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE race_records ADD COLUMN avgHeartRateBpm INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE race_records ADD COLUMN maxHeartRateBpm INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE race_records ADD COLUMN raceMode TEXT NOT NULL DEFAULT 'CIRCUIT_5KM'")
                db.execSQL("ALTER TABLE race_records ADD COLUMN distanceKm INTEGER NOT NULL DEFAULT 5")
            }
        }

        fun getInstance(context: Context): WattLoopDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WattLoopDatabase::class.java,
                    "wattloop.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
