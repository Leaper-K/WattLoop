package com.example.running

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class RunSessionKind { WORKOUT, FREE_RUN, RAMP_TEST, THRESHOLD_TEST }

enum class RunPauseReason(val message: String) {
    NONE(""),
    USER("Paused"),
    BELT_STOPPED("Belt stopped from the console"),
    SAFETY_KEY("Safety key pulled — belt stopped")
}

/** Pre-change warning shown/beeped ahead of every speed or incline change. */
data class RunCue(
    val secondsLeft: Int,
    val nextSpeedKmh: Float,
    val nextInclineLevel: Int,
    val nextZone: PaceZone,
    val message: String
)

data class RunTestResult(
    val kind: RunSessionKind,
    val ftPaceKmh: Float,
    val basisKmh: Float,
    val description: String
)

data class RunSessionState(
    val kind: RunSessionKind = RunSessionKind.FREE_RUN,
    val workout: RunWorkout = RunTestProtocols.freeRun(8f),
    val ftPaceKmh: Float = 10f,
    val maxSpeedKmh: Float = Xv9Limits.MAX_SPEED_KMH,
    val rampMultiplier: Float = 0.76f,
    // Lifecycle
    val isRunning: Boolean = false,
    val startCountdown: Int = 0,
    val isPaused: Boolean = false,
    val pauseReason: RunPauseReason = RunPauseReason.NONE,
    val resumeCountdown: Int = 0,
    val softStartRemainingSec: Int = 0,
    val softStartFromKmh: Float = Xv9Limits.MIN_SPEED_KMH,
    val isFinished: Boolean = false,
    val autoControlSuspended: Boolean = false,
    val overrideMessage: String? = null,
    // Progress
    val elapsedSec: Int = 0,
    val blockIndex: Int = 0,
    val blockElapsedSec: Int = 0,
    val blockDistanceM: Float = 0f,
    // Controls
    val biasPercent: Int = 0,
    val manualSpeedOffsetKmh: Float = 0f,
    val manualInclineOverride: Int? = null,
    val gapLock: Boolean = false,
    val outdoorBaseline: Boolean = false,
    // Targets
    val targetSpeedKmh: Float = Xv9Limits.MIN_SPEED_KMH,
    val targetInclineLevel: Int = 0,
    val commandedSpeedKmh: Float = Xv9Limits.MIN_SPEED_KMH,
    // Live
    val liveSpeedKmh: Float = 0f,
    val liveInclinePercent: Float = 0f,
    val liveHrBpm: Int = 0,
    // Totals
    val distanceM: Float = 0f,
    val elevationGainM: Float = 0f,
    val zoneSeconds: List<Int> = List(PaceZone.entries.size) { 0 },
    val speedSum: Double = 0.0,
    val gapSum: Double = 0.0,
    val movingSamples: Int = 0,
    val hrSum: Long = 0L,
    val hrSamples: Int = 0,
    val maxHrBpm: Int = 0,
    val cue: RunCue? = null,
    // Tests
    val rampBestCompletedKmh: Float = 0f,
    val thresholdSpeedSum: Double = 0.0,
    val thresholdSamples: Int = 0,
    val testResult: RunTestResult? = null
) {
    val currentBlock: RunBlock? get() = workout.blocks.getOrNull(blockIndex)
    val nextBlock: RunBlock? get() = workout.blocks.getOrNull(blockIndex + 1)
    val isOpenEnded: Boolean get() = kind == RunSessionKind.FREE_RUN
    val isStarted: Boolean get() = isRunning && startCountdown == 0

    val canNudgeSpeed: Boolean
        get() = kind == RunSessionKind.FREE_RUN || currentBlock?.selfPaced == true

    val isInRampSteps: Boolean
        get() = kind == RunSessionKind.RAMP_TEST && currentBlock?.type == RunBlockType.WORK

    val isInThresholdEffort: Boolean
        get() = kind == RunSessionKind.THRESHOLD_TEST && currentBlock?.selfPaced == true

    val blockFraction: Float
        get() {
            val b = currentBlock ?: return 0f
            if (isOpenEnded) return 0f
            return if (b.isDistanceBased) {
                (blockDistanceM / b.distanceMeters.coerceAtLeast(1)).coerceIn(0f, 1f)
            } else {
                (blockElapsedSec.toFloat() / b.durationSec.coerceAtLeast(1)).coerceIn(0f, 1f)
            }
        }

    val blockRemainingSec: Int
        get() {
            val b = currentBlock ?: return 0
            if (isOpenEnded) return 0
            return if (b.isDistanceBased) {
                val mps = (liveSpeedKmh.takeIf { it > 0.5f } ?: targetSpeedKmh).coerceAtLeast(1f) / 3.6f
                ((b.distanceMeters - blockDistanceM).coerceAtLeast(0f) / mps).roundToInt()
            } else {
                (b.durationSec - blockElapsedSec).coerceAtLeast(0)
            }
        }

    val blockRemainingMeters: Int?
        get() {
            val b = currentBlock ?: return null
            return if (b.isDistanceBased) (b.distanceMeters - blockDistanceM).roundToInt().coerceAtLeast(0) else null
        }

    val totalRemainingSec: Int
        get() {
            if (isFinished || isOpenEnded) return 0
            val future = workout.blocks.drop(blockIndex + 1).sumOf { it.estimatedDurationSec(ftPaceKmh) }
            return blockRemainingSec + future
        }

    val overallProgress: Float
        get() {
            if (isOpenEnded) return 0f
            val total = workout.estimatedDurationSec(ftPaceKmh).coerceAtLeast(1)
            val done = workout.blocks.take(blockIndex).sumOf { it.estimatedDurationSec(ftPaceKmh) }
            val cur = currentBlock?.estimatedDurationSec(ftPaceKmh) ?: 0
            return ((done + cur * blockFraction) / total).coerceIn(0f, 1f)
        }

    val liveGapKmh: Float get() = RunMath.gapSpeed(liveSpeedKmh, liveInclinePercent)
    val targetGapKmh: Float get() = RunMath.gapSpeed(targetSpeedKmh, Xv9Limits.levelToPercent(targetInclineLevel))
    val targetZone: PaceZone get() = RunMath.zoneForSpeed(targetGapKmh, ftPaceKmh)
    val liveZone: PaceZone get() = RunMath.zoneForSpeed(liveGapKmh, ftPaceKmh)
    val avgSpeedKmh: Float get() = if (elapsedSec > 0) distanceM / elapsedSec * 3.6f else 0f
    val avgMovingSpeedKmh: Float get() = if (movingSamples > 0) (speedSum / movingSamples).toFloat() else 0f
    val avgGapKmh: Float get() = if (movingSamples > 0) (gapSum / movingSamples).toFloat() else 0f
    val avgHrBpm: Int get() = if (hrSamples > 0) (hrSum / hrSamples).toInt() else 0
}

