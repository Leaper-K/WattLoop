package com.example.data

import kotlinx.coroutines.flow.Flow

class RaceRecordRepository(private val dao: RaceRecordDao) {
    val topRecords: Flow<List<RaceRecordEntity>> = dao.observeTopRecords()

    suspend fun saveRaceResult(record: RaceRecordEntity) {
        dao.insertRecord(record)
    }

    suspend fun clearHistory() {
        dao.clearAll()
    }
}
