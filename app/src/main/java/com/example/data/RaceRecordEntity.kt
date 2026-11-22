package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "race_records")
data class RaceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val seed: Long,
    val biomeName: String,
    val rank: Int,
    val finishTimeMs: Long,
    val avgWatts: Int,
    val avgCadenceRpm: Int,
    val maxSpeedKmh: Float,
    val usedBleTrainer: Boolean,
    val avgHeartRateBpm: Int = 0,
    val maxHeartRateBpm: Int = 0,
    val raceMode: String = "CIRCUIT_5KM",
    val distanceKm: Int = 5,
    val completedAtMillis: Long = System.currentTimeMillis()
)