object RunEngine {
    const val START_COUNTDOWN_SEC = 3
    const val RESUME_COUNTDOWN_SEC = 3
    const val SOFT_START_SEC = 8
    const val CUE_LEAD_SEC = 5
    const val BIAS_STEP = 2
    const val BIAS_LIMIT = 10
    private const val MOVING_THRESHOLD_KMH = 0.8f

    fun create(
        kind: RunSessionKind,
        workout: RunWorkout,
        profile: RunnerProfile
    ): RunSessionState {
        val base = RunSessionState(
            kind = kind,
            workout = workout,
            ftPaceKmh = profile.ftPaceKmh.coerceIn(4f, 30f),
            maxSpeedKmh = profile.safeMaxSpeedKmh,
            rampMultiplier = profile.rampMultiplier.coerceIn(0.5f, 1.0f),
            isRunning = true,
            startCountdown = START_COUNTDOWN_SEC,
            gapLock = profile.gapEffortLockDefault,
            outdoorBaseline = profile.outdoorBaselineEnabled,
            softStartFromKmh = Xv9Limits.MIN_SPEED_KMH
        )
        return withTargets(base).copy(commandedSpeedKmh = Xv9Limits.MIN_SPEED_KMH)
    }

    // -------------------------------------------------------------------------------------
    // Targets
    // -------------------------------------------------------------------------------------

