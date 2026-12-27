package com.example.game

import kotlin.math.roundToInt

data class RampTestState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isFinished: Boolean = false,
    val elapsedSeconds: Int = 0,
    val currentStepIndex: Int = 0,
    val targetWatts: Int = 100,
    val liveWatts: Int = 0,
    val liveCadenceRpm: Int = 0,
    val liveHrBpm: Int = 0,
    val peakHrBpm: Int = 0,
    val best1MinAvgWatts: Int = 0,
    val calculatedFtpWatts: Int = 0,
    val lowCadenceStreakSec: Int = 0,
    val stepHistoryWatts: List<Int> = listOf(100),
    val recent60Samples: List<Int> = emptyList(),
    val statusNote: String = "Pedal steady; target power increases +20W every 60s until exhaustion."
) {
    val stepSecondsRemaining: Int
        get() = 60 - (elapsedSeconds % 60)

    val stepNumber: Int
        get() = currentStepIndex + 1
}

object RampTestEngine {
    const val START_WATTS = 100
    const val STEP_INCREMENT_WATTS = 20
    const val STEP_DURATION_SEC = 60
    const val MAX_WATTS = 500

    fun createInitial(): RampTestState = RampTestState(
        isRunning = true,
        targetWatts = START_WATTS,
        stepHistoryWatts = listOf(START_WATTS)
    )

    fun togglePause(state: RampTestState): RampTestState {
        if (!state.isRunning || state.isFinished) return state
        val pausedNow = !state.isPaused
        return state.copy(
            isPaused = pausedNow,
            statusNote = if (pausedNow) {
                "Ramp test paused at ${state.targetWatts} W — tap Resume to continue."
            } else {
                "Step ${state.stepNumber}: Hold ${state.targetWatts} W (+20W in ${state.stepSecondsRemaining}s)"
            }
        )
    }

    fun tickOneSecond(
        state: RampTestState,
        measuredWatts: Int,
        measuredCadence: Int,
        measuredHrBpm: Int,
        autoFailOnDrop: Boolean
    ): RampTestState {
        if (!state.isRunning || state.isPaused || state.isFinished) return state

        val nextElapsed = state.elapsedSeconds + 1
        val nextStepIdx = (nextElapsed / STEP_DURATION_SEC)
        val nextTarget = (START_WATTS + nextStepIdx * STEP_INCREMENT_WATTS).coerceAtMost(MAX_WATTS)

        val effectivePower = if (measuredWatts > 0) measuredWatts else state.targetWatts
        val updatedWindow = (state.recent60Samples + effectivePower).takeLast(60)
        val windowAvg = if (updatedWindow.isNotEmpty()) {
            updatedWindow.average().roundToInt()
        } else {
            effectivePower
        }
        val best1Min = maxOf(state.best1MinAvgWatts, windowAvg)
        val peakHr = maxOf(state.peakHrBpm, measuredHrBpm)

        val updatedHistory = if (nextStepIdx > state.currentStepIndex && nextTarget > (state.stepHistoryWatts.lastOrNull() ?: 0)) {
            state.stepHistoryWatts + nextTarget
        } else {
            state.stepHistoryWatts
        }

        val lowCadence = autoFailOnDrop && nextElapsed >= 45 && measuredCadence in 1..39
        val streak = if (lowCadence) state.lowCadenceStreakSec + 1 else 0

        if (streak >= 6 || nextTarget >= MAX_WATTS && (nextElapsed % STEP_DURATION_SEC == 59)) {
            return finish(
                state.copy(
                    elapsedSeconds = nextElapsed,
                    currentStepIndex = nextStepIdx,
                    targetWatts = nextTarget,
                    liveWatts = measuredWatts,
                    liveCadenceRpm = measuredCadence,
                    liveHrBpm = measuredHrBpm,
                    peakHrBpm = peakHr,
                    best1MinAvgWatts = best1Min,
                    recent60Samples = updatedWindow,
                    stepHistoryWatts = updatedHistory
                )
            )
        }

        return state.copy(
            elapsedSeconds = nextElapsed,
            currentStepIndex = nextStepIdx,
            targetWatts = nextTarget,
            liveWatts = measuredWatts,
            liveCadenceRpm = measuredCadence,
            liveHrBpm = measuredHrBpm,
            peakHrBpm = peakHr,
            best1MinAvgWatts = best1Min,
            lowCadenceStreakSec = streak,
            recent60Samples = updatedWindow,
            stepHistoryWatts = updatedHistory,
            statusNote = if (streak > 0) {
                "Keep cadence above 40 RPM! (${6 - streak}s)"
            } else {
                "Step ${nextStepIdx + 1}: Hold $nextTarget W (+20W in ${60 - (nextElapsed % 60)}s)"
            }
        )
    }

    fun finish(state: RampTestState): RampTestState {
        val peak1Min = if (state.best1MinAvgWatts > 0) state.best1MinAvgWatts else state.targetWatts
        val ftp = (peak1Min * 0.75f).roundToInt().coerceIn(80, 500)
        return state.copy(
            isRunning = false,
            isPaused = false,
            isFinished = true,
            best1MinAvgWatts = peak1Min,
            calculatedFtpWatts = ftp,
            statusNote = "Ramp test complete! Estimated FTP: $ftp W"
        )
    }
}
