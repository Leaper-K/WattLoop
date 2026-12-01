package com.example.running

import android.content.Context
import com.example.ble.BleConnectionState
import com.example.ble.BleTrainerManager
import com.example.ble.FitnessMachineStatus
import com.example.strava.TcxWorkoutBuilder
import com.example.strava.WorkoutTrackpoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Drives the Run mode: ticks [RunEngine] once per second, sends FTMS speed/incline commands to the
 * treadmill (or a built-in simulator), plays pre-change cues, and backs off whenever the physical
 * console, safety key, or another FTMS client takes over.
 */
class RunningController(
    context: Context,
    private val ble: BleTrainerManager,
    private val scope: CoroutineScope
) {
    private val store = RunningStore(context.applicationContext)
    private val cues = RunCuePlayer(context)

    val profile: StateFlow<RunnerProfile> =
        store.profileFlow.stateIn(scope, SharingStarted.Eagerly, RunnerProfile())
    val customWorkouts: StateFlow<List<RunWorkout>> =
        store.customWorkoutsFlow.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val history: StateFlow<List<RunHistoryEntry>> =
        store.historyFlow.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _session = MutableStateFlow(RunSessionState())
    val session: StateFlow<RunSessionState> = _session.asStateFlow()

    private val _isSimulating = MutableStateFlow(true)
    val isSimulating: StateFlow<Boolean> = _isSimulating.asStateFlow()

    private val _testResultSaved = MutableStateFlow(false)
    val testResultSaved: StateFlow<Boolean> = _testResultSaved.asStateFlow()

    private var loopJob: Job? = null
    private val trackpoints = mutableListOf<WorkoutTrackpoint>()
    private var sessionStartEpochMs = 0L
    private var historySaved = false

    // Treadmill command bookkeeping
    private var beltRunning = false
    private var lastBeltStartMs = 0L
    private var lastSentSpeed = Float.NaN
    private var lastSentInclineLevel = -1
    private var lastSpeedCmdMs = 0L
    private var lastInclineCmdMs = 0L
    private var driftTicks = 0
    private var stoppedTicks = 0

    // Simulator state
    private var simSpeed = 0f
    private var simIncline = 0f

    init {
        scope.launch {
            ble.machineStatusEvents.collect { onMachineStatus(it) }
        }
    }

    fun isTreadmillConnected(): Boolean {
        val st = ble.uiState.value
        return st.connectionState == BleConnectionState.CONNECTED && st.isTreadmill
    }

    private fun treadmillAvailable(): Boolean = isTreadmillConnected() && !profile.value.forceSimulator

    private val isLive: Boolean get() = !_isSimulating.value

    // -------------------------------------------------------------------------------------
    // Session lifecycle
    // -------------------------------------------------------------------------------------

    fun startWorkout(workout: RunWorkout) = start(RunSessionKind.WORKOUT, workout)

    fun startFreeRun(startKmh: Float? = null) {
        val p = profile.value
        val speed = startKmh ?: RunMath.clampSpeed(p.ftPaceKmh * 0.80f, p.safeMaxSpeedKmh)
        start(RunSessionKind.FREE_RUN, RunTestProtocols.freeRun(speed))
    }

    fun startRampTest(baselineKmh: Float) {
        val p = profile.value
        updateProfile(p.copy(rampBaselineKmh = baselineKmh))
        start(RunSessionKind.RAMP_TEST, RunTestProtocols.rampTest(baselineKmh, p.safeMaxSpeedKmh))
    }

    fun startThresholdTest(startKmh: Float) {
        val p = profile.value
        updateProfile(p.copy(thresholdTestStartKmh = startKmh))
        start(RunSessionKind.THRESHOLD_TEST, RunTestProtocols.thresholdTest(startKmh, p.safeMaxSpeedKmh))
    }

    private fun start(kind: RunSessionKind, workout: RunWorkout) {
        loopJob?.cancel()
        _isSimulating.value = !treadmillAvailable()
        _session.value = RunEngine.create(kind, workout, profile.value)
        _testResultSaved.value = false
        trackpoints.clear()
        sessionStartEpochMs = System.currentTimeMillis()
        historySaved = false
        beltRunning = false
        lastSentSpeed = Float.NaN
        lastSentInclineLevel = -1
        driftTicks = 0
        stoppedTicks = 0
        simSpeed = 0f
        simIncline = 0f
        loopJob = scope.launch {
            while (isActive) {
                delay(1000L)
                step()
                if (_session.value.isFinished) break
            }
        }
    }

    private fun step() {
        val prev = _session.value
        if (prev.isFinished) return
        val now = System.currentTimeMillis()
        val telemetry = ble.uiState.value.telemetry

        // Treadmill dropped mid-session: stop auto-control and pause
        if (isLive && !isTreadmillConnected() && !prev.isPaused) {
            _session.value = RunEngine.pause(prev, RunPauseReason.BELT_STOPPED)
                .copy(overrideMessage = "Treadmill disconnected — reconnect, then tap Resume")
            beltRunning = false
            playWarning()
            return
        }

        val liveSpeed: Float
        val liveInclinePct: Float
        if (isLive) {
            val fresh = now - telemetry.lastTreadmillPacketMillis < 5_000L
            liveSpeed = if (fresh) telemetry.treadmillSpeedKmh else 0f
            liveInclinePct = if (fresh) telemetry.treadmillInclinePercent else 0f
        } else {
            val moving = prev.isStarted && !prev.isPaused
            val targetSpeed = if (moving) prev.commandedSpeedKmh else 0f
            val targetIncline = if (moving) Xv9Limits.levelToPercent(prev.targetInclineLevel) else 0f
            simSpeed = approach(simSpeed, targetSpeed, 1.2f)
            simIncline = approach(simIncline, targetIncline, 1.0f)
            liveSpeed = RunMath.roundTenth(simSpeed)
            liveInclinePct = simIncline
        }
        val hrFresh = now - telemetry.lastHrmPacketMillis < 6_000L
        val hr = if (hrFresh) telemetry.heartRateBpm else 0

        var next = RunEngine.tick(prev, liveSpeed, liveInclinePct, hr)

        if (isLive && next.isStarted && !next.isPaused && !next.isFinished) {
            next = applySafetyHeuristics(next, liveSpeed, now)
        }

        _session.value = next
        applyBeltEffects(prev, next)
        playCues(prev, next)

        if (next.elapsedSec != prev.elapsedSec) {
            trackpoints += WorkoutTrackpoint(
                timestampMillis = now,
                distanceMeters = next.distanceM,
                altitudeMeters = 10f + next.elevationGainM,
                speedMps = next.liveSpeedKmh / 3.6f,
                watts = 0,
                cadenceRpm = 0,
                heartRateBpm = next.liveHrBpm
            )
        }

        if (next.isFinished && !prev.isFinished) onFinished(next)
    }

    private fun approach(current: Float, target: Float, maxStep: Float): Float =
        if (abs(target - current) <= maxStep) target else current + maxStep * if (target > current) 1f else -1f

    /** Detects console takeover or a stopped belt from live telemetry when no status event arrives. */
    private fun applySafetyHeuristics(state: RunSessionState, liveSpeed: Float, now: Long): RunSessionState {
        var s = state
        // Belt stopped (console STOP, safety key on a bridge that doesn't report it, power loss)
        if (beltRunning && liveSpeed < 0.3f && now - lastBeltStartMs > 12_000L) {
            stoppedTicks++
            if (stoppedTicks >= 3) {
                stoppedTicks = 0
                beltRunning = false
                playWarning()
                return RunEngine.pause(s, RunPauseReason.BELT_STOPPED)
            }
        } else stoppedTicks = 0

        // Console speed buttons: belt settles far from what we commanded long after our last command
        if (!s.autoControlSuspended && !lastSentSpeed.isNaN() && liveSpeed > 0.3f &&
            now - lastSpeedCmdMs > 12_000L && abs(liveSpeed - lastSentSpeed) > 0.6f
        ) {
            driftTicks++
            if (driftTicks >= 4) {
                driftTicks = 0
                playWarning()
                s = RunEngine.suspendAutoControl(
                    s, String.format(Locale.US, "Console speed change (%.1f km/h) — auto-control paused", liveSpeed)
                )
            }
        } else driftTicks = 0
        return s
    }

    private fun applyBeltEffects(prev: RunSessionState, next: RunSessionState) {
        if (!isLive) return
        val countdownDone = prev.startCountdown > 0 && next.startCountdown == 0 && next.isRunning
        val resumed = prev.isPaused && !next.isPaused && !next.isFinished
        if (countdownDone || resumed) startBelt()
        if (next.isStarted && !next.isPaused && !next.autoControlSuspended && !next.isFinished) {
            sendTargets(next)
        }
    }

    private fun startBelt() {
        ble.startTreadmillBelt()
        beltRunning = true
        lastBeltStartMs = System.currentTimeMillis()
        lastSentSpeed = Float.NaN
        lastSentInclineLevel = -1 // XV9 zeroes incline whenever the belt stops
    }

    private fun stopBelt() {
        if (!isLive) return
        ble.stopTreadmillBelt(pause = false)
        beltRunning = false
    }

    private fun sendTargets(s: RunSessionState) {
        val now = System.currentTimeMillis()
        if (lastSentSpeed.isNaN() || abs(s.commandedSpeedKmh - lastSentSpeed) >= 0.05f) {
            ble.setTreadmillTargetSpeed(s.commandedSpeedKmh)
            lastSentSpeed = s.commandedSpeedKmh
            lastSpeedCmdMs = now
        }
        if (s.targetInclineLevel != lastSentInclineLevel) {
            ble.setTreadmillTargetIncline(Xv9Limits.levelToPercent(s.targetInclineLevel))
            lastSentInclineLevel = s.targetInclineLevel
            lastInclineCmdMs = now
        }
    }

    /** Pushes freshly changed targets right away (instead of waiting for the next tick). */
    private fun pushTargetsNow() {
        val s = _session.value
        if (isLive && s.isStarted && !s.isPaused && !s.autoControlSuspended && !s.isFinished) sendTargets(s)
    }

    private fun playCues(prev: RunSessionState, next: RunSessionState) {
        val p = profile.value
        if (next.startCountdown > 0 && next.startCountdown != prev.startCountdown) {
            cues.countdownBeep(p.cueSoundEnabled, p.cueVibrationEnabled)
        }
        if (next.resumeCountdown > 0 && next.resumeCountdown != prev.resumeCountdown) {
            cues.countdownBeep(p.cueSoundEnabled, p.cueVibrationEnabled)
        }
        val cue = next.cue
        if (cue != null && cue.secondsLeft != prev.cue?.secondsLeft) {
            when (cue.secondsLeft) {
                RunEngine.CUE_LEAD_SEC -> cues.changeBeep(p.cueSoundEnabled, p.cueVibrationEnabled)
                in 1..3 -> cues.countdownBeep(p.cueSoundEnabled, p.cueVibrationEnabled)
            }
        }
        if (next.blockIndex != prev.blockIndex && !next.isFinished) {
            cues.changeBeep(p.cueSoundEnabled, p.cueVibrationEnabled)
        }
    }

    private fun playWarning() {
        val p = profile.value
        cues.warningAlert(p.cueSoundEnabled, p.cueVibrationEnabled)
    }

    private fun onFinished(state: RunSessionState) {
        stopBelt()
        val p = profile.value
        cues.changeBeep(p.cueSoundEnabled, p.cueVibrationEnabled)
        saveHistory(state)
    }

    private fun saveHistory(state: RunSessionState) {
        if (historySaved || state.elapsedSec < 60) return
        historySaved = true
        val entry = RunHistoryEntry(
            id = UUID.randomUUID().toString(),
            timestampMs = sessionStartEpochMs,
            title = state.workout.title,
            kind = state.kind,
            durationSec = state.elapsedSec,
            distanceM = state.distanceM,
            elevationGainM = state.elevationGainM,
            avgSpeedKmh = state.avgSpeedKmh,
            avgGapKmh = state.avgGapKmh,
            avgHrBpm = state.avgHrBpm,
            zoneSeconds = state.zoneSeconds,
            testFtPaceKmh = state.testResult?.ftPaceKmh
        )
        scope.launch { store.addHistory(entry) }
    }

    // -------------------------------------------------------------------------------------
    // FTMS machine status (console / safety key arbitration)
    // -------------------------------------------------------------------------------------

    private fun onMachineStatus(status: FitnessMachineStatus) {
        val s = _session.value
        if (!isLive || !s.isRunning || s.isFinished) return
        val now = System.currentTimeMillis()
        val active = s.isStarted && !s.isPaused
        when (status) {
            is FitnessMachineStatus.StoppedBySafetyKey -> {
                beltRunning = false
                _session.value = RunEngine.pause(s, RunPauseReason.SAFETY_KEY)
                playWarning()
            }
            is FitnessMachineStatus.StoppedOrPausedByUser -> {
                beltRunning = false
                if (!s.isPaused) playWarning()
                _session.value = RunEngine.pause(s, RunPauseReason.BELT_STOPPED)
            }
            is FitnessMachineStatus.StartedOrResumedByUser -> {
                if (s.isPaused && s.resumeCountdown == 0) {
                    _session.value = s.copy(overrideMessage = "Belt started on the console — tap Resume to continue")
                }
            }
            is FitnessMachineStatus.TargetSpeedChanged -> {
                val ours = !lastSentSpeed.isNaN() && abs(status.speedKmh - lastSentSpeed) <= 0.15f
                if (active && !s.autoControlSuspended && !ours && now - lastSpeedCmdMs > 1_500L) {
                    playWarning()
                    _session.value = RunEngine.suspendAutoControl(
                        s, String.format(Locale.US, "Console speed change (%.1f km/h) — auto-control paused", status.speedKmh)
                    )
                }
            }
            is FitnessMachineStatus.TargetInclineChanged -> {
                val sentPct = Xv9Limits.levelToPercent(lastSentInclineLevel)
                val ours = lastSentInclineLevel >= 0 && abs(status.inclinePercent - sentPct) <= 0.5f
                if (active && !s.autoControlSuspended && !ours && now - lastInclineCmdMs > 1_500L) {
                    playWarning()
                    _session.value = RunEngine.suspendAutoControl(
                        s, "Console incline change (Level ${Xv9Limits.percentToLevel(status.inclinePercent)}) — auto-control paused"
                    )
                }
            }
            is FitnessMachineStatus.ControlPermissionLost -> {
                if (active && !s.autoControlSuspended) {
                    playWarning()
                    _session.value = RunEngine.suspendAutoControl(s, "Treadmill console took control — auto-control paused")
                }
            }
            else -> Unit
        }
    }

    // -------------------------------------------------------------------------------------
    // User actions
    // -------------------------------------------------------------------------------------

    private inline fun mutate(block: (RunSessionState) -> RunSessionState) {
        _session.value = block(_session.value)
    }

    fun togglePause() {
        val before = _session.value
        mutate { RunEngine.togglePause(it) }
        val after = _session.value
        if (!before.isPaused && after.isPaused) stopBelt()
    }

    fun resumeAutoControl() {
        lastSentSpeed = Float.NaN
        lastSentInclineLevel = -1
        driftTicks = 0
        mutate { RunEngine.resumeAutoControl(it) }
        pushTargetsNow()
    }

    private fun reclaimControlIfSuspended() {
        if (_session.value.autoControlSuspended) resumeAutoControl()
    }

    fun nudgeSpeed(deltaKmh: Float) {
        reclaimControlIfSuspended()
        mutate { RunEngine.nudgeSpeed(it, deltaKmh) }
        pushTargetsNow()
    }

    fun adjustBias(delta: Int) {
        reclaimControlIfSuspended()
        mutate { RunEngine.adjustBias(it, delta) }
        pushTargetsNow()
    }

    fun setIncline(level: Int) {
        reclaimControlIfSuspended()
        mutate { RunEngine.setIncline(it, level) }
        pushTargetsNow()
    }

    fun nudgeIncline(delta: Int) {
        reclaimControlIfSuspended()
        mutate { RunEngine.nudgeIncline(it, delta) }
        pushTargetsNow()
    }

    fun toggleGapLock() {
        mutate { RunEngine.toggleGapLock(it) }
        pushTargetsNow()
    }

    fun toggleOutdoorBaseline() {
        mutate { RunEngine.toggleOutdoorBaseline(it) }
        pushTargetsNow()
    }

    fun skipBlock() {
        mutate { RunEngine.skipBlock(it) }
        pushTargetsNow()
        val s = _session.value
        if (s.isFinished) onFinished(s)
    }

    fun restartBlock() {
        mutate { RunEngine.restartBlock(it) }
        pushTargetsNow()
    }

    fun endTestEffort() {
        mutate { RunEngine.endTestEffort(it) }
        pushTargetsNow()
        val s = _session.value
        if (s.isFinished) onFinished(s)
    }

    fun finishNow() {
        loopJob?.cancel()
        val s = _session.value
        if (s.isFinished) return
        val finished = RunEngine.finish(s)
        _session.value = finished
        onFinished(finished)
    }

    /** Leaves the Run session screen: always stops the belt if we started it. */
    fun exitSession() {
        loopJob?.cancel()
        val s = _session.value
        if (!s.isFinished && s.isRunning) {
            val finished = RunEngine.finish(s)
            _session.value = finished
            saveHistory(finished)
        }
        if (beltRunning) stopBelt()
    }

    fun saveTestResult() {
        val result = _session.value.testResult ?: return
        val source = when (result.kind) {
            RunSessionKind.RAMP_TEST -> "Ramp Test"
            RunSessionKind.THRESHOLD_TEST -> "20-Min Test"
            else -> "Test"
        }
        setFtPace(result.ftPaceKmh, source)
        _testResultSaved.value = true
    }

    // -------------------------------------------------------------------------------------
    // Profile, library & history
    // -------------------------------------------------------------------------------------

    fun updateProfile(p: RunnerProfile) {
        scope.launch { store.saveProfile(p) }
    }

    fun setFtPace(kmh: Float, source: String) {
        val clamped = RunMath.roundTenth(kmh.coerceIn(4f, 25f))
        updateProfile(
            profile.value.copy(
                ftPaceKmh = clamped,
                ftPaceSource = source,
                ftPaceUpdatedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun saveCustomWorkout(workout: RunWorkout) {
        scope.launch { store.saveWorkout(workout) }
    }

    fun deleteCustomWorkout(id: String) {
        scope.launch { store.deleteWorkout(id) }
    }

    fun clearHistory() {
        scope.launch { store.clearHistory() }
    }

    // -------------------------------------------------------------------------------------
    // Strava export
    // -------------------------------------------------------------------------------------

    data class StravaRunPayload(val title: String, val description: String, val tcxXml: String)

    fun buildStravaPayload(): StravaRunPayload {
        val s = _session.value
        val durationMs = (s.elapsedSec * 1000L).coerceAtLeast(1000L)
        val startMs = if (sessionStartEpochMs > 0L) sessionStartEpochMs else System.currentTimeMillis() - durationMs
        val title = "WattLoop Run: ${s.workout.title}"
        val km = s.distanceM / 1000f
        val desc = buildString {
            appendLine("🏃 Treadmill ${if (s.kind == RunSessionKind.WORKOUT) "Workout" else s.workout.category} — ${s.workout.title}")
            appendLine(
                String.format(
                    Locale.US, "📊 %.2f km • %s avg • GAP %s • ▲+%dm",
                    km, RunMath.formatPace(s.avgSpeedKmh), RunMath.formatPace(s.avgGapKmh), s.elevationGainM.roundToInt()
                )
            )
            if (s.avgHrBpm > 0) appendLine("❤️ ${s.avgHrBpm} bpm avg")
            s.testResult?.let { appendLine("🎯 New FTPace ${RunMath.formatPace(it.ftPaceKmh)} (${RunMath.formatSpeed(it.ftPaceKmh)})") }
            append("Recorded on WattLoop Run")
        }
        val tcx = TcxWorkoutBuilder.buildTcxXml(
            workoutName = title,
            startTimeMillis = startMs,
            durationMs = durationMs,
            totalDistanceMeters = s.distanceM,
            avgWatts = 0,
            trackpoints = trackpoints.toList(),
            sport = "Running",
            caloriesOverride = (km * 70f).roundToInt() // ≈1 kcal/kg/km at ~70 kg
        )
        return StravaRunPayload(title, desc, tcx)
    }

    fun release() {
        loopJob?.cancel()
        if (beltRunning) stopBelt()
        cues.release()
    }
}