    private fun plannedIncline(state: RunSessionState, block: RunBlock, fraction: Float): Int {
        val planned = block.inclineAt(fraction)
        val isFlatTrainingBlock = block.type != RunBlockType.WARMUP && block.type != RunBlockType.COOLDOWN
        return if (state.outdoorBaseline && planned == 0 && isFlatTrainingBlock) 1 else planned
    }

    private fun targetFor(
        state: RunSessionState,
        block: RunBlock,
        fraction: Float,
        includeManual: Boolean
    ): Pair<Float, Int> {
        val planned = plannedIncline(state, block, fraction)
        val incline = if (includeManual) state.manualInclineOverride ?: planned else planned
        val biasFactor = if (block.isFixedSpeed) 1f else 1f + state.biasPercent / 100f
        var speed = block.baseSpeedAt(fraction, state.ftPaceKmh) * biasFactor
        if (includeManual && (block.selfPaced || state.isOpenEnded)) speed += state.manualSpeedOffsetKmh
        if (state.gapLock && incline != planned) {
            // Keep physiological effort constant: same flat-equivalent speed at the new incline
            val flat = RunMath.gapSpeed(speed, Xv9Limits.levelToPercent(planned))
            speed = RunMath.beltSpeedForGap(flat, Xv9Limits.levelToPercent(incline))
        }
        return RunMath.clampSpeed(speed, state.maxSpeedKmh) to incline
    }

    fun withTargets(state: RunSessionState): RunSessionState {
        val block = state.currentBlock ?: return state
        val (speed, incline) = targetFor(state, block, state.blockFraction, includeManual = true)
        val commanded = if (state.softStartRemainingSec > 0) {
            val progress = 1f - state.softStartRemainingSec.toFloat() / SOFT_START_SEC
            RunMath.roundTenth(state.softStartFromKmh + (speed - state.softStartFromKmh) * progress)
                .coerceAtMost(speed)
        } else speed
        return state.copy(
            targetSpeedKmh = speed,
            targetInclineLevel = incline,
            commandedSpeedKmh = RunMath.clampSpeed(commanded, state.maxSpeedKmh)
        )
    }

    private fun computeCue(state: RunSessionState): RunCue? {
        if (state.isOpenEnded || state.isFinished || state.isPaused) return null
        val next = state.nextBlock ?: return null
        val remaining = state.blockRemainingSec
        if (remaining !in 1..CUE_LEAD_SEC) return null
        val (nextSpeed, nextIncline) = targetFor(
            state.copy(manualInclineOverride = null, manualSpeedOffsetKmh = 0f),
            next, 0f, includeManual = false
        )
        val speedChanges = abs(nextSpeed - state.targetSpeedKmh) >= 0.1f
        val inclineChanges = nextIncline != state.targetInclineLevel
        if (!speedChanges && !inclineChanges) return null
        val zone = RunMath.zoneForSpeed(
            RunMath.gapSpeed(nextSpeed, Xv9Limits.levelToPercent(nextIncline)), state.ftPaceKmh
        )
        val msg = String.format(
            Locale.US, "Next: %s · %.1f km/h · Incline %d", zone.short, nextSpeed, nextIncline
        )
        return RunCue(remaining, nextSpeed, nextIncline, zone, msg)
    }

    // -------------------------------------------------------------------------------------
    // Tick
    // -------------------------------------------------------------------------------------

