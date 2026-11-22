package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RaceRecordDao {
    @Query("SELECT * FROM race_records ORDER BY finishTimeMs ASC LIMIT 40")
    fun observeTopRecords(): Flow<List<RaceRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: RaceRecordEntity)

    @Query("DELETE FROM race_records")
    suspend fun clearAll()
}
