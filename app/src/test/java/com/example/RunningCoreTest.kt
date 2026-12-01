package com.example

import com.example.ble.FitnessMachineStatus
import com.example.ble.FtmsProtocol
import com.example.running.PaceZone
import com.example.running.RunBlock
import com.example.running.RunBlockType
import com.example.running.RunEngine
import com.example.running.RunMath
import com.example.running.RunPauseReason
import com.example.running.RunSessionKind
import com.example.running.RunSessionState
import com.example.running.RunTestProtocols
import com.example.running.RunWorkout
import com.example.running.RunWorkoutPresets
import com.example.running.RunnerProfile
import com.example.running.Xv9Limits
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunningCoreTest {

    private val profile = RunnerProfile(ftPaceKmh = 12.0f)

    /** Runs the start countdown and ticks with the belt perfectly following the commanded speed. */
    private fun startAndRun(state: RunSessionState, seconds: Int): RunSessionState {
        var s = state
        repeat(RunEngine.START_COUNTDOWN_SEC) { s = RunEngine.tick(s, 0f, 0f, 0) }
        repeat(seconds) {
            s = RunEngine.tick(s, s.commandedSpeedKmh, Xv9Limits.levelToPercent(s.targetInclineLevel), 0)
        }
        return s
    }

    // ---------------------------------------------------------------- Pace math & zones

    @Test
    fun paceFormatting_and_parsing_roundTrip() {
        assertEquals("5:00 /km", RunMath.formatPace(12f))
        assertEquals("6:00", RunMath.formatPace(10f, withUnit = false))
        assertEquals("--:-- /km", RunMath.formatPace(0f))
        assertEquals(12f, RunMath.parsePaceToKmh("5:00")!!, 0.001f)
        assertNull(RunMath.parsePaceToKmh("5:75"))
        assertEquals(25 * 60, RunMath.parseDurationToSec("25:00"))
        assertEquals(3600 + 45 * 60 + 30, RunMath.parseDurationToSec("1:45:30"))
    }

    @Test
    fun speedClamp_respectsXv9Range_andTenthSteps() {
        assertEquals(16.0f, RunMath.clampSpeed(19.3f), 0.001f)
        assertEquals(1.0f, RunMath.clampSpeed(0.2f), 0.001f)
        assertEquals(10.3f, RunMath.clampSpeed(10.27f), 0.001f)
        assertEquals(14.0f, RunMath.clampSpeed(15.5f, maxKmh = 14f), 0.001f)
    }

    @Test
    fun zones_matchProposalBoundaries() {
        assertEquals(PaceZone.Z1, PaceZone.forPercent(76.9f))
        assertEquals(PaceZone.Z2, PaceZone.forPercent(77f))
        assertEquals(PaceZone.Z3, PaceZone.forPercent(90f))
        assertEquals(PaceZone.Z4, PaceZone.forPercent(100f))
        assertEquals(PaceZone.Z5, PaceZone.forPercent(105f))
        assertEquals(PaceZone.Z6, PaceZone.forPercent(113f))

        val zones = RunMath.zonesFor(12f)
        assertEquals(6, zones.size)
        assertNull(zones.first().lowKmh)
        assertEquals(9.2f, zones.first().highKmh!!, 0.001f) // 77% of 12
        assertNull(zones.last().highKmh)
        assertEquals(13.4f, zones.last().lowKmh!!, 0.001f) // 112% of 12
    }

    @Test
    fun riegelEstimate_isSlowerThanRacePace_forShortRaces() {
        val ftp = RunMath.ftPaceFromRaceTime(5f, 25 * 60)!! // 5K in 25:00 = 12 km/h
        assertTrue("FTPace $ftp should be a bit slower than 5K pace", ftp in 11.0f..11.8f)
        val fromMarathon = RunMath.ftPaceFromRaceTime(42.195f, 4 * 3600)!!
        assertTrue("Marathon-derived FTPace should exceed marathon pace", fromMarathon > 42.195f / 4f)
    }

    @Test
    fun gradeAdjustedPace_and_effortLockInverse() {
        assertEquals(10f * 1.27f, RunMath.gapSpeed(10f, 6f), 0.001f)
        val belt = RunMath.beltSpeedForGap(12f, 6f)
        assertEquals(12f, RunMath.gapSpeed(belt, 6f), 0.001f)
    }

    // ---------------------------------------------------------------- Workout engine

    @Test
    fun workout_startsWithCountdown_thenSoftRampsToTarget() {
        val s0 = RunEngine.create(RunSessionKind.WORKOUT, RunWorkoutPresets.ALL.first(), profile)
        assertEquals(RunEngine.START_COUNTDOWN_SEC, s0.startCountdown)
        assertEquals(Xv9Limits.MIN_SPEED_KMH, s0.commandedSpeedKmh, 0.001f)

        var s = s0
        repeat(RunEngine.START_COUNTDOWN_SEC) { s = RunEngine.tick(s, 0f, 0f, 0) }
        assertTrue(s.isStarted)
        assertEquals(0, s.elapsedSec)
        assertTrue("soft start keeps commanded below target", s.commandedSpeedKmh < s.targetSpeedKmh)

        repeat(RunEngine.SOFT_START_SEC + 1) { s = RunEngine.tick(s, s.commandedSpeedKmh, 0f, 0) }
        assertEquals(s.targetSpeedKmh, s.commandedSpeedKmh, 0.001f)
    }

    @Test
    fun workout_advancesBlocks_andAccumulatesDistanceAndClimb() {
        val w = RunWorkout(
            title = "T", category = "T", description = "",
            blocks = listOf(
                RunBlock(label = "A", durationSec = 10, startPct = 80),
                RunBlock(label = "B", durationSec = 10, startPct = 100, inclineLevel = 5)
            )
        )
        var s = startAndRun(RunEngine.create(RunSessionKind.WORKOUT, w, profile), 12)
        assertEquals(1, s.blockIndex)
        assertEquals(5, s.targetInclineLevel)
        assertEquals(12f, s.targetSpeedKmh, 0.001f)
        repeat(10) { s = RunEngine.tick(s, s.commandedSpeedKmh, 5f, 0) }
        assertTrue(s.isFinished)
        assertTrue(s.distanceM > 0f)
        assertTrue("climbing at 5% should gain elevation", s.elevationGainM > 0.5f)
        assertEquals(s.movingSamples, s.zoneSeconds.sum())
    }

    @Test
    fun preChangeCue_firesFiveSecondsBeforeSpeedOrInclineChange() {
        val w = RunWorkout(
            title = "T", category = "T", description = "",
            blocks = listOf(
                RunBlock(label = "Easy", durationSec = 30, startPct = 80),
                RunBlock(label = "Hard", durationSec = 30, startPct = 100, inclineLevel = 2)
            )
        )
        var s = startAndRun(RunEngine.create(RunSessionKind.WORKOUT, w, profile), 24)
        assertNull("no cue 6s out", s.cue)
        s = RunEngine.tick(s, s.commandedSpeedKmh, 0f, 0)
        val cue = s.cue
        assertNotNull(cue)
        assertEquals(5, cue!!.secondsLeft)
        assertEquals(12f, cue.nextSpeedKmh, 0.001f)
        assertEquals(2, cue.nextInclineLevel)
        // Zones are grade-adjusted: 12 km/h (100%) at +2% incline ≈ 109% effort → Z5
        assertTrue(cue.message, cue.message.startsWith("Next: Z5 · 12.0 km/h · Incline 2"))
    }

    @Test
    fun intensityBias_scalesTargets_withinPlusMinusTen() {
        var s = startAndRun(RunEngine.create(RunSessionKind.WORKOUT, RunWorkoutPresets.ALL[2], profile), 700)
        val base = s.targetSpeedKmh
        repeat(10) { s = RunEngine.adjustBias(s, +2) }
        assertEquals(10, s.biasPercent)
        assertEquals(RunMath.clampSpeed(base * 1.10f), s.targetSpeedKmh, 0.11f)
        s = RunEngine.adjustBias(s, -40)
        assertEquals(-10, s.biasPercent)
    }

    @Test
    fun gapLock_trimsSpeed_whenRunnerRaisesIncline() {
        val free = RunEngine.create(RunSessionKind.FREE_RUN, RunTestProtocols.freeRun(10f), profile)
        var s = startAndRun(free, 10)
        assertEquals(10f, s.targetSpeedKmh, 0.001f)

        val unlocked = RunEngine.setIncline(s, 6)
        assertEquals(10f, unlocked.targetSpeedKmh, 0.001f)

        s = RunEngine.toggleGapLock(s)
        s = RunEngine.setIncline(s, 6)
        assertEquals(RunMath.clampSpeed(10f / 1.27f), s.targetSpeedKmh, 0.001f)
    }

    @Test
    fun outdoorBaseline_appliesLevel1_onlyToFlatTrainingBlocks() {
        val w = RunWorkout(
            title = "T", category = "T", description = "",
            blocks = listOf(
                RunBlock(label = "WU", durationSec = 10, startPct = 70, type = RunBlockType.WARMUP),
                RunBlock(label = "Main", durationSec = 10, startPct = 90)
            )
        )
        var s = RunEngine.create(RunSessionKind.WORKOUT, w, profile.copy(outdoorBaselineEnabled = true))
        assertEquals(0, s.targetInclineLevel)
        s = startAndRun(s, 11)
        assertEquals(1, s.targetInclineLevel)
    }

    @Test
    fun freeRun_speedNudges_clampToTreadmillRange() {
        var s = startAndRun(RunEngine.create(RunSessionKind.FREE_RUN, RunTestProtocols.freeRun(15.8f), profile), 10)
        repeat(10) { s = RunEngine.nudgeSpeed(s, 0.1f) }
        assertEquals(16.0f, s.targetSpeedKmh, 0.001f)
        repeat(300) { s = RunEngine.nudgeSpeed(s, -0.1f) }
        assertEquals(1.0f, s.targetSpeedKmh, 0.001f)
    }

    @Test
    fun pause_resumeCountdown_and_hardwareStopsTakePriority() {
        var s = startAndRun(RunEngine.create(RunSessionKind.WORKOUT, RunWorkoutPresets.ALL.first(), profile), 20)
        val elapsed = s.elapsedSec
        s = RunEngine.pause(s, RunPauseReason.SAFETY_KEY)
        s = RunEngine.pause(s, RunPauseReason.USER)
        assertEquals(RunPauseReason.SAFETY_KEY, s.pauseReason)
        repeat(5) { s = RunEngine.tick(s, 0f, 0f, 0) }
        assertEquals("clock frozen while paused", elapsed, s.elapsedSec)

        s = RunEngine.requestResume(s)
        repeat(RunEngine.RESUME_COUNTDOWN_SEC) { s = RunEngine.tick(s, 0f, 0f, 0) }
        assertFalse(s.isPaused)
        assertEquals(RunEngine.SOFT_START_SEC, s.softStartRemainingSec)
    }

    @Test
    fun consoleOverride_suspendsAutoControl_butClockKeepsRunning() {
        var s = startAndRun(RunEngine.create(RunSessionKind.WORKOUT, RunWorkoutPresets.ALL.first(), profile), 20)
        s = RunEngine.suspendAutoControl(s, "Console speed change")
        assertTrue(s.autoControlSuspended)
        val before = s.elapsedSec
        s = RunEngine.tick(s, 9f, 0f, 0)
        assertEquals(before + 1, s.elapsedSec)
        s = RunEngine.resumeAutoControl(s)
        assertFalse(s.autoControlSuspended)
        assertNull(s.overrideMessage)
    }

    // ---------------------------------------------------------------- FTPace tests

    @Test
    fun rampTest_scoresBestCompletedMinute_timesMultiplier() {
        val w = RunTestProtocols.rampTest(baselineKmh = 8f, maxSpeedKmh = 16f)
        assertEquals(RunBlockType.WARMUP, w.blocks.first().type)
        assertEquals(RunBlockType.COOLDOWN, w.blocks.last().type)
        assertEquals(17, w.blocks.count { it.type == RunBlockType.WORK }) // 8.0 .. 16.0 by 0.5

        var s = startAndRun(RunEngine.create(RunSessionKind.RAMP_TEST, w, profile), RunTestProtocols.RAMP_WARMUP_SEC + 4 * 60 + 30)
        assertTrue(s.isInRampSteps)
        assertEquals(9.5f, s.rampBestCompletedKmh, 0.001f) // steps 8.0, 8.5, 9.0, 9.5 completed
        s = RunEngine.endTestEffort(s)
        assertEquals(RunBlockType.COOLDOWN, s.currentBlock?.type)
        val result = s.testResult!!
        assertEquals(RunMath.roundTenth(9.5f * 0.76f), result.ftPaceKmh, 0.001f)
    }

    @Test
    fun thresholdTest_scores95PercentOfEffortAverage() {
        val w = RunTestProtocols.thresholdTest(startKmh = 12f, maxSpeedKmh = 16f)
        var s = startAndRun(RunEngine.create(RunSessionKind.THRESHOLD_TEST, w, profile), RunTestProtocols.THRESHOLD_WARMUP_SEC)
        assertTrue(s.isInThresholdEffort)
        s = RunEngine.nudgeSpeed(s, 0.5f)
        assertEquals(12.5f, s.targetSpeedKmh, 0.001f)
        repeat(RunTestProtocols.THRESHOLD_TEST_SEC) { s = RunEngine.tick(s, 12.5f, 0f, 0) }
        assertEquals(RunBlockType.COOLDOWN, s.currentBlock?.type)
        assertEquals(RunMath.roundTenth(12.5f * 0.95f), s.testResult!!.ftPaceKmh, 0.001f)
    }

    @Test
    fun presets_coverProposedLibrary_andStayInsideXv9Limits() {
        val titles = RunWorkoutPresets.ALL.map { it.title }
        listOf("Easy Z2 Base", "Tempo Cruise", "3×8 min Threshold", "5×3 min VO2 Max", "Hill Repeats", "Rolling Hills", "Progressive Long Run")
            .forEach { assertTrue("missing $it", it in titles) }
        RunWorkoutPresets.ALL.forEach { w ->
            assertTrue(w.maxIncline <= Xv9Limits.MAX_INCLINE_LEVEL)
            assertTrue(w.estimatedDurationSec(12f) > 15 * 60)
        }
    }

    // ---------------------------------------------------------------- Treadmill FTMS protocol

    @Test
    fun treadmillControlPackets_matchFtmsEncoding() {
        assertArrayEquals(byteArrayOf(0x02, 0x7C, 0x04), FtmsProtocol.buildTargetSpeedPacket(11.48f)) // 1148 = 0x047C
        assertArrayEquals(byteArrayOf(0x03, 0x3C, 0x00), FtmsProtocol.buildTargetInclinationPacket(6f)) // 60 = 0x003C
        assertArrayEquals(byteArrayOf(0x08, 0x01), FtmsProtocol.stopOrPausePacket(pause = false))
        assertArrayEquals(byteArrayOf(0x08, 0x02), FtmsProtocol.stopOrPausePacket(pause = true))
    }

    @Test
    fun treadmillData_parsesSpeedDistanceInclineAndHr() {
        // Flags: distance (0x04) + incline (0x08) + elevation (0x10) + HR (0x100) = 0x011C
        val bytes = byteArrayOf(
            0x1C, 0x01,
            0x7C, 0x04,             // speed 11.48 km/h
            0x10, 0x27, 0x00,       // distance 10000 m
            0x32, 0x00, 0x00, 0x00, // incline 5.0 %, ramp angle
            0x64, 0x00, 0x00, 0x00, // +10.0 m, -0.0 m
            0x8C.toByte()           // HR 140
        )
        val p = FtmsProtocol.parseTreadmillData(bytes)!!
        assertEquals(11.48f, p.speedKmh!!, 0.001f)
        assertEquals(10000, p.totalDistanceMeters)
        assertEquals(5.0f, p.inclinePercent!!, 0.001f)
        assertEquals(10.0f, p.positiveElevationGainMeters!!, 0.001f)
        assertEquals(140, p.heartRateBpm)
    }

    @Test
    fun machineStatus_decodesSafetyKeyConsoleAndTargetChanges() {
        assertEquals(FitnessMachineStatus.StoppedBySafetyKey, FtmsProtocol.parseFitnessMachineStatus(byteArrayOf(0x03)))
        assertEquals(FitnessMachineStatus.StoppedOrPausedByUser(paused = false), FtmsProtocol.parseFitnessMachineStatus(byteArrayOf(0x02, 0x01)))
        assertEquals(FitnessMachineStatus.ControlPermissionLost, FtmsProtocol.parseFitnessMachineStatus(byteArrayOf(0xFF.toByte())))
        val speed = FtmsProtocol.parseFitnessMachineStatus(byteArrayOf(0x05, 0xE8.toByte(), 0x03)) as FitnessMachineStatus.TargetSpeedChanged
        assertEquals(10.0f, speed.speedKmh, 0.001f)
        val incline = FtmsProtocol.parseFitnessMachineStatus(byteArrayOf(0x06, 0x1E, 0x00)) as FitnessMachineStatus.TargetInclineChanged
        assertEquals(3.0f, incline.inclinePercent, 0.001f)
        assertTrue(FtmsProtocol.isTreadmillServiceData(byteArrayOf(0x01, 0x01, 0x00)))
        assertFalse(FtmsProtocol.isTreadmillServiceData(byteArrayOf(0x01, 0x20, 0x00)))
    }
}
