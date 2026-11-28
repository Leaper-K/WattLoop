package com.example.training

import kotlin.math.cbrt
import kotlin.math.roundToInt

data class TrainingSessionState(
    val workout: StructuredWorkout = WorkoutPresets.ALL.first(),
    val ftpWatts: Int = 220,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isFinished: Boolean = false,
    val isErgEnabled: Boolean = true,
    val ergBiasPercent: Int = 100,
    val manualResistanceLevel: Float = 6.0f,
    val elapsedSeconds: Int = 0,
    val currentBlockIndex: Int = 0,
    val blockElapsedSeconds: Int = 0,
    val targetWatts: Int = 150,
    val targetPercentFtp: Int = 68,
    val liveWatts: Int = 0,
    val liveCadenceRpm: Int = 0,
    val liveHrBpm: Int = 0,
    val avgWatts: Int = 0,
    val avgCadenceRpm: Int = 0,
    val avgHrBpm: Int = 0,
    val maxHrBpm: Int = 0,
    val distanceMeters: Float = 0f,
    val speedKmh: Float = 0f,
    val avgSpeedKmh: Float = 0f,
    val wattsAccumulator: Long = 0L,
    val cadenceAccumulator: Long = 0L,
    val hrAccumulator: Long = 0L,
    val hrSamples: Int = 0,
    val powerSamples: Int = 0
) {
    val currentBlock: WorkoutBlock?
        get() = workout.blocks.getOrNull(currentBlockIndex)

    val nextBlock: WorkoutBlock?
        get() = workout.blocks.getOrNull(currentBlockIndex + 1)

    val blockRemainingSeconds: Int
        get() = ((currentBlock?.durationSec ?: 0) - blockElapsedSeconds).coerceAtLeast(0)

    val totalRemainingSeconds: Int
        get() {
            if (isFinished) return 0
            val curRem = blockRemainingSeconds
            val future = workout.blocks.drop(currentBlockIndex + 1).sumOf { it.durationSec }
            return (curRem + future).coerceAtLeast(0)
        }

    val overallProgress: Float
        get() {
            val total = workout.totalDurationSec.coerceAtLeast(1)
            val completedBefore = workout.blocks.take(currentBlockIndex).sumOf { it.durationSec }
            return ((completedBefore + blockElapsedSeconds).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}

object TrainingEngine {

    fun createSession(workout: StructuredWorkout, ftpWatts: Int): TrainingSessionState {
        val safeFtp = ftpWatts.coerceIn(80, 550)
        val firstBlock = workout.blocks.firstOrNull()
        val initialPct = firstBlock?.targetPercentAt(0) ?: 60
        val initialTarget = firstBlock?.targetWattsAt(0, safeFtp, 100) ?: 130
        return TrainingSessionState(
            workout = workout,
            ftpWatts = safeFtp,
            isRunning = true,
            isPaused = false,
            isFinished = false,
            isErgEnabled = true,
            ergBiasPercent = 100,
            currentBlockIndex = 0,
            blockElapsedSeconds = 0,
            targetWatts = initialTarget,
            targetPercentFtp = initialPct
        )
    }

    fun tickOneSecond(
        state: TrainingSessionState,
        measuredWatts: Int,
        measuredCadence: Int,
        measuredHrBpm: Int
    ): TrainingSessionState {
        if (!state.isRunning || state.isPaused || state.isFinished) return state
        val blocks = state.workout.blocks
        if (blocks.isEmpty()) return finish(state)

        val nextElapsed = state.elapsedSeconds + 1
        var nextBlockIdx = state.currentBlockIndex
        var nextBlockElapsed = state.blockElapsedSeconds + 1

        val currentBlock = blocks.getOrNull(nextBlockIdx) ?: return finish(state)
        if (nextBlockElapsed >= currentBlock.durationSec) {
            nextBlockIdx += 1
            nextBlockElapsed = 0
        }

        val effWatts = measuredWatts.coerceAtLeast(0)
        val nextWattsAcc = state.wattsAccumulator + effWatts
        val nextCadAcc = state.cadenceAccumulator + measuredCadence.coerceAtLeast(0)
        val nextPowerSamples = state.powerSamples + 1
        val nextAvgWatts = (nextWattsAcc / nextPowerSamples).toInt()
        val nextAvgCad = (nextCadAcc / nextPowerSamples).toInt()

        val nextHrAcc = if (measuredHrBpm > 0) state.hrAccumulator + measuredHrBpm else state.hrAccumulator
        val nextHrSamples = if (measuredHrBpm > 0) state.hrSamples + 1 else state.hrSamples
        val nextAvgHr = if (nextHrSamples > 0) (nextHrAcc / nextHrSamples).toInt() else 0
        val nextMaxHr = maxOf(state.maxHrBpm, measuredHrBpm)

        // Realistic flat-road speed estimate from power for Strava .TCX distance
        val speedMps = if (effWatts > 5) {
            (cbrt(effWatts / 0.215) * 0.98).toFloat().coerceIn(2.0f, 18.0f)
        } else {
            0f
        }
        val nextDist = state.distanceMeters + speedMps
        val nextSpeedKmh = speedMps * 3.6f
        val nextAvgSpeedKmh = if (nextElapsed > 0) (nextDist / nextElapsed.toFloat()) * 3.6f else 0f

        if (nextBlockIdx >= blocks.size) {
            return state.copy(
                isRunning = false,
                isPaused = false,
                isFinished = true,
                elapsedSeconds = nextElapsed,
                currentBlockIndex = blocks.lastIndex,
                blockElapsedSeconds = blocks.last().durationSec,
                liveWatts = effWatts,
                liveCadenceRpm = measuredCadence,
                liveHrBpm = measuredHrBpm,
                avgWatts = nextAvgWatts,
                avgCadenceRpm = nextAvgCad,
                avgHrBpm = nextAvgHr,
                maxHrBpm = nextMaxHr,
                distanceMeters = nextDist,
                speedKmh = nextSpeedKmh,
                avgSpeedKmh = nextAvgSpeedKmh,
                wattsAccumulator = nextWattsAcc,
                cadenceAccumulator = nextCadAcc,
                hrAccumulator = nextHrAcc,
                hrSamples = nextHrSamples,
                powerSamples = nextPowerSamples
            )
        }

        val activeBlock = blocks[nextBlockIdx]
        val nextPct = activeBlock.targetPercentAt(nextBlockElapsed)
        val nextTargetW = activeBlock.targetWattsAt(nextBlockElapsed, state.ftpWatts, state.ergBiasPercent)

        return state.copy(
            elapsedSeconds = nextElapsed,
            currentBlockIndex = nextBlockIdx,
            blockElapsedSeconds = nextBlockElapsed,
            targetWatts = nextTargetW,
            targetPercentFtp = nextPct,
            liveWatts = effWatts,
            liveCadenceRpm = measuredCadence,
            liveHrBpm = measuredHrBpm,
            avgWatts = nextAvgWatts,
            avgCadenceRpm = nextAvgCad,
            avgHrBpm = nextAvgHr,
            maxHrBpm = nextMaxHr,
            distanceMeters = nextDist,
            speedKmh = nextSpeedKmh,
            avgSpeedKmh = nextAvgSpeedKmh,
            wattsAccumulator = nextWattsAcc,
            cadenceAccumulator = nextCadAcc,
            hrAccumulator = nextHrAcc,
            hrSamples = nextHrSamples,
            powerSamples = nextPowerSamples
        )
    }

    fun adjustBias(state: TrainingSessionState, deltaPercent: Int): TrainingSessionState {
        val newBias = (state.ergBiasPercent + deltaPercent).coerceIn(70, 130)
        val block = state.currentBlock
        val newTarget = block?.targetWattsAt(state.blockElapsedSeconds, state.ftpWatts, newBias) ?: state.targetWatts
        return state.copy(ergBiasPercent = newBias, targetWatts = newTarget)
    }

    fun skipBlock(state: TrainingSessionState): TrainingSessionState {
        val nextIdx = state.currentBlockIndex + 1
        if (nextIdx >= state.workout.blocks.size) {
            return finish(state)
        }
        val nextBlock = state.workout.blocks[nextIdx]
        return state.copy(
            currentBlockIndex = nextIdx,
            blockElapsedSeconds = 0,
            targetPercentFtp = nextBlock.targetPercentAt(0),
            targetWatts = nextBlock.targetWattsAt(0, state.ftpWatts, state.ergBiasPercent)
        )
    }

    fun toggleErg(state: TrainingSessionState): TrainingSessionState =
        state.copy(isErgEnabled = !state.isErgEnabled)

    fun adjustManualResistance(state: TrainingSessionState, delta: Float): TrainingSessionState =
        state.copy(manualResistanceLevel = (state.manualResistanceLevel + delta).coerceIn(1f, 20f))

    fun togglePause(state: TrainingSessionState): TrainingSessionState =
        if (state.isFinished) state else state.copy(isPaused = !state.isPaused)

    fun finish(state: TrainingSessionState): TrainingSessionState =
        state.copy(isRunning = false, isPaused = false, isFinished = true)
}