    /**
     * Advances the session by one second.
     * @param liveSpeedKmh measured belt speed (treadmill) or simulated speed.
     * @param liveInclinePercent measured incline (treadmill) or simulated incline.
     */
    fun tick(
        state: RunSessionState,
        liveSpeedKmh: Float,
        liveInclinePercent: Float,
        liveHrBpm: Int
    ): RunSessionState {
        if (!state.isRunning || state.isFinished) return state

        if (state.startCountdown > 0) {
            val next = state.startCountdown - 1
            return if (next == 0) {
                withTargets(
                    state.copy(
                        startCountdown = 0,
                        softStartRemainingSec = SOFT_START_SEC,
                        softStartFromKmh = Xv9Limits.MIN_SPEED_KMH,
                        liveSpeedKmh = liveSpeedKmh,
                        liveHrBpm = liveHrBpm
                    )
                )
            } else state.copy(startCountdown = next, liveSpeedKmh = liveSpeedKmh, liveHrBpm = liveHrBpm)
        }

        if (state.isPaused) {
            if (state.resumeCountdown > 0) {
                val next = state.resumeCountdown - 1
                if (next == 0) {
                    return withTargets(
                        state.copy(
                            isPaused = false,
                            pauseReason = RunPauseReason.NONE,
                            resumeCountdown = 0,
                            softStartRemainingSec = SOFT_START_SEC,
                            softStartFromKmh = Xv9Limits.MIN_SPEED_KMH,
                            liveSpeedKmh = liveSpeedKmh,
                            liveHrBpm = liveHrBpm
                        )
                    )
                }
                return state.copy(resumeCountdown = next, liveSpeedKmh = liveSpeedKmh, liveHrBpm = liveHrBpm)
            }
            return state.copy(liveSpeedKmh = liveSpeedKmh, liveInclinePercent = liveInclinePercent, liveHrBpm = liveHrBpm)
        }

        val speed = liveSpeedKmh.coerceAtLeast(0f)
        val incline = liveInclinePercent
        val meters = speed / 3.6f
        val climb = if (incline > 0f) meters * incline / 100f else 0f
        val gap = RunMath.gapSpeed(speed, incline)
        val moving = speed >= MOVING_THRESHOLD_KMH

        val zoneSeconds = if (moving) {
            val idx = RunMath.zoneForSpeed(gap, state.ftPaceKmh).ordinal
            state.zoneSeconds.mapIndexed { i, v -> if (i == idx) v + 1 else v }
        } else state.zoneSeconds

        var s = state.copy(
            elapsedSec = state.elapsedSec + 1,
            blockElapsedSec = state.blockElapsedSec + 1,
            blockDistanceM = state.blockDistanceM + meters,
            distanceM = state.distanceM + meters,
            elevationGainM = state.elevationGainM + climb,
            liveSpeedKmh = speed,
            liveInclinePercent = incline,
            liveHrBpm = liveHrBpm,
            zoneSeconds = zoneSeconds,
            speedSum = if (moving) state.speedSum + speed else state.speedSum,
            gapSum = if (moving) state.gapSum + gap else state.gapSum,
            movingSamples = if (moving) state.movingSamples + 1 else state.movingSamples,
            hrSum = if (liveHrBpm > 0) state.hrSum + liveHrBpm else state.hrSum,
            hrSamples = if (liveHrBpm > 0) state.hrSamples + 1 else state.hrSamples,
            maxHrBpm = maxOf(state.maxHrBpm, liveHrBpm),
            softStartRemainingSec = (state.softStartRemainingSec - 1).coerceAtLeast(0)
        )

        if (s.isInThresholdEffort && moving) {
            s = s.copy(thresholdSpeedSum = s.thresholdSpeedSum + speed, thresholdSamples = s.thresholdSamples + 1)
        }

        val block = s.currentBlock ?: return finish(s)
        val blockDone = !s.isOpenEnded && if (block.isDistanceBased) {
            s.blockDistanceM >= block.distanceMeters
        } else {
            s.blockElapsedSec >= block.durationSec
        }
        if (blockDone) {
            s = completeCurrentBlock(s)
            if (s.isFinished) return s
        }

        s = withTargets(s)
        return s.copy(cue = computeCue(s))
    }

