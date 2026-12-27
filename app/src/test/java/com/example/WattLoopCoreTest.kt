package com.example

import com.example.ble.FtmsProtocol
import com.example.data.RiderProfile
import com.example.firebase.RaceRoomPlayer
import com.example.game.CircuitBiome
import com.example.game.CircuitGenerator
import com.example.game.RaceCommentary
import com.example.game.RaceEngine
import com.example.game.RaceMode
import com.example.game.RampTestEngine
import com.example.game.StandardLap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WattLoopCoreTest {

    @Test
    fun circuitGenerator_producesExact5kmClosedLoop() {
        val track = CircuitGenerator.generate(
            seed = 12345L,
            biome = CircuitBiome.ALPINE_SWITCHBACKS,
            lap = StandardLap.MYSTERY_CHAOS
        )
        assertEquals(5000f, track.totalLengthMeters, 0.01f)
        assertEquals(500, track.samples.size)
        assertTrue(track.props.isNotEmpty())

        val start = track.sampleAtDistance(0f)
        val end = track.sampleAtDistance(5000f)
        assertEquals(start.xMeters, end.xMeters, 0.01f)
        assertEquals(start.yMeters, end.yMeters, 0.01f)
        assertEquals(start.elevationMeters, end.elevationMeters, 0.01f)
    }

    @Test
    fun standardFiveLaps_matchExpectedComicalNamesAndGradeProfiles() {
        val five = StandardLap.standardFive
        assertEquals(5, five.size)

        val pancake = CircuitGenerator.generate(StandardLap.PANCAKE_ALLEY.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.PANCAKE_ALLEY)
        assertEquals("Pancake Alley", pancake.lap.displayName)
        assertTrue("Pancake Alley should stay flat <1% (was ${pancake.maxGradePercent}%)", pancake.maxGradePercent < 1.0f)

        val granny = CircuitGenerator.generate(StandardLap.GRANNYS_STROLL.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.GRANNYS_STROLL)
        assertEquals("Granny's Sunday Stroll", granny.lap.displayName)
        assertTrue("Granny's Sunday Stroll should be rolling >1% and <4% (was ${granny.maxGradePercent}%)", granny.maxGradePercent in 1.2f..3.95f)

        val quad = CircuitGenerator.generate(StandardLap.QUAD_BUSTER.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.QUAD_BUSTER)
        assertEquals("Quad-Buster Quartet", quad.lap.displayName)
        assertTrue("Quad-Buster max grade should be between 5% and 10% (was ${quad.maxGradePercent}%)", quad.maxGradePercent in 5.0f..10.0f)
        // Verify 4 distinct uphill segments peaking above 5%
        var climbPeaks = 0
        var inClimb = false
        for (s in quad.samples) {
            if (!inClimb && s.gradePercent >= 5.0f) {
                climbPeaks++
                inClimb = true
            } else if (inClimb && s.gradePercent < 2.0f) {
                inClimb = false
            }
        }
        assertEquals("Quad-Buster should contain 4 sharp climbs", 4, climbPeaks)

        val oxygen = CircuitGenerator.generate(StandardLap.OXYGEN_DEBT.canonicalSeed, CircuitBiome.ALPINE_SWITCHBACKS, StandardLap.OXYGEN_DEBT)
        assertEquals("The Oxygen Debt Express", oxygen.lap.displayName)
        assertTrue("Alpine climb should gain >110m elevation (was ${oxygen.maxElevationMeters - oxygen.minElevationMeters}m)", (oxygen.maxElevationMeters - oxygen.minElevationMeters) > 110f)

        val seasick = CircuitGenerator.generate(StandardLap.SEASICK_ROLLERCOASTER.canonicalSeed, CircuitBiome.COASTAL_BOARDWALK, StandardLap.SEASICK_ROLLERCOASTER)
        assertEquals("The Seasick Rollercoaster", seasick.lap.displayName)
        assertTrue("Seasick waves should peak around 5% (was ${seasick.maxGradePercent}%)", seasick.maxGradePercent in 4.3f..5.6f)
    }

    @Test
    fun raceCommentary_generatesSarcasticQuipsForSoloTimeTrialAndGroup() {
        val circuit = CircuitGenerator.generate(StandardLap.QUAD_BUSTER.canonicalSeed, CircuitBiome.ALPINE_SWITCHBACKS, StandardLap.QUAD_BUSTER)
        val snap = RaceEngine.createInitialRace(circuit, RaceMode.CIRCUIT_5KM, RiderProfile(nickname = "Chris", ftpWatts = 240))
            .copy(isFinished = true, avgPlayerWatts = 255, avgPlayerCadence = 88)
        val soloComment = RaceCommentary.generate(snap, playerFtpWatts = 240, isOnlineGroupRace = false)
        assertTrue(soloComment.headline.isNotBlank())
        assertTrue(soloComment.quip.isNotBlank())

        val ttCircuit = CircuitGenerator.generate(StandardLap.PANCAKE_ALLEY.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.PANCAKE_ALLEY)
        val ttSnap = RaceEngine.createInitialRace(ttCircuit, RaceMode.TIME_TRIAL_20KM, RiderProfile(ftpWatts = 250))
            .copy(isFinished = true, avgPlayerWatts = 275)
        val ttComment = RaceCommentary.generate(ttSnap, playerFtpWatts = 250, isOnlineGroupRace = false)
        assertTrue(ttComment.headline.isNotBlank())
        assertTrue(ttComment.quip.isNotBlank())
    }

    @Test
    fun raceEngine_createsOnlineGroupRaceForUpTo5Players() {
        val circuit = CircuitGenerator.generate(StandardLap.SEASICK_ROLLERCOASTER.canonicalSeed, CircuitBiome.COASTAL_BOARDWALK, StandardLap.SEASICK_ROLLERCOASTER)
        val roomPlayers = mapOf(
            "uid_1" to RaceRoomPlayer(nickname = "Alice", shortTag = "ALI", ftpWatts = 240),
            "uid_2" to RaceRoomPlayer(nickname = "Bob", shortTag = "BOB", ftpWatts = 220, distanceMeters = 120.0, speedMps = 9.5)
        )
        val snap = RaceEngine.createOnlineRace(
            circuit = circuit,
            raceMode = RaceMode.CIRCUIT_5KM,
            roomPlayers = roomPlayers,
            localUid = "uid_1",
            playerProfile = RiderProfile(nickname = "Alice", ftpWatts = 240)
        )
        assertTrue(snap.isOnlineGroupRace)
        assertEquals(2, snap.riders.size)
        assertEquals("Alice", snap.player.name)
        assertEquals("uid_2", snap.riders.first { it.isRemoteHuman }.remoteUid)
    }

    @Test
    fun ftmsProtocol_encodesGradeTargetPowerAndDecodesIndoorBikeData() {
        val packet = FtmsProtocol.buildSimulationParametersPacket(gradePercent = 6.50f)
        assertEquals(7, packet.size)
        assertEquals(0x11.toByte(), packet[0])
        assertEquals(0x8A.toByte(), packet[3])
        assertEquals(0x02.toByte(), packet[4])

        val ergPacket = FtmsProtocol.buildTargetPowerPacket(240)
        assertEquals(3, ergPacket.size)
        assertEquals(0x05.toByte(), ergPacket[0])
        assertEquals(0xF0.toByte(), ergPacket[1])
        assertEquals(0x00.toByte(), ergPacket[2])

        val bikeData = byteArrayOf(
            0x44, 0x00,
            0xB2.toByte(), 0x0C,
            0xB4.toByte(), 0x00,
            0xF5.toByte(), 0x00
        )
        val parsed = FtmsProtocol.parseIndoorBikeData(bikeData)!!
        assertEquals(32.5f, parsed.speedKmh!!, 0.05f)
        assertEquals(90, parsed.cadenceRpm)
        assertEquals(245, parsed.powerWatts)
    }

    @Test
    fun raceEngine_tracks6RidersAndAdvancesWithPower() {
        val circuit = CircuitGenerator.generate(seed = 4207L, biome = CircuitBiome.SUNNY_TOYBOX)
        var snapshot = RaceEngine.createInitialRace(circuit).copy(isRunning = true)
        assertEquals(6, snapshot.riders.size)

        var wattsAcc = 0L
        var cadAcc = 0L
        var ticks = 0L
        repeat(120) {
            snapshot = RaceEngine.step(
                snapshot = snapshot,
                dtSeconds = 0.05f,
                playerPowerWatts = 260,
                playerCadenceRpm = 92,
                avgWattsAccumulator = wattsAcc,
                avgCadenceAccumulator = cadAcc,
                sampleTicks = ticks
            )
            wattsAcc += snapshot.player.powerWatts
            cadAcc += snapshot.player.cadenceRpm
            ticks++
        }

        assertTrue("Player should advance along circuit (${snapshot.player.distanceMeters}m)", snapshot.player.distanceMeters > 20f)
        assertTrue("Player speed should be positive (${snapshot.player.speedKmh} km/h)", snapshot.player.speedKmh > 15f)
        assertEquals(6, snapshot.standings.size)
        assertTrue(abs(snapshot.avgPlayerWatts - 260) <= 5)
    }

    @Test
    fun ftmsProtocol_parsesHeartRateUint8AndUint16Packets() {
        val packetUint8 = byteArrayOf(0x06, 148.toByte())
        assertEquals(148, FtmsProtocol.parseHeartRateMeasurement(packetUint8))

        val packetUint16 = byteArrayOf(0x01, 0xB6.toByte(), 0x00)
        assertEquals(182, FtmsProtocol.parseHeartRateMeasurement(packetUint16))
    }

    @Test
    fun rampTestEngine_stepsPowerEvery60SecondsAndComputes75PercentFtp() {
        var state = RampTestEngine.createInitial()
        assertEquals(100, state.targetWatts)

        repeat(300) {
            state = RampTestEngine.tickOneSecond(
                state = state,
                measuredWatts = state.targetWatts,
                measuredCadence = 90,
                measuredHrBpm = 155,
                autoFailOnDrop = true
            )
        }
        assertEquals(200, state.targetWatts)
        assertEquals(180, state.best1MinAvgWatts)

        repeat(60) {
            state = RampTestEngine.tickOneSecond(
                state = state,
                measuredWatts = 200,
                measuredCadence = 88,
                measuredHrBpm = 172,
                autoFailOnDrop = false
            )
        }
        val finished = RampTestEngine.finish(state)
        assertTrue(finished.isFinished)
        assertEquals(200, finished.best1MinAvgWatts)
        assertEquals(150, finished.calculatedFtpWatts)
    }

    @Test
    fun rampTestEngine_togglePause_freezesClockAndResumesCleanly() {
        var state = RampTestEngine.createInitial()
        repeat(65) {
            state = RampTestEngine.tickOneSecond(state, state.targetWatts, 90, 148, autoFailOnDrop = true)
        }
        assertEquals(65, state.elapsedSeconds)
        assertEquals(120, state.targetWatts)

        state = RampTestEngine.togglePause(state)
        assertTrue(state.isPaused)

        // Ticking while paused must not advance elapsed time or target watts
        repeat(30) {
            state = RampTestEngine.tickOneSecond(state, 0, 0, 140, autoFailOnDrop = true)
        }
        assertEquals(65, state.elapsedSeconds)
        assertEquals(120, state.targetWatts)

        // Resuming continues stepping cleanly from exact paused timestamp
        state = RampTestEngine.togglePause(state)
        assertTrue(!state.isPaused)
        state = RampTestEngine.tickOneSecond(state, 120, 90, 150, autoFailOnDrop = true)
        assertEquals(66, state.elapsedSeconds)
    }

    @Test
    fun raceEngine_scalesCpuToFtpAndSupports20kmTimeTrialWithGhost() {
        val circuit = CircuitGenerator.generate(seed = 8888L, biome = CircuitBiome.SUNNY_TOYBOX)
        val profile = RiderProfile(nickname = "Alex", ftpWatts = 300)

        val circuitRace = RaceEngine.createInitialRace(
            circuit = circuit,
            raceMode = RaceMode.CIRCUIT_5KM,
            playerProfile = profile
        )
        assertEquals("Alex", circuitRace.player.name)
        assertEquals(5000f, circuitRace.targetDistanceMeters, 0.01f)
        assertEquals(1, circuitRace.totalLaps)
        val turboMia = circuitRace.riders.first { it.name == "Turbo Mia" }
        assertTrue("CPU FTP (${turboMia.baseFtpWatts}) should scale to 300W player FTP", turboMia.baseFtpWatts > 300f)

        val ttRace = RaceEngine.createInitialRace(
            circuit = circuit,
            raceMode = RaceMode.TIME_TRIAL_20KM,
            playerProfile = profile
        )
        assertEquals(20000f, ttRace.targetDistanceMeters, 0.01f)
        assertEquals(4, ttRace.totalLaps)
        assertEquals(2, ttRace.riders.size)
        val ghost = ttRace.riders.first { it.isGhost }
        assertEquals(300f, ghost.baseFtpWatts, 0.01f)
    }

    @Test
    fun pointsRace_awardsSprintPrimePointsAndDoubleOnLap5() {
        val circuit = CircuitGenerator.generate(StandardLap.PANCAKE_ALLEY.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.PANCAKE_ALLEY)
        val initial = RaceEngine.createInitialRace(
            circuit = circuit,
            raceMode = RaceMode.POINTS_RACE_5LAPS,
            playerProfile = RiderProfile(ftpWatts = 250)
        ).copy(isRunning = true)

        assertEquals(25000f, initial.targetDistanceMeters, 0.01f)
        assertEquals(5, initial.totalLaps)
        assertTrue(initial.raceMode.isPointsRace)

        // Simulate rider crossing lap 1 line at 5005m
        var snap = initial.copy(
            riders = initial.riders.mapIndexed { idx, r ->
                if (idx == 0) r.copy(distanceMeters = 5005f) else r.copy(distanceMeters = 4900f - idx * 20f)
            }
        )
        snap = RaceEngine.step(snap, 0.1f, 250, 90)
        val leader = snap.riders.first { it.distanceMeters >= 5000f }
        assertEquals("First rider across Lap 1 gets 5 prime points", 5, leader.points)
        assertEquals(1, leader.lastScoredLap)
        assertTrue("Active banner should announce sprint prime", snap.activeBannerText?.contains("PRIME") == true)
    }

    @Test
    fun komChallenge_summitScoringAndColDuWattProfile() {
        val col = CircuitGenerator.generate(StandardLap.COL_DU_WATT.canonicalSeed, CircuitBiome.ALPINE_SWITCHBACKS, StandardLap.COL_DU_WATT)
        assertEquals(3, col.komSummits.size)
        assertEquals(1150f, col.komSummits[0].distanceMeters, 0.01f)
        assertEquals(2650f, col.komSummits[1].distanceMeters, 0.01f)
        assertEquals(4150f, col.komSummits[2].distanceMeters, 0.01f)

        val initial = RaceEngine.createInitialRace(
            circuit = col,
            raceMode = RaceMode.KOM_CHALLENGE,
            playerProfile = RiderProfile(ftpWatts = 250)
        ).copy(isRunning = true)

        assertTrue(initial.raceMode.isKomChallenge)
        // Simulate rider reaching Summit 1 (1150m)
        var snap = initial.copy(
            riders = initial.riders.mapIndexed { idx, r ->
                if (idx == 0) r.copy(distanceMeters = 1155f) else r.copy(distanceMeters = 1000f - idx * 20f)
            }
        )
        snap = RaceEngine.step(snap, 0.1f, 250, 90)
        val summitLeader = snap.riders.first { it.distanceMeters >= 1150f }
        assertEquals("First rider over summit gets 5 KOM points", 5, summitLeader.komPoints)
        assertTrue(summitLeader.scoredSummits.contains(1))
        assertTrue("Active banner should announce KOM summit", snap.activeBannerText?.contains("KOM") == true)
    }

    @Test
    fun ftpHandicap_normalizesEffortRelativeToFtp() {
        val circuit = CircuitGenerator.generate(StandardLap.PANCAKE_ALLEY.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.PANCAKE_ALLEY)

        // 150W rider at 100% effort (150W actual power)
        val snap150 = RaceEngine.createInitialRace(
            circuit = circuit,
            raceMode = RaceMode.CIRCUIT_5KM,
            playerProfile = RiderProfile(ftpWatts = 150),
            isHandicapEnabled = true
        ).copy(isRunning = true)
        val stepped150 = RaceEngine.step(snap150, 0.1f, playerPowerWatts = 150, playerCadenceRpm = 90)

        // 300W rider at 100% effort (300W actual power)
        val snap300 = RaceEngine.createInitialRace(
            circuit = circuit,
            raceMode = RaceMode.CIRCUIT_5KM,
            playerProfile = RiderProfile(ftpWatts = 300),
            isHandicapEnabled = true
        ).copy(isRunning = true)
        val stepped300 = RaceEngine.step(snap300, 0.1f, playerPowerWatts = 300, playerCadenceRpm = 90)

        assertEquals("150W rider at 100% FTP should normalize to 220W effective", 220, stepped150.player.effectiveWatts)
        assertEquals("300W rider at 100% FTP should normalize to 220W effective", 220, stepped300.player.effectiveWatts)
    }

    @Test
    fun voiceChat_speakingStateAndRemoteMeshPropagation() {
        val circuit = CircuitGenerator.generate(StandardLap.PANCAKE_ALLEY.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.PANCAKE_ALLEY)
        val initial = RaceEngine.createInitialRace(circuit, RaceMode.CIRCUIT_5KM)
        assertTrue("Voice should be unmuted by default", !initial.isVoiceMuted)
        assertTrue("Voice should not be speaking by default", !initial.isVoiceSpeaking)

        val roomPlayers = mapOf(
            "p1" to RaceRoomPlayer(
                nickname = "Alex",
                shortTag = "ALX",
                ftpWatts = 250,
                isSpeaking = true,
                voiceMuted = false
            ),
            "p2" to RaceRoomPlayer(
                nickname = "Sam",
                shortTag = "SAM",
                ftpWatts = 230,
                isSpeaking = false,
                voiceMuted = true
            )
        )

        val onlineRace = RaceEngine.createOnlineRace(
            circuit = circuit,
            raceMode = RaceMode.CIRCUIT_5KM,
            roomPlayers = roomPlayers,
            localUid = "p1",
            playerProfile = RiderProfile(nickname = "Alex", ftpWatts = 250)
        )

        // Local player is p1
        val p1Rider = onlineRace.riders.first { it.isPlayer }
        assertEquals("Alex", p1Rider.name)

        // Remote player is p2
        val merged = RaceEngine.mergeRemotePlayers(
            onlineRace,
            mapOf(
                "p2" to RaceRoomPlayer(
                    nickname = "Sam",
                    shortTag = "SAM",
                    ftpWatts = 230,
                    distanceMeters = 50.0,
                    speedMps = 10.0,
                    isSpeaking = true,
                    voiceMuted = false
                )
            ),
            localUid = "p1"
        )

        val remoteRider = merged.riders.first { !it.isPlayer }
        assertTrue("Remote rider speaking state should be true after mesh update", remoteRider.isSpeaking)
    }

    @Test
    fun raceSoundtrackEngine_initializesWithEnabledAudioAndToggles() {
        val engine = com.example.audio.RaceSoundtrackEngine(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        assertTrue("Audio should be enabled by default", engine.isAudioEnabled.value)
        engine.toggleAudio()
        assertTrue("Audio should be disabled after toggle", !engine.isAudioEnabled.value)
        engine.toggleAudio()
        assertTrue("Audio should be re-enabled after toggle", engine.isAudioEnabled.value)
        // Verify pause, resume, stop don't throw even when AudioTrack is uninitialized
        engine.pause()
        engine.resume()
        engine.stop()
    }

    @Test
    fun raceRoom_schemaAndModeResolution_compliesWithFirestoreRules() {
        val player = RaceRoomPlayer(
            nickname = "Champion",
            shortTag = "CHMP",
            ftpWatts = 280,
            distanceMeters = 1500.0,
            speedMps = 11.2,
            powerWatts = 310,
            cadenceRpm = 92,
            finished = false,
            finishTimeMs = 0L,
            ready = true,
            isSpeaking = true,
            voiceMuted = false
        )
        val map = player.toMap()
        val expectedKeys = setOf(
            "nickname", "shortTag", "jerseyColor", "ftpWatts", "distanceMeters",
            "speedMps", "powerWatts", "cadenceRpm", "finished", "finishTimeMs", "ready"
        )
        assertEquals("toMap() must produce exactly the 11 whitelisted Firestore keys", expectedKeys, map.keys)
        assertTrue("distanceMeters must be <= 25000", (map["distanceMeters"] as Double) <= 25000.0)

        // Verify Points Race encoding in lapId resolves correctly
        val pointsRoom = com.example.firebase.CloudRaceRoom(
            lapId = "POINTS_PANCAKE_ALLEY",
            raceMode = "CIRCUIT_5KM"
        )
        assertEquals(StandardLap.PANCAKE_ALLEY, pointsRoom.resolveLap())
        assertEquals(RaceMode.POINTS_RACE_5LAPS, pointsRoom.resolveRaceMode())

        // Verify KOM Challenge resolution
        val komRoom = com.example.firebase.CloudRaceRoom(
            lapId = StandardLap.COL_DU_WATT.name,
            raceMode = "CIRCUIT_5KM"
        )
        assertEquals(StandardLap.COL_DU_WATT, komRoom.resolveLap())
        assertEquals(RaceMode.KOM_CHALLENGE, komRoom.resolveRaceMode())

        // Verify Standard Circuit resolution
        val circuitRoom = com.example.firebase.CloudRaceRoom(
            lapId = StandardLap.GRANNYS_STROLL.name,
            raceMode = "CIRCUIT_5KM"
        )
        assertEquals(StandardLap.GRANNYS_STROLL, circuitRoom.resolveLap())
        assertEquals(RaceMode.CIRCUIT_5KM, circuitRoom.resolveRaceMode())
    }

    @Test
    fun riderProfile_uniqueIdNumberAndPlaceholderNicknameDetection() {
        val id1 = RiderProfile.uniqueIdNumberFor("OCRub08fuPT8fddbOc17lkxDBKp1")
        val id1Again = RiderProfile.uniqueIdNumberFor("OCRub08fuPT8fddbOc17lkxDBKp1")
        val id2 = RiderProfile.uniqueIdNumberFor("DifferentFirebaseUserUid999")

        assertEquals("Same UID must always produce the same deterministic ID number", id1, id1Again)
        assertTrue("ID number must be 6 digits (100000..999999)", id1 in 100_000..999_999)
        assertTrue("Distinct UIDs should produce distinct ID numbers", id1 != id2)
        assertEquals("#$id1", RiderProfile.formatRiderId("OCRub08fuPT8fddbOc17lkxDBKp1"))

        assertTrue(RiderProfile.isDefaultPlaceholderNickname(""))
        assertTrue(RiderProfile.isDefaultPlaceholderNickname("Rider 1"))
        assertTrue(RiderProfile.isDefaultPlaceholderNickname("player 1"))
        assertTrue(!RiderProfile.isDefaultPlaceholderNickname("TurboKev"))
    }

    @Test
    fun steeringSensorMath_and_timeTrialFtpAndRoastCommentary() {
        // Deadzone & symmetry checks
        assertEquals(0f, com.example.sensor.SteeringSensorManager.computeNormalizedSteer(0f), 0.001f)
        assertEquals(0f, com.example.sensor.SteeringSensorManager.computeNormalizedSteer(2.0f), 0.001f)
        assertEquals(1f, com.example.sensor.SteeringSensorManager.computeNormalizedSteer(20.0f), 0.001f)
        assertEquals(-1f, com.example.sensor.SteeringSensorManager.computeNormalizedSteer(-20.0f), 0.001f)
        assertEquals(-10f, com.example.sensor.SteeringSensorManager.wrapAngleDeg(350f), 0.001f)

        // 20 km TT FTP estimation
        assertEquals(0, RaceCommentary.estimateFtpFrom20KmTimeTrial(40, 30 * 60_000L))
        assertEquals(238, RaceCommentary.estimateFtpFrom20KmTimeTrial(250, 22 * 60_000L))
        assertEquals(243, RaceCommentary.estimateFtpFrom20KmTimeTrial(250, 32 * 60_000L))
        assertEquals(250, RaceCommentary.estimateFtpFrom20KmTimeTrial(250, 42 * 60_000L))

        // 20 km TT live roast & manual steering lane movement
        val circuit = CircuitGenerator.generate(StandardLap.PANCAKE_ALLEY.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.PANCAKE_ALLEY)
        assertTrue("Circuit should include lane boost pads", circuit.boostPads.size >= 4)
        var snap = RaceEngine.createInitialRace(
            circuit = circuit,
            raceMode = RaceMode.TIME_TRIAL_20KM,
            isSteeringEnabled = true
        ).copy(isRunning = true)

        val initialLane = snap.player.lateralOffsetMeters
        repeat(30) {
            snap = RaceEngine.step(
                snapshot = snap,
                dtSeconds = 0.05f,
                playerPowerWatts = 240,
                playerCadenceRpm = 90,
                playerSteerNormalized = 1.0f
            )
        }
        val steeredLane = snap.player.lateralOffsetMeters
        assertTrue("Player should steer right across the road", steeredLane > initialLane + 1.5f)

        // Straighten handlebars back to center: rider MUST hold the current lane (not snap back to 0)
        repeat(20) {
            snap = RaceEngine.step(
                snapshot = snap,
                dtSeconds = 0.05f,
                playerPowerWatts = 240,
                playerCadenceRpm = 90,
                playerSteerNormalized = 0.0f
            )
        }
        assertEquals("Centering handlebars must hold the current lane", steeredLane, snap.player.lateralOffsetMeters, 0.01f)

        val roast = RaceCommentary.generateTimeTrialLiveRoast(snap, playerFtpWatts = 220, roastIndex = 0)
        assertTrue("Roast commentary should not be blank", roast.isNotBlank())
    }

    @Test
    fun tcxWorkoutBuilder_generatesValidStravaTcxWithWattsAndHr() {
        val startMs = 1_760_000_000_000L
        val trackpoints = listOf(
            com.example.strava.WorkoutTrackpoint(startMs, 0f, 12.0f, 9.5f, 240, 88, 142),
            com.example.strava.WorkoutTrackpoint(startMs + 1000L, 9.5f, 12.4f, 10.2f, 265, 92, 148)
        )
        val xml = com.example.strava.TcxWorkoutBuilder.buildTcxXml(
            workoutName = "WattLoop: Pancake Alley (5 KM)",
            startTimeMillis = startMs,
            durationMs = 60_000L,
            totalDistanceMeters = 5000f,
            avgWatts = 252,
            trackpoints = trackpoints
        )
        assertTrue("TCX should declare TrainingCenterDatabase", xml.contains("<TrainingCenterDatabase"))
        assertTrue("TCX should include Activity Sport=\"Biking\"", xml.contains("""<Activity Sport="Biking">"""))
        assertTrue("TCX should include Watts extension", xml.contains("<ns3:Watts>265</ns3:Watts>"))
        assertTrue("TCX should include HeartRateBpm", xml.contains("<HeartRateBpm><Value>148</Value></HeartRateBpm>"))
        assertTrue("TCX should include Cadence", xml.contains("<Cadence>92</Cadence>"))
    }

    @Test
    fun appUpdateChecker_comparesSemverTagsAccurately() {
        assertTrue(com.example.update.AppUpdateChecker.isNewerVersion("1.6", "v1.7"))
        assertTrue(com.example.update.AppUpdateChecker.isNewerVersion("1.9", "v1.10"))
        assertTrue(com.example.update.AppUpdateChecker.isNewerVersion("1.9.9", "v2.0"))
        assertTrue(!com.example.update.AppUpdateChecker.isNewerVersion("1.6", "v1.6"))
        assertTrue(!com.example.update.AppUpdateChecker.isNewerVersion("1.7", "v1.6"))
        assertTrue(!com.example.update.AppUpdateChecker.isNewerVersion("1.6", ""))
    }

    @Test
    fun pointsRace_zone2RecoveryAnd1KmSprintPacing_andKomEnergyBank() {
        // 1. Points Race: 25 km total, bots ride Zone 2 recovery (<85% FTP) during first 4 km, then surge in final 1 km
        val flat = CircuitGenerator.generate(StandardLap.PANCAKE_ALLEY.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.PANCAKE_ALLEY)
        var ptsSnap = RaceEngine.createInitialRace(
            circuit = flat,
            raceMode = RaceMode.POINTS_RACE_5LAPS,
            playerProfile = RiderProfile(nickname = "Kev", ftpWatts = 250)
        ).copy(isRunning = true)
        assertEquals(25_000f, ptsSnap.targetDistanceMeters, 1f)

        // Step inside the first 4 km (Zone 2 recovery)
        repeat(10) {
            ptsSnap = RaceEngine.step(ptsSnap, dtSeconds = 0.05f, playerPowerWatts = 170, playerCadenceRpm = 85)
        }
        val avgBotZ2Watts = ptsSnap.riders.filter { !it.isPlayer }.map { it.powerWatts }.average()
        assertTrue("Bots should ride Zone 2 recovery pace between sprints (was $avgBotZ2Watts W)", avgBotZ2Watts < 210.0)

        // Place riders into the final 1 km sprint zone (4100 m) and verify bots surge + 1 km sprint banner fires
        ptsSnap = ptsSnap.copy(
            riders = ptsSnap.riders.map { it.copy(distanceMeters = 4100f, speedMps = 10f) }
        )
        ptsSnap = RaceEngine.step(ptsSnap, dtSeconds = 0.05f, playerPowerWatts = 320, playerCadenceRpm = 98)
        val avgBotSprintWatts = ptsSnap.riders.filter { !it.isPlayer }.map { it.powerWatts }.average()
        assertTrue("Bots should surge in final 1 km sprint zone (was $avgBotSprintWatts W)", avgBotSprintWatts > avgBotZ2Watts + 40.0)
        assertTrue("1 km sprint zone banner should trigger", ptsSnap.activeBannerText?.contains("SPRINT") == true)

        // 2. KOM Challenge: bots have energyBank and ease off on descent if far ahead
        val komCircuit = CircuitGenerator.generate(StandardLap.COL_DU_WATT.canonicalSeed, CircuitBiome.ALPINE_SWITCHBACKS, StandardLap.COL_DU_WATT)
        var komSnap = RaceEngine.createInitialRace(
            circuit = komCircuit,
            raceMode = RaceMode.KOM_CHALLENGE,
            playerProfile = RiderProfile(nickname = "Kev", ftpWatts = 240)
        ).copy(isRunning = true)
        // Simulate a runaway bot 90m ahead of player on a flat/descent section
        val runawayBot = komSnap.riders.first { !it.isPlayer }
        komSnap = komSnap.copy(
            riders = komSnap.riders.map { r ->
                if (r.id == runawayBot.id) r.copy(distanceMeters = 1400f) else if (r.isPlayer) r.copy(distanceMeters = 1310f) else r
            }
        )
        komSnap = RaceEngine.step(komSnap, dtSeconds = 0.05f, playerPowerWatts = 240, playerCadenceRpm = 88)
        val afterRunaway = komSnap.riders.first { it.id == runawayBot.id }
        assertTrue("Runaway KOM bot energyBank should remain in valid 0..1 range", afterRunaway.energyBank in 0f..1f)
    }

    @Test
    fun freeRide_loopsIndefinitelyUntilManualFinish() {
        val flat = CircuitGenerator.generate(StandardLap.PANCAKE_ALLEY.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.PANCAKE_ALLEY)
        var snap = RaceEngine.createInitialRace(
            circuit = flat,
            raceMode = RaceMode.FREE_RIDE,
            playerProfile = RiderProfile(nickname = "Kev", ftpWatts = 240)
        ).copy(isRunning = true)

        assertEquals(2, snap.riders.size)
        assertTrue(snap.raceMode.isFreeRide)

        // Move past 5 km (Lap 2) and ensure it does not auto-finish
        snap = snap.copy(riders = snap.riders.map { it.copy(distanceMeters = 6200f, speedMps = 9f) }, elapsedMs = 600_000L)
        snap = RaceEngine.step(snap, dtSeconds = 0.05f, playerPowerWatts = 190, playerCadenceRpm = 88)
        assertTrue("Free Ride must stay running past 5 km", !snap.isFinished)
        assertEquals(2, snap.currentLap)

        // Manual End Ride finishes cleanly
        val finished = RaceEngine.finishFreeRide(snap)
        assertTrue(finished.isFinished)
        assertTrue(finished.player.finished)
        assertTrue((finished.player.finishTimeMs ?: 0L) >= 600_000L)
    }

    @Test
    fun trainingEngine_ergRampBiasSkipAndCompletion() {
        val workout = com.example.training.StructuredWorkout(
            title = "Test ERG",
            category = "Test",
            description = "Unit test workout",
            blocks = listOf(
                com.example.training.WorkoutBlock(label = "Ramp", durationSec = 4, startPercentFtp = 50, endPercentFtp = 100),
                com.example.training.WorkoutBlock(label = "Work", durationSec = 2, startPercentFtp = 100, endPercentFtp = 100)
            )
        )
        var session = com.example.training.TrainingEngine.createSession(workout, ftpWatts = 200)
        assertEquals(100, session.targetWatts) // 50% of 200W

        // Tick 2 seconds into 4s ramp -> ~75% FTP = 150W
        session = com.example.training.TrainingEngine.tickOneSecond(session, 145, 88, 130)
        session = com.example.training.TrainingEngine.tickOneSecond(session, 150, 88, 135)
        assertEquals(150, session.targetWatts)
        assertTrue(session.distanceMeters > 0f)

        // Apply +10% bias -> 165W
        session = com.example.training.TrainingEngine.adjustBias(session, 10)
        assertEquals(110, session.ergBiasPercent)
        assertEquals(165, session.targetWatts)

        // Skip to block 2 (100% * 110% = 220W)
        session = com.example.training.TrainingEngine.skipBlock(session)
        assertEquals(1, session.currentBlockIndex)
        assertEquals(220, session.targetWatts)

        // Tick remaining 2 seconds -> completes cleanly
        session = com.example.training.TrainingEngine.tickOneSecond(session, 220, 92, 160)
        session = com.example.training.TrainingEngine.tickOneSecond(session, 220, 92, 164)
        assertTrue(session.isFinished)
        assertEquals(164, session.maxHrBpm)
    }

    @Test
    fun aiWorkoutFallback_parsesPromptIntoStructuredBlocks() {
        val built = com.example.training.AiWorkoutGenerator.buildDeterministicFallback("45 min VO2 Max 5x3 min climbs")
        assertEquals("VO2 Max", built.category)
        assertTrue("Should include warmup, 5 work + 4 rest, and cooldown (>=11 blocks)", built.blocks.size >= 11)
        assertTrue(built.blocks.any { it.type == com.example.training.BlockType.WARMUP })
        assertTrue(built.blocks.any { it.type == com.example.training.BlockType.INTERVAL_WORK && it.startPercentFtp >= 110 })
        assertTrue(built.blocks.any { it.type == com.example.training.BlockType.COOLDOWN })
    }

    @Test
    fun virtualDrivetrain_compact5034_deduplicatesAndExcludesCrossChaining() {
        val gears = com.example.game.VirtualDrivetrain.GEARS
        assertTrue("Should have 14-18 clean sequential gears (was ${gears.size})", gears.size in 14..18)
        // Cross-chained combinations must be excluded
        assertTrue(gears.none { it.chainringTeeth == 34 && it.cogTeeth <= 12 })
        assertTrue(gears.none { it.chainringTeeth == 50 && it.cogTeeth >= 30 })
        // Strictly ascending ratios with >= 4.5% spacing
        for (i in 1 until gears.size) {
            val prev = gears[i - 1].ratio
            val curr = gears[i].ratio
            assertTrue("Gear ${i + 1} must be strictly harder than gear $i", curr > prev * 1.04f)
        }
        assertEquals(0f, com.example.game.VirtualDrivetrain.ftmsGradeOffsetPercent(com.example.game.VirtualDrivetrain.DEFAULT_GEAR_INDEX), 0.01f)
        assertTrue(com.example.game.VirtualDrivetrain.ftmsGradeOffsetPercent(0) < 0f)
        assertTrue(com.example.game.VirtualDrivetrain.ftmsGradeOffsetPercent(gears.lastIndex) > 0f)
    }

    @Test
    fun bleShifterDecode_andPbGhost_andSoundtrackThemes() {
        // Zwift Click opcode 0x37: plus pressed (0x00) / minus released (0x01) -> +1
        assertEquals(+1, com.example.ble.BleTrainerManager.decodeShifterDelta(byteArrayOf(0x37, 0x08, 0x00, 0x10, 0x01)))
        // Minus pressed (0x00) / plus released (0x01) -> -1
        assertEquals(-1, com.example.ble.BleTrainerManager.decodeShifterDelta(byteArrayOf(0x37, 0x08, 0x01, 0x10, 0x00)))
        // Generic HID Up/Down
        assertEquals(+1, com.example.ble.BleTrainerManager.decodeShifterDelta(byteArrayOf(0x01)))
        assertEquals(-1, com.example.ble.BleTrainerManager.decodeShifterDelta(byteArrayOf(0x02)))

        // Personal Best Ghost spawns and paces toward target PB time
        val flat = CircuitGenerator.generate(StandardLap.PANCAKE_ALLEY.canonicalSeed, CircuitBiome.SUNNY_TOYBOX, StandardLap.PANCAKE_ALLEY)
        var pbSnap = RaceEngine.createInitialRace(
            circuit = flat,
            raceMode = RaceMode.CIRCUIT_5KM,
            playerProfile = RiderProfile(nickname = "Kev", ftpWatts = 240),
            personalBestTimeMs = 450_000L,
            personalBestAvgWatts = 250
        ).copy(isRunning = true)
        val ghostBefore = pbSnap.riders.firstOrNull { it.shortCode == "PR" }
        assertTrue("PB Ghost should spawn when personalBestTimeMs is provided", ghostBefore != null)
        pbSnap = RaceEngine.step(pbSnap, dtSeconds = 0.05f, playerPowerWatts = 240, playerCadenceRpm = 88)
        val ghostAfter = pbSnap.riders.first { it.shortCode == "PR" }
        assertTrue("PB Ghost should advance smoothly", ghostAfter.distanceMeters > 0f)

        // Soundtrack themes cycle + sprint tempo + crowd cheer/jeer/shift FX don't throw
        val audio = com.example.audio.RaceSoundtrackEngine(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        val initialTheme = audio.selectedTheme.value
        val nextTheme = audio.cycleTheme()
        assertTrue(nextTheme != initialTheme)
        audio.setSprintTempo(true)
        assertTrue(audio.isSprintTempo())
        audio.setSprintTempo(false)
        assertTrue(!audio.isSprintTempo())
        audio.triggerCrowdCheer()
        audio.triggerCrowdJeer()
        audio.triggerShiftClick()
    }

    @Test
    fun aiWorkoutFallback_40_20_generatesTrueMicroSprintSplitNotTempoBlocks() {
        val sprint4020 = com.example.training.AiWorkoutGenerator.buildDeterministicFallback(
            "30 min 40/20 sprint intervals"
        )
        assertEquals("Anaerobic", sprint4020.category)
        val workBlocks = sprint4020.blocks.filter { it.type == com.example.training.BlockType.INTERVAL_WORK }
        val floatBlocks = sprint4020.blocks.filter { it.label == "Float" }
        assertTrue("Should generate >= 12 micro-sprint 40s blocks (was ${workBlocks.size})", workBlocks.size >= 12)
        assertTrue("Every work block must be 40s, NOT 7.5 min (450s)", workBlocks.all { it.durationSec == 40 })
        assertTrue("Every float block must be 20s", floatBlocks.isNotEmpty() && floatBlocks.all { it.durationSec == 20 })
        assertTrue("Should include Mid-Set Recovery between sets", sprint4020.blocks.any { it.label == "Mid-Set Recovery" })
    }

    @Test
    fun crankCadenceTracker_prioritizes90RpmCrankSensorOver65RpmTrainerEstimate() {
        val tracker = com.example.ble.BleTrainerManager.CrankCadenceTracker()
        val t0 = 10_000L
        // Initial sample seeds revolutions
        tracker.onCrankSample("AUX_CSC", crankRevs = 100, crankTime1024 = 1000, nowMs = t0)
        // 3 crank revolutions over 2.0 seconds (2048 ticks @ 1/1024s) = 90 RPM
        val computed = tracker.onCrankSample("AUX_CSC", crankRevs = 103, crankTime1024 = 3048, nowMs = t0 + 2000L)
        assertEquals(90, computed)

        // Even when primary CPS sends conflicting numbers or FTMS trainer estimates 65 RPM, Aux Crank wins!
        tracker.onCrankSample("PRIMARY_CPS", crankRevs = 10, crankTime1024 = 500, nowMs = t0 + 2100L)
        tracker.onCrankSample("PRIMARY_CPS", crankRevs = 12, crankTime1024 = 2300, nowMs = t0 + 2200L)

        val (resolvedRpm, source) = tracker.resolvePreferredCadence(
            nowMs = t0 + 2300L,
            trainerFtmsCadenceRpm = 65,
            fallbackCurrentRpm = 65
        )
        assertEquals("Dedicated 90 RPM crank sensor must override 65 RPM trainer FTMS estimate", 90, resolvedRpm)
        assertEquals("Aux Crank", source)
    }

    @Test
    fun ftmsControlPoint_andManualResistance_andGearNumbering_andElevationAndAvgSpeed() {
        // 1. FTMS Control Point indication parsing & target resistance packet
        val cpSuccess = FtmsProtocol.parseControlPointResponse(byteArrayOf(0x80.toByte(), 0x05, 0x01))!!
        assertTrue(cpSuccess.isSuccess)
        assertEquals(0x05, cpSuccess.requestOpcode)

        val cpDenied = FtmsProtocol.parseControlPointResponse(byteArrayOf(0x80.toByte(), 0x05, 0x05))!!
        assertTrue(cpDenied.isControlNotPermitted)

        val resistPacket = FtmsProtocol.buildTargetResistancePacket(8.0f)
        assertEquals(0x04.toByte(), resistPacket[0])
        assertEquals(80.toByte(), resistPacket[1])

        // 2. Virtual gears use clean 1..N numbering (1 = easiest)
        assertEquals("1", com.example.game.VirtualDrivetrain.gearAt(0).label)

        // 3. RaceEngine accumulates Elevation Climbed and Average Speed on hilly courses
        val hilly = CircuitGenerator.generate(
            StandardLap.OXYGEN_DEBT.canonicalSeed,
            CircuitBiome.ALPINE_SWITCHBACKS,
            StandardLap.OXYGEN_DEBT
        )
        // Verify rich roadside scenery (waving spectators, barriers, team cars, hay bales, bike wheels)
        assertTrue("Circuit should have >350 world/roadside props (was ${hilly.props.size})", hilly.props.size > 350)
        assertTrue(hilly.props.any { it.type == com.example.game.TerrainPropType.SPECTATOR_FAN })
        assertTrue(hilly.props.any { it.type == com.example.game.TerrainPropType.CROWD_BARRIER })
        assertTrue(hilly.props.any { it.type == com.example.game.TerrainPropType.TEAM_CAR })

        var snap = RaceEngine.createInitialRace(hilly, RaceMode.CIRCUIT_5KM).copy(isRunning = true)
        // Oxygen Debt climb starts at 450m; 1500 steps (75s @ 300W) rides ~720m well into the Alpine climb
        repeat(1500) {
            snap = RaceEngine.step(snap, dtSeconds = 0.05f, playerPowerWatts = 300, playerCadenceRpm = 90)
        }
        assertTrue("Average speed should be tracked (>10 km/h, was ${snap.avgPlayerSpeedKmh})", snap.avgPlayerSpeedKmh > 10f)
        assertTrue("Elevation climbed should accumulate (>5m, was ${snap.playerElevationGainMeters})", snap.playerElevationGainMeters > 5f)

        // 4. TrainingEngine tracks avgSpeedKmh & manual resistance adjustments
        var tState = com.example.training.TrainingEngine.createSession(
            com.example.training.WorkoutPresets.ALL.first(),
            ftpWatts = 220
        )
        tState = com.example.training.TrainingEngine.tickOneSecond(tState, 220, 90, 145)
        assertTrue(tState.avgSpeedKmh > 10f)
        tState = com.example.training.TrainingEngine.adjustManualResistance(tState, 2f)
        assertEquals(8.0f, tState.manualResistanceLevel, 0.01f)
    }

    @Test
    fun bleSteeringBlock_parsesAngles_challengeResponse_andScanCandidates() {
        // 1. Float32 little-endian steering angle parsing (+18.5° and -12.25°)
        fun floatLe(v: Float): ByteArray {
            val bits = v.toRawBits()
            return byteArrayOf(
                (bits and 0xFF).toByte(),
                ((bits ushr 8) and 0xFF).toByte(),
                ((bits ushr 16) and 0xFF).toByte(),
                ((bits ushr 24) and 0xFF).toByte()
            )
        }
        assertEquals(18.5f, FtmsProtocol.parseSteeringAngleDegrees(floatLe(18.5f))!!, 0.001f)
        assertEquals(-12.25f, FtmsProtocol.parseSteeringAngleDegrees(floatLe(-12.25f))!!, 0.001f)
        assertEquals(null, FtmsProtocol.parseSteeringAngleDegrees(floatLe(120f))) // out of range
        assertEquals(null, FtmsProtocol.parseSteeringAngleDegrees(byteArrayOf(0x01, 0x02)))

        // 2. Sterzo challenge parsing & response lookup
        val challenge = FtmsProtocol.parseSteeringChallengeCode(byteArrayOf(0x03, 0x10, 0x00, 0x02))
        assertEquals(2, challenge)
        val fakeTable = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0xAA.toByte(), 0xBB.toByte())
        val resp = FtmsProtocol.buildSteeringChallengeResponsePacket(challenge!!, fakeTable)!!
        assertEquals(listOf(0x03.toByte(), 0x11.toByte(), 0xAA.toByte(), 0xBB.toByte()), resp.toList())

        // 3. Scan candidate detection matches JetBlack Smart Turn Block & Sterzo without misclassifying FTMS trainers
        assertTrue(com.example.ble.BleTrainerManager.isSteeringBlockCandidate(true, "", false, false, false))
        assertTrue(com.example.ble.BleTrainerManager.isSteeringBlockCandidate(false, "JetBlack Smart Turn", false, false, false))
        assertTrue(com.example.ble.BleTrainerManager.isSteeringBlockCandidate(false, "STERZO", false, false, false))
        assertTrue(!com.example.ble.BleTrainerManager.isSteeringBlockCandidate(false, "JetBlack Victory", hasFtms = true, hasCsc = false, hasCps = false))
    }
}