    private fun completeCurrentBlock(state: RunSessionState): RunSessionState {
        val block = state.currentBlock ?: return finish(state)
        var s = state
        if (s.kind == RunSessionKind.RAMP_TEST && block.type == RunBlockType.WORK) {
            s = s.copy(rampBestCompletedKmh = block.fixedStartKmh ?: s.rampBestCompletedKmh)
        }
        if (s.kind == RunSessionKind.THRESHOLD_TEST && block.selfPaced) {
            s = s.copy(testResult = thresholdResult(s))
        }
        return advanceTo(s, s.blockIndex + 1)
    }

    private fun advanceTo(state: RunSessionState, index: Int): RunSessionState {
        if (index >= state.workout.blocks.size) return finish(state)
        var s = state.copy(
            blockIndex = index,
            blockElapsedSec = 0,
            blockDistanceM = 0f,
            manualInclineOverride = null,
            manualSpeedOffsetKmh = 0f,
            cue = null
        )
        // Ramp test: reaching cooldown naturally means the runner completed every step
        if (s.kind == RunSessionKind.RAMP_TEST && s.currentBlock?.type == RunBlockType.COOLDOWN && s.testResult == null) {
            s = s.copy(testResult = rampResult(s))
        }
        return withTargets(s)
    }

    // -------------------------------------------------------------------------------------
    // Test results
    // -------------------------------------------------------------------------------------

    fun rampResult(state: RunSessionState): RunTestResult? {
        val best = state.rampBestCompletedKmh
        if (best <= 0f) return null
        val ftp = RunMath.roundTenth(best * state.rampMultiplier)
        return RunTestResult(
            kind = RunSessionKind.RAMP_TEST,
            ftPaceKmh = ftp,
            basisKmh = best,
            description = String.format(
                Locale.US, "Best completed minute %.1f km/h × %.0f%%", best, state.rampMultiplier * 100f
            )
        )
    }

    fun thresholdResult(state: RunSessionState): RunTestResult? {
        if (state.thresholdSamples < 60) return null
        val avg = (state.thresholdSpeedSum / state.thresholdSamples).toFloat()
        val ftp = RunMath.roundTenth(avg * RunTestProtocols.THRESHOLD_FACTOR)
        val mins = state.thresholdSamples / 60
        return RunTestResult(
            kind = RunSessionKind.THRESHOLD_TEST,
            ftPaceKmh = ftp,
            basisKmh = RunMath.roundTenth(avg),
            description = String.format(Locale.US, "%d-min average %.1f km/h × 95%%", mins, avg)
        )
    }

    // -------------------------------------------------------------------------------------
    // User actions
    // -------------------------------------------------------------------------------------

    fun pause(state: RunSessionState, reason: RunPauseReason): RunSessionState {
        if (state.isFinished || !state.isRunning) return state
        // A hardware stop always wins over a user pause / pending resume
        val keepReason = state.isPaused && state.pauseReason.ordinal > reason.ordinal
        return state.copy(
            isPaused = true,
            pauseReason = if (keepReason) state.pauseReason else reason,
            resumeCountdown = 0,
            softStartRemainingSec = 0,
            cue = null
        )
    }

    /** Begins the 3-second resume countdown; the belt restarts and soft-ramps when it reaches 0. */
    fun requestResume(state: RunSessionState): RunSessionState {
        if (!state.isPaused || state.isFinished) return state
        return state.copy(resumeCountdown = RESUME_COUNTDOWN_SEC, autoControlSuspended = false, overrideMessage = null)
    }

    fun togglePause(state: RunSessionState): RunSessionState =
        if (state.isPaused) {
            if (state.resumeCountdown > 0) state.copy(resumeCountdown = 0) else requestResume(state)
        } else pause(state, RunPauseReason.USER)

    fun suspendAutoControl(state: RunSessionState, message: String): RunSessionState {
        if (state.isFinished || state.autoControlSuspended) return state
        return state.copy(autoControlSuspended = true, overrideMessage = message, cue = null)
    }

    fun resumeAutoControl(state: RunSessionState): RunSessionState =
        withTargets(state.copy(autoControlSuspended = false, overrideMessage = null))

    fun adjustBias(state: RunSessionState, delta: Int): RunSessionState =
        withTargets(state.copy(biasPercent = (state.biasPercent + delta).coerceIn(-BIAS_LIMIT, BIAS_LIMIT)))

    /** ±0.1 km/h in Free Run / self-paced blocks; maps to ±2 % intensity bias in structured blocks. */
    fun nudgeSpeed(state: RunSessionState, deltaKmh: Float): RunSessionState {
        if (state.isFinished) return state
        if (!state.canNudgeSpeed) return adjustBias(state, if (deltaKmh > 0) BIAS_STEP else -BIAS_STEP)
        val block = state.currentBlock ?: return state
        val base = block.baseSpeedAt(state.blockFraction, state.ftPaceKmh)
        val minOffset = Xv9Limits.MIN_SPEED_KMH - base
        val maxOffset = state.maxSpeedKmh - base
        val offset = RunMath.roundTenth((state.manualSpeedOffsetKmh + deltaKmh).coerceIn(minOffset, maxOffset))
        return withTargets(state.copy(manualSpeedOffsetKmh = offset))
    }

    fun setIncline(state: RunSessionState, level: Int): RunSessionState {
        if (state.isFinished) return state
        val clamped = level.coerceIn(Xv9Limits.MIN_INCLINE_LEVEL, Xv9Limits.MAX_INCLINE_LEVEL)
        return withTargets(state.copy(manualInclineOverride = clamped))
    }

    fun nudgeIncline(state: RunSessionState, delta: Int): RunSessionState =
        setIncline(state, state.targetInclineLevel + delta)

    fun toggleGapLock(state: RunSessionState): RunSessionState = withTargets(state.copy(gapLock = !state.gapLock))

    fun toggleOutdoorBaseline(state: RunSessionState): RunSessionState =
        withTargets(state.copy(outdoorBaseline = !state.outdoorBaseline))

    fun skipBlock(state: RunSessionState): RunSessionState {
        if (state.isFinished || state.isOpenEnded) return state
        if (state.isInRampSteps || state.isInThresholdEffort) return endTestEffort(state)
        return advanceTo(state, state.blockIndex + 1)
    }

    fun restartBlock(state: RunSessionState): RunSessionState {
        if (state.isFinished || state.isOpenEnded) return state
        return withTargets(state.copy(blockElapsedSec = 0, blockDistanceM = 0f, cue = null))
    }

    /** Runner taps STOP during the ramp steps / 20-min effort: score the test and go to cooldown. */
    fun endTestEffort(state: RunSessionState): RunSessionState {
        val cooldownIdx = state.workout.blocks.indexOfLast { it.type == RunBlockType.COOLDOWN }
        return when {
            state.isInRampSteps -> {
                val s = state.copy(testResult = rampResult(state))
                if (cooldownIdx > state.blockIndex) advanceTo(s, cooldownIdx) else finish(s)
            }
            state.isInThresholdEffort -> {
                val s = state.copy(testResult = thresholdResult(state))
                if (cooldownIdx > state.blockIndex) advanceTo(s, cooldownIdx) else finish(s)
            }
            else -> state
        }
    }

    fun finish(state: RunSessionState): RunSessionState {
        var s = state
        if (s.testResult == null) {
            s = when {
                s.kind == RunSessionKind.RAMP_TEST -> s.copy(testResult = rampResult(s))
                s.kind == RunSessionKind.THRESHOLD_TEST && s.isInThresholdEffort -> s.copy(testResult = thresholdResult(s))
                else -> s
            }
        }
        return s.copy(isRunning = false, isPaused = false, isFinished = true, cue = null, resumeCountdown = 0)
    }
}
