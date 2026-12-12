package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.data.AvatarJerseyColor
import com.example.data.RiderProfile
import com.example.firebase.RaceRoomPlayer
import com.example.ui.theme.BubblegumViolet
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.SunGold
import com.example.ui.theme.Tangerine
import com.example.ui.theme.VoltLime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class RaceMode(
    val displayName: String,
    val shortLabel: String,
    val targetDistanceMeters: Float,
    val totalLaps: Int,
    val isPointsRace: Boolean = false,
    val isKomChallenge: Boolean = false,
    val isFreeRide: Boolean = false
) {
    CIRCUIT_5KM("5 km Scratch Race", "5 KM", 5000f, 1),
    POINTS_RACE_5LAPS("5 Lap Points Race", "POINTS", 25000f, 5, isPointsRace = true),
    KOM_CHALLENGE("KOM Mountain Challenge", "KOM", 5000f, 1, isKomChallenge = true),
    TIME_TRIAL_20KM("20 km Time Trial", "20 KM TT", 20000f, 4),
    FREE_RIDE("Free Ride (Open Loop)", "FREE RIDE", 999_000f, 999, isFreeRide = true)
}

data class RiderState(
    val id: Int,
    val remoteUid: String = "",
    val name: String,
    val shortCode: String,
    val isPlayer: Boolean,
    val isGhost: Boolean = false,
    val isRemoteHuman: Boolean = false,
    val jerseyColor: Color,
    val helmetColor: Color,
    val distanceMeters: Float = 0f,
    val speedMps: Float = 0f,
    val cadenceRpm: Int = 0,
    val powerWatts: Int = 0,
    val effectiveWatts: Int = 0,
    val lateralOffsetMeters: Float = 0f,
    val targetLateralOffset: Float = 0f,
    val leanAngleDeg: Float = 0f,
    val crankPhaseRad: Float = 0f,
    val isDrafting: Boolean = false,
    val finished: Boolean = false,
    val finishTimeMs: Long? = null,
    val points: Int = 0,
    val komPoints: Int = 0,
    val lastScoredLap: Int = 0,
    val scoredSummits: Set<Int> = emptySet(),
    val isSpeaking: Boolean = false,
    // CPU personality parameters
    val baseFtpWatts: Float = 220f,
    val climbBias: Float = 1.0f,
    val sprintBias: Float = 1.0f,
    val phaseSeed: Float = 0f,
    val energyBank: Float = 1.0f,
    val pbTargetSpeedMps: Float = 0f
) {
    val speedKmh: Float get() = speedMps * 3.6f
}

data class RaceStanding(
    val rank: Int,
    val rider: RiderState,
    val gapMetersToLeader: Float,
    val gapSecondsToLeader: Float
)

data class RaceSnapshot(
    val circuit: CircuitTrack,
    val raceMode: RaceMode = RaceMode.CIRCUIT_5KM,
    val targetDistanceMeters: Float = raceMode.targetDistanceMeters,
    val totalLaps: Int = raceMode.totalLaps,
    val isOnlineGroupRace: Boolean = false,
    val isHandicapEnabled: Boolean = false,
    val isChaseCam: Boolean = true,
    val isSteeringEnabled: Boolean = false,
    val playerSteerNormalized: Float = 0f,
    val playerBoostRemainingSec: Float = 0f,
    val virtualGearIndex: Int = VirtualDrivetrain.DEFAULT_GEAR_INDEX,
    val trainerGearLabel: String? = null,
    val isVoiceMuted: Boolean = false,
    val isVoiceSpeaking: Boolean = false,
    val activeBannerText: String? = null,
    val bannerExpiresMs: Long = 0L,
    val lapSprintPlacements: Map<Int, List<Int>> = emptyMap(),
    val summitPlacements: Map<Int, List<Int>> = emptyMap(),
    val announcedSprintZoneLaps: Set<Int> = emptySet(),
    val riders: List<RiderState>,
    val standings: List<RaceStanding>,
    val elapsedMs: Long = 0L,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isFinished: Boolean = false,
    val playerGradePercent: Float = 0f,
    val playerElevationMeters: Float = 0f,
    val playerElevationGainMeters: Float = 0f,
    val avgPlayerWatts: Int = 0,
    val avgPlayerCadence: Int = 0,
    val avgPlayerSpeedKmh: Float = 0f,
    val maxPlayerSpeedKmh: Float = 0f,
    val playerHeartRateBpm: Int = 0,
    val avgPlayerHeartRateBpm: Int = 0,
    val maxPlayerHeartRateBpm: Int = 0
) {
    val player: RiderState
        get() = riders.first { it.isPlayer }

    val playerRank: Int
        get() = standings.firstOrNull { it.rider.isPlayer }?.rank ?: 1

    val currentLap: Int
        get() = ((player.distanceMeters / circuit.totalLengthMeters).toInt() + 1).coerceIn(1, totalLaps)
}

object RaceEngine {
    private const val GRAVITY = 9.80665f
    private const val RIDER_BIKE_MASS_KG = 78f
    private const val CRR = 0.0042f
    private const val CDA_BASE = 0.31f
    private const val AIR_DENSITY = 1.225f
    private const val DRIVETRAIN_EFF = 0.96f

    fun createInitialRace(
        circuit: CircuitTrack,
        raceMode: RaceMode = RaceMode.CIRCUIT_5KM,
        playerProfile: RiderProfile = RiderProfile(),
        isHandicapEnabled: Boolean = false,
        isChaseCam: Boolean = true,
        isSteeringEnabled: Boolean = false,
        personalBestTimeMs: Long? = null,
        personalBestAvgWatts: Int? = null
    ): RaceSnapshot {
        val playerFtp = playerProfile.ftpWatts.coerceIn(80, 550).toFloat()

        val playerRider = RiderState(
            id = 0,
            name = playerProfile.nickname.ifBlank { "You" },
            shortCode = playerProfile.shortTag,
            isPlayer = true,
            jerseyColor = playerProfile.jerseyColor.jersey,
            helmetColor = playerProfile.jerseyColor.helmet,
            distanceMeters = 0f,
            lateralOffsetMeters = -1.8f,
            targetLateralOffset = -1.8f,
            baseFtpWatts = playerFtp
        )

        val riders = if (raceMode == RaceMode.TIME_TRIAL_20KM) {
            listOf(
                playerRider,
                RiderState(
                    id = 1,
                    name = "FTP Ghost (${playerFtp.toInt()}W)",
                    shortCode = "FTP",
                    isPlayer = false,
                    isGhost = true,
                    jerseyColor = SkyCyan,
                    helmetColor = Color.White,
                    distanceMeters = 0f,
                    lateralOffsetMeters = 1.8f,
                    targetLateralOffset = 1.8f,
                    baseFtpWatts = playerFtp,
                    climbBias = 1.02f,
                    sprintBias = 1.0f,
                    phaseSeed = 0f
                )
            )
        } else if (raceMode.isFreeRide) {
            val z2Watts = (playerFtp * 0.68f).coerceIn(75f, 320f)
            listOf(
                playerRider,
                RiderState(
                    id = 1,
                    name = "Z2 Pace Bot (${z2Watts.toInt()}W)",
                    shortCode = "PAC",
                    isPlayer = false,
                    isGhost = true,
                    jerseyColor = MintSprint,
                    helmetColor = Color.White,
                    distanceMeters = 4f,
                    lateralOffsetMeters = 1.8f,
                    targetLateralOffset = 1.8f,
                    baseFtpWatts = z2Watts,
                    climbBias = 1.0f,
                    sprintBias = 1.0f,
                    phaseSeed = 0f
                )
            )
        } else {
            listOf(
                playerRider,
                RiderState(
                    id = 1,
                    name = "Turbo Mia",
                    shortCode = "MIA",
                    isPlayer = false,
                    jerseyColor = CoralClimb,
                    helmetColor = Color.White,
                    distanceMeters = 6f,
                    lateralOffsetMeters = 1.8f,
                    targetLateralOffset = 1.8f,
                    baseFtpWatts = (playerFtp * 1.07f).coerceIn(90f, 520f),
                    climbBias = 0.95f,
                    sprintBias = 1.15f,
                    phaseSeed = 0.4f
                ),
                RiderState(
                    id = 2,
                    name = "Climber Leo",
                    shortCode = "LEO",
                    isPlayer = false,
                    jerseyColor = CobaltBlue,
                    helmetColor = Color(0xFFFFC933),
                    distanceMeters = 4f,
                    lateralOffsetMeters = -3.4f,
                    targetLateralOffset = -3.4f,
                    baseFtpWatts = (playerFtp * 1.03f).coerceIn(90f, 520f),
                    climbBias = 1.22f,
                    sprintBias = 0.96f,
                    phaseSeed = 1.3f
                ),
                RiderState(
                    id = 3,
                    name = "Drafting Zoe",
                    shortCode = "ZOE",
                    isPlayer = false,
                    jerseyColor = Tangerine,
                    helmetColor = Color.White,
                    distanceMeters = 3f,
                    lateralOffsetMeters = 3.4f,
                    targetLateralOffset = 3.4f,
                    baseFtpWatts = (playerFtp * 0.98f).coerceIn(85f, 500f),
                    climbBias = 1.04f,
                    sprintBias = 1.03f,
                    phaseSeed = 2.1f
                ),
                RiderState(
                    id = 4,
                    name = "Aero Max",
                    shortCode = "MAX",
                    isPlayer = false,
                    jerseyColor = MintSprint,
                    helmetColor = Color(0xFF141821),
                    distanceMeters = 2f,
                    lateralOffsetMeters = 0f,
                    targetLateralOffset = 0f,
                    baseFtpWatts = (playerFtp * 0.94f).coerceIn(85f, 500f),
                    climbBias = 0.92f,
                    sprintBias = 1.11f,
                    phaseSeed = 3.5f
                ),
                RiderState(
                    id = 5,
                    name = "Pocket Kai",
                    shortCode = "KAI",
                    isPlayer = false,
                    jerseyColor = BubblegumViolet,
                    helmetColor = VoltLime,
                    distanceMeters = 1f,
                    lateralOffsetMeters = -1.6f,
                    targetLateralOffset = 1.5f,
                    baseFtpWatts = (playerFtp * 0.90f).coerceIn(80f, 480f),
                    climbBias = 1.08f,
                    sprintBias = 1.07f,
                    phaseSeed = 4.9f
                )
            )
        }

        val finalRiders = if (personalBestTimeMs != null && personalBestTimeMs > 1000L && !raceMode.isFreeRide) {
            val pbSpeed = (raceMode.targetDistanceMeters / (personalBestTimeMs / 1000f)).coerceIn(4f, 22f)
            riders + RiderState(
                id = 99,
                name = "PB Ghost (${formatRaceTime(personalBestTimeMs)})",
                shortCode = "PR",
                isPlayer = false,
                isGhost = true,
                jerseyColor = SunGold,
                helmetColor = Color.White,
                distanceMeters = 0f,
                lateralOffsetMeters = 2.6f,
                targetLateralOffset = 2.6f,
                baseFtpWatts = (personalBestAvgWatts ?: playerFtp.toInt()).toFloat(),
                pbTargetSpeedMps = pbSpeed
            )
        } else {
            riders
        }

        val startSample = circuit.sampleAtDistance(0f)
        return RaceSnapshot(
            circuit = circuit,
            raceMode = raceMode,
            targetDistanceMeters = raceMode.targetDistanceMeters,
            totalLaps = raceMode.totalLaps,
            isOnlineGroupRace = false,
            isHandicapEnabled = isHandicapEnabled,
            isChaseCam = isChaseCam,
            isSteeringEnabled = isSteeringEnabled,
            riders = finalRiders,
            standings = computeStandings(finalRiders, raceMode),
            isRunning = false,
            playerGradePercent = startSample.gradePercent,
            playerElevationMeters = startSample.elevationMeters
        )
    }

    fun createOnlineRace(
        circuit: CircuitTrack,
        raceMode: RaceMode,
        roomPlayers: Map<String, RaceRoomPlayer>,
        localUid: String,
        playerProfile: RiderProfile = RiderProfile(),
        isHandicapEnabled: Boolean = false,
        isChaseCam: Boolean = true,
        isSteeringEnabled: Boolean = false
    ): RaceSnapshot {
        val laneOffsets = listOf(-3.2f, -1.6f, 0f, 1.6f, 3.2f)
        val sortedEntries = roomPlayers.entries
            .sortedWith(compareByDescending<Map.Entry<String, RaceRoomPlayer>> { it.key == localUid }.thenBy { it.key })
            .take(5)

        val riders = if (sortedEntries.isEmpty()) {
            listOf(
                RiderState(
                    id = 0,
                    remoteUid = localUid,
                    name = playerProfile.nickname.ifBlank { "You" },
                    shortCode = playerProfile.shortTag,
                    isPlayer = true,
                    jerseyColor = playerProfile.jerseyColor.jersey,
                    helmetColor = playerProfile.jerseyColor.helmet,
                    lateralOffsetMeters = -1.6f,
                    targetLateralOffset = -1.6f
                )
            )
        } else {
            sortedEntries.mapIndexed { idx, (uid, rp) ->
                val isLocal = uid == localUid
                val kit = AvatarJerseyColor.entries.firstOrNull { it.name == rp.jerseyColor }
                    ?: AvatarJerseyColor.entries[idx % AvatarJerseyColor.entries.size]
                val lane = laneOffsets[idx % laneOffsets.size]
                RiderState(
                    id = idx,
                    remoteUid = uid,
                    name = if (isLocal) playerProfile.nickname.ifBlank { rp.nickname } else rp.nickname,
                    shortCode = if (isLocal) playerProfile.shortTag else rp.shortTag,
                    isPlayer = isLocal,
                    isRemoteHuman = !isLocal,
                    jerseyColor = if (isLocal) playerProfile.jerseyColor.jersey else kit.jersey,
                    helmetColor = if (isLocal) playerProfile.jerseyColor.helmet else kit.helmet,
                    distanceMeters = rp.distanceMeters.toFloat().coerceAtLeast(0f),
                    speedMps = rp.speedMps.toFloat().coerceAtLeast(0f),
                    cadenceRpm = rp.cadenceRpm,
                    powerWatts = rp.powerWatts,
                    lateralOffsetMeters = lane,
                    targetLateralOffset = lane,
                    finished = rp.finished,
                    finishTimeMs = if (rp.finished && rp.finishTimeMs > 0L) rp.finishTimeMs else null,
                    baseFtpWatts = rp.ftpWatts.toFloat()
                )
            }
        }

        val localStartDist = riders.firstOrNull { it.isPlayer }?.distanceMeters ?: 0f
        val startSample = circuit.sampleAtDistance(localStartDist)
        return RaceSnapshot(
            circuit = circuit,
            raceMode = raceMode,
            targetDistanceMeters = raceMode.targetDistanceMeters,
            totalLaps = raceMode.totalLaps,
            isOnlineGroupRace = true,
            isHandicapEnabled = isHandicapEnabled,
            isChaseCam = isChaseCam,
            isSteeringEnabled = isSteeringEnabled,
            riders = riders,
            standings = computeStandings(riders, raceMode),
            isRunning = false,
            playerGradePercent = startSample.gradePercent,
            playerElevationMeters = startSample.elevationMeters
        )
    }

    fun mergeRemotePlayers(
        snapshot: RaceSnapshot,
        remotePlayers: Map<String, RaceRoomPlayer>,
        localUid: String
    ): RaceSnapshot {
        if (!snapshot.isOnlineGroupRace) return snapshot
        val targetDist = snapshot.targetDistanceMeters
        val updated = snapshot.riders.map { rider ->
            if (rider.isPlayer || rider.remoteUid == localUid) {
                rider
            } else {
                val rp = remotePlayers[rider.remoteUid]
                if (rp == null) {
                    rider
                } else {
                    val serverDist = rp.distanceMeters.toFloat().coerceIn(0f, targetDist)
                    val blendedDist = if (rp.finished) {
                        targetDist
                    } else if (abs(serverDist - rider.distanceMeters) > 18f) {
                        serverDist
                    } else {
                        rider.distanceMeters + (serverDist - rider.distanceMeters) * 0.45f
                    }
                    rider.copy(
                        distanceMeters = blendedDist,
                        speedMps = rp.speedMps.toFloat().coerceIn(0f, 30f),
                        powerWatts = rp.powerWatts.coerceIn(0, 2000),
                        cadenceRpm = rp.cadenceRpm.coerceIn(0, 220),
                        finished = rp.finished,
                        finishTimeMs = if (rp.finished) (rp.finishTimeMs.takeIf { it > 0L } ?: snapshot.elapsedMs) else null,
                        isSpeaking = rp.isSpeaking
                    )
                }
            }
        }
        return snapshot.copy(
            riders = updated,
            standings = computeStandings(updated, snapshot.raceMode)
        )
    }

    fun step(
        snapshot: RaceSnapshot,
        dtSeconds: Float,
        playerPowerWatts: Int,
        playerCadenceRpm: Int,
        telemetrySpeedKmh: Float? = null,
        playerHeartRateBpm: Int = 0,
        avgWattsAccumulator: Long = 0L,
        avgCadenceAccumulator: Long = 0L,
        sampleTicks: Long = 0L,
        avgHrAccumulator: Long = 0L,
        hrSampleTicks: Long = 0L,
        playerSteerNormalized: Float = 0f
    ): RaceSnapshot {
        if (!snapshot.isRunning || snapshot.isPaused || snapshot.isFinished) return snapshot
        val dt = dtSeconds.coerceIn(0.001f, 0.1f)
        val newElapsedMs = snapshot.elapsedMs + (dt * 1000f).toLong()
        val circuit = snapshot.circuit
        val targetDist = snapshot.targetDistanceMeters
        var nextBoostSec = (snapshot.playerBoostRemainingSec - dt).coerceAtLeast(0f)

        var currentBanner = if (snapshot.activeBannerText != null && newElapsedMs < snapshot.bannerExpiresMs) {
            snapshot.activeBannerText
        } else {
            null
        }
        var currentBannerExpires = if (currentBanner != null) snapshot.bannerExpiresMs else 0L

        val mutableLapSprints = snapshot.lapSprintPlacements.mapValues { it.value.toMutableList() }.toMutableMap()
        val mutableSummitPlacements = snapshot.summitPlacements.mapValues { it.value.toMutableList() }.toMutableMap()
        val mutableAnnouncedSprintLaps = snapshot.announcedSprintZoneLaps.toMutableSet()
        val playerBefore = snapshot.player

        val updatedRiders = snapshot.riders.map { rider ->
            if (rider.finished) {
                rider
            } else if (rider.isRemoteHuman) {
                // Smooth dead-reckoning between Firestore 1 Hz remote player telemetry updates
                val trackSample = circuit.sampleAtDistance(rider.distanceMeters)
                val nextSpeedMps = rider.speedMps.coerceIn(0f, 24.5f)
                val nextDist = (rider.distanceMeters + nextSpeedMps * dt).coerceAtMost(targetDist)
                val rawLean = (trackSample.curvature * nextSpeedMps * nextSpeedMps * 2.8f).coerceIn(-28f, 28f)
                val newLean = rider.leanAngleDeg + (rawLean - rider.leanAngleDeg) * (dt * 6f)
                val crankOmega = (rider.cadenceRpm / 60f) * (2f * PI.toFloat())
                val newCrank = (rider.crankPhaseRad + crankOmega * dt) % (2f * PI.toFloat())
                rider.copy(
                    distanceMeters = nextDist,
                    leanAngleDeg = newLean,
                    crankPhaseRad = newCrank
                )
            } else if (rider.isGhost && rider.pbTargetSpeedMps > 0f) {
                // Personal Best Ghost: paces smoothly to your exact PR finish time
                val trackSample = circuit.sampleAtDistance(rider.distanceMeters)
                val gradeMod = (1f - trackSample.gradePercent * 0.015f).coerceIn(0.78f, 1.18f)
                val nextSpeedMps = (rider.pbTargetSpeedMps * gradeMod).coerceIn(3f, 23f)
                val nextDist = rider.distanceMeters + nextSpeedMps * dt
                val didFinish = nextDist >= targetDist
                val clampedDist = if (didFinish) targetDist else nextDist
                val rawLean = (trackSample.curvature * nextSpeedMps * nextSpeedMps * 2.8f).coerceIn(-28f, 28f)
                val newLean = rider.leanAngleDeg + (rawLean - rider.leanAngleDeg) * (dt * 6f)
                val crankOmega = (88f / 60f) * (2f * PI.toFloat())
                val newCrank = (rider.crankPhaseRad + crankOmega * dt) % (2f * PI.toFloat())
                rider.copy(
                    distanceMeters = clampedDist,
                    speedMps = nextSpeedMps,
                    powerWatts = rider.baseFtpWatts.toInt(),
                    effectiveWatts = rider.baseFtpWatts.toInt(),
                    cadenceRpm = 88,
                    leanAngleDeg = newLean,
                    crankPhaseRad = newCrank,
                    finished = didFinish,
                    finishTimeMs = if (didFinish) newElapsedMs else null
                )
            } else {
                val trackSample = circuit.sampleAtDistance(rider.distanceMeters)
                val drafting = !rider.isGhost && isRiderDrafting(rider, snapshot.riders)

                val targetWatts: Int
                val targetCadence: Int
                var nextEnergyBank = rider.energyBank

                if (rider.isPlayer) {
                    targetWatts = playerPowerWatts.coerceIn(0, 1500)
                    targetCadence = if (playerCadenceRpm > 0) {
                        playerCadenceRpm.coerceIn(0, 180)
                    } else if (targetWatts > 20) {
                        (55 + (targetWatts / 8)).coerceIn(55, 115)
                    } else {
                        0
                    }
                } else if (rider.isGhost) {
                    // Steady FTP Ghost Pacer (no surges, steady threshold pacing)
                    targetWatts = rider.baseFtpWatts.toInt().coerceIn(80, 600)
                    targetCadence = 90
                } else {
                    val timeSec = newElapsedMs / 1000f
                    val surgeWave = sin(timeSec * 0.28f + rider.phaseSeed) * 0.09f +
                        cos(timeSec * 0.13f + rider.phaseSeed * 1.7f) * 0.07f
                    val gapAheadOfPlayer = rider.distanceMeters - playerBefore.distanceMeters
                    val draftSave = if (drafting) 0.93f else 1.0f

                    if (snapshot.raceMode.isPointsRace) {
                        // 25 km Points Race (5 x 5 km laps):
                        // First 4 km = Zone 2 recovery & peloton regroup; Final 1 km = full-gas Sprint!
                        val lapLen = circuit.totalLengthMeters
                        val lapDist = rider.distanceMeters % lapLen
                        val inSprintZone = lapDist >= (lapLen - 1000f)

                        if (!inSprintZone) {
                            // Zone 2 recovery pace (~68% FTP) with elastic peloton regrouping around player
                            val z2Base = playerBefore.baseFtpWatts * 0.68f
                            val regroupFactor = when {
                                gapAheadOfPlayer > 14f -> (1f - (gapAheadOfPlayer - 14f) / 65f).coerceIn(0.45f, 0.90f)
                                gapAheadOfPlayer < -18f -> (1f + (-gapAheadOfPlayer - 18f) / 70f).coerceIn(1.06f, 1.38f)
                                else -> 1.0f + surgeWave * 0.25f
                            }
                            targetWatts = (z2Base * regroupFactor * draftSave).toInt().coerceIn(65, 360)
                            nextEnergyBank = (rider.energyBank + dt * 0.065f).coerceIn(0f, 1f)
                        } else {
                            // Final 1 km sprint battle! Energy bank rewards pacing & prevents infinite attacks
                            val energyFactor = if (rider.energyBank < 0.30f) {
                                0.84f + rider.energyBank * 0.5f
                            } else {
                                1.12f
                            }
                            val finalLapBonus = if (rider.distanceMeters > targetDist - 1000f) 1.06f else 1.0f
                            targetWatts = (rider.baseFtpWatts * (1.04f + surgeWave) * rider.sprintBias * energyFactor * finalLapBonus * draftSave)
                                .toInt()
                                .coerceIn(95, 720)
                            if (targetWatts > rider.baseFtpWatts * 1.02f) {
                                nextEnergyBank = (rider.energyBank - dt * 0.028f).coerceIn(0f, 1f)
                            }
                        }
                    } else if (snapshot.raceMode.isKomChallenge) {
                        // KOM Mountain Challenge: Bot Energy Bank + Post-Peak Elastic Band Regroup
                        val onClimb = trackSample.gradePercent >= 2.0f
                        val energyFactor = if (rider.energyBank < 0.32f) {
                            0.78f + rider.energyBank * 0.65f
                        } else {
                            1.0f
                        }
                        val elasticFactor = if (!onClimb && trackSample.gradePercent < 1.5f) {
                            // Descent / valley elastic band so pack regroups after each peak
                            when {
                                gapAheadOfPlayer > 25f -> (1f - (gapAheadOfPlayer - 25f) / 115f).coerceIn(0.55f, 0.92f)
                                gapAheadOfPlayer < -32f -> (1f + (-gapAheadOfPlayer - 32f) / 140f).coerceIn(1.05f, 1.26f)
                                else -> 0.92f
                            }
                        } else {
                            // Even on climbs, gently rein in runaway leaders if >120m clear
                            if (gapAheadOfPlayer > 120f) 0.88f else 1.0f
                        }
                        val gradeFactor = if (onClimb) rider.climbBias else 0.88f
                        targetWatts = (rider.baseFtpWatts * (1f + surgeWave) * gradeFactor * energyFactor * elasticFactor * draftSave)
                            .toInt()
                            .coerceIn(70, 650)

                        nextEnergyBank = if (onClimb && targetWatts > rider.baseFtpWatts * 1.02f) {
                            (rider.energyBank - dt * 0.026f * (targetWatts / rider.baseFtpWatts)).coerceIn(0f, 1f)
                        } else if (!onClimb) {
                            (rider.energyBank + dt * 0.055f).coerceIn(0f, 1f)
                        } else {
                            rider.energyBank
                        }
                    } else {
                        val gradeFactor = when {
                            trackSample.gradePercent > 2.5f -> rider.climbBias
                            trackSample.gradePercent < -2.0f -> 0.86f
                            else -> rider.sprintBias
                        }
                        val finishKick = if (rider.distanceMeters > targetDist - 550f) 1.12f else 1.0f
                        targetWatts = (rider.baseFtpWatts * (1f + surgeWave) * gradeFactor * finishKick * draftSave)
                            .toInt()
                            .coerceIn(75, 650)
                    }

                    targetCadence = when {
                        trackSample.gradePercent > 4.5f -> (72 + (targetWatts - 160) / 14).coerceIn(64, 92)
                        trackSample.gradePercent < -2.5f -> (92 + (targetWatts - 140) / 18).coerceIn(82, 108)
                        else -> (84 + (targetWatts - 150) / 14).coerceIn(76, 104)
                    }
                }

                // FTP Handicap Equalizer: scale power by relative % of FTP
                val effWatts = if (snapshot.isHandicapEnabled && rider.baseFtpWatts >= 60f) {
                    ((targetWatts.toFloat() / rider.baseFtpWatts) * 220f).toInt().coerceIn(0, 1500)
                } else {
                    targetWatts
                }

                // Physics integration: P_wheel = v * (F_gravity + F_roll + F_aero)
                val v = rider.speedMps.coerceAtLeast(0.5f)
                val gradeSlope = trackSample.gradePercent / 100f
                val fGravity = RIDER_BIKE_MASS_KG * GRAVITY * gradeSlope
                val fRoll = RIDER_BIKE_MASS_KG * GRAVITY * CRR
                val boostAeroFactor = if (rider.isPlayer && nextBoostSec > 0f) 0.65f else 1.0f
                val effectiveCda = (if (drafting) CDA_BASE * 0.72f else CDA_BASE) * boostAeroFactor
                val fAero = 0.5f * AIR_DENSITY * effectiveCda * v * v

                val boostPowerBonus = if (rider.isPlayer && nextBoostSec > 0f) 1.24f else 1.0f
                val apexBonus = if (rider.isPlayer && snapshot.isSteeringEnabled &&
                    trackSample.curvature * rider.lateralOffsetMeters < -0.002f
                ) 1.03f else 1.0f
                val pDrive = effWatts * DRIVETRAIN_EFF * boostPowerBonus * apexBonus
                val fDrive = if (effWatts > 5) (pDrive / v).coerceAtMost(460f) else 0f
                val fBrake = if (effWatts <= 5) 14f else 0f

                val netForce = fDrive - fGravity - fRoll - fAero - fBrake
                val accel = netForce / RIDER_BIKE_MASS_KG

                var nextSpeedMps = (rider.speedMps + accel * dt).coerceIn(0f, 24.5f)
                if (rider.isPlayer && telemetrySpeedKmh != null && telemetrySpeedKmh > 1f && targetWatts == 0) {
                    nextSpeedMps = (telemetrySpeedKmh / 3.6f).coerceIn(0f, 24.5f)
                }

                val nextDist = rider.distanceMeters + nextSpeedMps * dt
                val didFinish = !snapshot.raceMode.isFreeRide && nextDist >= targetDist
                val clampedDist = if (didFinish) targetDist else nextDist

                // Points Race intermediate sprint prime checkpoints + 1 km Sprint Zone callout
                var newPoints = rider.points
                var newLastScoredLap = rider.lastScoredLap
                if (snapshot.raceMode.isPointsRace) {
                    if (rider.isPlayer && !didFinish) {
                        val curLap = ((clampedDist / circuit.totalLengthMeters).toInt() + 1).coerceIn(1, snapshot.totalLaps)
                        val lapDist = clampedDist % circuit.totalLengthMeters
                        if (lapDist >= circuit.totalLengthMeters - 1000f && curLap !in mutableAnnouncedSprintLaps) {
                            mutableAnnouncedSprintLaps.add(curLap)
                            currentBanner = if (curLap == snapshot.totalLaps) {
                                "🔥 FINAL 1 KM — DOUBLE POINTS SPRINT! FULL GAS!"
                            } else {
                                "⚡ LAP $curLap SPRINT (1 KM TO GO) — FULL GAS!"
                            }
                            currentBannerExpires = newElapsedMs + 4200L
                        }
                    }
                    val completedLap = (clampedDist / circuit.totalLengthMeters).toInt()
                    if (completedLap > rider.lastScoredLap && completedLap in 1..snapshot.totalLaps) {
                        val placements = mutableLapSprints.getOrPut(completedLap) { mutableListOf() }
                        if (rider.id !in placements) {
                            val place = placements.size + 1
                            placements.add(rider.id)
                            val awarded = if (completedLap == snapshot.totalLaps) {
                                when (place) { 1 -> 10; 2 -> 6; 3 -> 4; 4 -> 2; else -> 0 }
                            } else {
                                when (place) { 1 -> 5; 2 -> 3; 3 -> 2; 4 -> 1; else -> 0 }
                            }
                            newPoints += awarded
                            newLastScoredLap = completedLap
                            if (rider.isPlayer && awarded > 0) {
                                val nextPhase = if (completedLap < snapshot.totalLaps) " • Zone 2 Recovery!" else ""
                                currentBanner = "⚡ LAP $completedLap SPRINT PRIME: P$place (+$awarded PTS!)$nextPhase"
                                currentBannerExpires = newElapsedMs + 4200L
                            } else if (place == 1 && awarded > 0) {
                                currentBanner = "🏁 ${rider.shortCode} WON LAP $completedLap SPRINT PRIME (+$awarded PTS)"
                                currentBannerExpires = newElapsedMs + 3200L
                            }
                        }
                    }
                }

                // KOM Challenge mountain summit checkpoints
                var newKomPoints = rider.komPoints
                val newScoredSummits = rider.scoredSummits.toMutableSet()
                if (snapshot.raceMode.isKomChallenge && circuit.komSummits.isNotEmpty()) {
                    for (summit in circuit.komSummits) {
                        if (clampedDist >= summit.distanceMeters && summit.index !in newScoredSummits) {
                            val placements = mutableSummitPlacements.getOrPut(summit.index) { mutableListOf() }
                            if (rider.id !in placements) {
                                val place = placements.size + 1
                                placements.add(rider.id)
                                val awarded = when (place) { 1 -> 5; 2 -> 3; 3 -> 2; 4 -> 1; else -> 0 }
                                newKomPoints += awarded
                                newScoredSummits.add(summit.index)
                                if (rider.isPlayer && awarded > 0) {
                                    currentBanner = "🏔️ ${summit.name} (${summit.categoryLabel}): P$place (+$awarded KOM PTS!)"
                                    currentBannerExpires = newElapsedMs + 4000L
                                } else if (place == 1 && awarded > 0) {
                                    currentBanner = "👑 ${rider.shortCode} SUMMITED ${summit.name.uppercase()} FIRST (+$awarded KOM PTS)"
                                    currentBannerExpires = newElapsedMs + 3200L
                                }
                            }
                        }
                    }
                }

                val newLateral: Float
                val desiredOffset: Float
                if (rider.isPlayer && snapshot.isSteeringEnabled) {
                    // True bicycle steering: handlebar angle controls lateral rate of travel
                    // scaled by forward speed; centering the bars holds the current lane.
                    val speedFactor = if (nextSpeedMps > 0.3f) {
                        (nextSpeedMps / 8.5f).coerceIn(0.30f, 1.35f)
                    } else {
                        0f
                    }
                    val lateralVelocityMps = playerSteerNormalized * 3.4f * speedFactor
                    newLateral = (rider.lateralOffsetMeters + lateralVelocityMps * dt).coerceIn(-4.2f, 4.2f)
                    desiredOffset = newLateral
                } else {
                    desiredOffset = when {
                        rider.isPlayer -> if (drafting) 0f else -1.4f
                        rider.isGhost -> 1.8f
                        else -> {
                            val laneWave = sin((newElapsedMs / 1000f) * 0.45f + rider.phaseSeed * 2f) * 3.8f
                            laneWave.coerceIn(-4.2f, 4.2f)
                        }
                    }
                    newLateral = rider.lateralOffsetMeters + (desiredOffset - rider.lateralOffsetMeters) * (dt * 2.5f)
                }

                // Check Mario Kart-style lane boost pads when player steers over one
                if (rider.isPlayer && !didFinish && nextBoostSec <= 0.1f && circuit.boostPads.isNotEmpty()) {
                    val wrappedDist = ((clampedDist % circuit.totalLengthMeters) + circuit.totalLengthMeters) % circuit.totalLengthMeters
                    val hitPad = circuit.boostPads.any { pad ->
                        abs(wrappedDist - pad.distanceMeters) <= pad.lengthMeters * 0.55f &&
                            abs(newLateral - pad.lateralOffsetMeters) <= pad.widthMeters * 0.85f
                    }
                    if (hitPad) {
                        nextBoostSec = 3.0f
                        currentBanner = "⚡ BOOST PAD! +24% TURBO SURGE!"
                        currentBannerExpires = newElapsedMs + 2600L
                    }
                }

                val steerLean = if (rider.isPlayer && snapshot.isSteeringEnabled) playerSteerNormalized * 14f else 0f
                val rawLean = (trackSample.curvature * nextSpeedMps * nextSpeedMps * 2.8f + steerLean)
                    .coerceIn(-30f, 30f)
                val newLean = rider.leanAngleDeg + (rawLean - rider.leanAngleDeg) * (dt * 6f)

                val crankOmega = (targetCadence / 60f) * (2f * PI.toFloat())
                val newCrank = (rider.crankPhaseRad + crankOmega * dt) % (2f * PI.toFloat())

                rider.copy(
                    distanceMeters = clampedDist,
                    speedMps = nextSpeedMps,
                    cadenceRpm = targetCadence,
                    powerWatts = targetWatts,
                    effectiveWatts = effWatts,
                    lateralOffsetMeters = newLateral,
                    targetLateralOffset = desiredOffset,
                    leanAngleDeg = newLean,
                    crankPhaseRad = newCrank,
                    isDrafting = drafting,
                    finished = didFinish,
                    finishTimeMs = if (didFinish) newElapsedMs else null,
                    points = newPoints,
                    komPoints = newKomPoints,
                    lastScoredLap = newLastScoredLap,
                    scoredSummits = newScoredSummits,
                    energyBank = nextEnergyBank,
                    isSpeaking = if (rider.isPlayer) snapshot.isVoiceSpeaking else rider.isSpeaking
                )
            }
        }

        val playerAfter = updatedRiders.first { it.isPlayer }
        val playerSample = circuit.sampleAtDistance(playerAfter.distanceMeters)
        val standings = computeStandings(updatedRiders, snapshot.raceMode)
        val raceDone = playerAfter.finished

        val newTickCount = (sampleTicks + 1).coerceAtLeast(1L)
        val avgW = ((avgWattsAccumulator + playerAfter.powerWatts) / newTickCount).toInt()
        val avgC = ((avgCadenceAccumulator + playerAfter.cadenceRpm) / newTickCount).toInt()
        val avgHr = if (playerHeartRateBpm > 0) {
            ((avgHrAccumulator + playerHeartRateBpm) / (hrSampleTicks + 1L)).toInt()
        } else {
            snapshot.avgPlayerHeartRateBpm
        }
        val maxHr = maxOf(snapshot.maxPlayerHeartRateBpm, playerHeartRateBpm)

        val prevElev = if (snapshot.elapsedMs == 0L && snapshot.playerElevationMeters == 0f) {
            circuit.sampleAtDistance(playerBefore.distanceMeters).elevationMeters
        } else {
            snapshot.playerElevationMeters
        }
        val elevDelta = playerSample.elevationMeters - prevElev
        val nextElevGain = if (playerAfter.distanceMeters > playerBefore.distanceMeters && elevDelta > 0f && elevDelta < 8f) {
            snapshot.playerElevationGainMeters + elevDelta
        } else {
            snapshot.playerElevationGainMeters
        }
        val avgSpdKmh = if (newElapsedMs >= 200L) {
            ((playerAfter.distanceMeters / (newElapsedMs / 1000f)) * 3.6f).coerceIn(0f, 90f)
        } else {
            snapshot.avgPlayerSpeedKmh
        }

        return snapshot.copy(
            riders = updatedRiders,
            standings = standings,
            elapsedMs = newElapsedMs,
            isFinished = raceDone,
            isRunning = !raceDone,
            playerGradePercent = playerSample.gradePercent,
            playerElevationMeters = playerSample.elevationMeters,
            playerElevationGainMeters = nextElevGain,
            avgPlayerWatts = avgW,
            avgPlayerCadence = avgC,
            avgPlayerSpeedKmh = avgSpdKmh,
            maxPlayerSpeedKmh = maxOf(snapshot.maxPlayerSpeedKmh, playerAfter.speedKmh),
            playerHeartRateBpm = playerHeartRateBpm,
            avgPlayerHeartRateBpm = avgHr,
            maxPlayerHeartRateBpm = maxHr,
            activeBannerText = currentBanner,
            bannerExpiresMs = currentBannerExpires,
            lapSprintPlacements = mutableLapSprints,
            summitPlacements = mutableSummitPlacements,
            announcedSprintZoneLaps = mutableAnnouncedSprintLaps,
            playerSteerNormalized = if (snapshot.isSteeringEnabled) playerSteerNormalized else 0f,
            playerBoostRemainingSec = nextBoostSec
        )
    }

    private fun isRiderDrafting(rider: RiderState, allRiders: List<RiderState>): Boolean {
        return allRiders.any { other ->
            if (other.id == rider.id || other.isGhost || other.finished) return@any false
            val ahead = other.distanceMeters - rider.distanceMeters
            ahead in 1.2f..12.0f && abs(other.lateralOffsetMeters - rider.lateralOffsetMeters) < 2.8f
        }
    }

    fun computeStandings(riders: List<RiderState>, raceMode: RaceMode = RaceMode.CIRCUIT_5KM): List<RaceStanding> {
        val sorted = when {
            raceMode.isPointsRace -> {
                riders.sortedWith(
                    compareByDescending<RiderState> { it.points }
                        .thenByDescending { it.finished }
                        .thenBy { it.finishTimeMs ?: Long.MAX_VALUE }
                        .thenByDescending { it.distanceMeters }
                )
            }
            raceMode.isKomChallenge -> {
                riders.sortedWith(
                    compareByDescending<RiderState> { it.komPoints }
                        .thenByDescending { it.finished }
                        .thenBy { it.finishTimeMs ?: Long.MAX_VALUE }
                        .thenByDescending { it.distanceMeters }
                )
            }
            else -> {
                riders.sortedWith(
                    compareByDescending<RiderState> { it.finished }
                        .thenBy { it.finishTimeMs ?: Long.MAX_VALUE }
                        .thenByDescending { it.distanceMeters }
                )
            }
        }
        val leader = sorted.first()
        return sorted.mapIndexed { index, rider ->
            val gapM = (leader.distanceMeters - rider.distanceMeters).coerceAtLeast(0f)
            val gapSec = if (leader.finished && rider.finished && leader.finishTimeMs != null && rider.finishTimeMs != null) {
                (rider.finishTimeMs - leader.finishTimeMs) / 1000f
            } else {
                val refSpeed = maxOf(rider.speedMps, 6.5f)
                gapM / refSpeed
            }
            RaceStanding(
                rank = index + 1,
                rider = rider,
                gapMetersToLeader = gapM,
                gapSecondsToLeader = gapSec
            )
        }
    }

    fun finishFreeRide(snapshot: RaceSnapshot): RaceSnapshot {
        val elapsed = snapshot.elapsedMs.coerceAtLeast(1000L)
        val updatedRiders = snapshot.riders.map { r ->
            if (r.isPlayer) r.copy(finished = true, finishTimeMs = elapsed) else r
        }
        val avgSpd = ((snapshot.player.distanceMeters / (elapsed / 1000f)) * 3.6f).coerceIn(0f, 90f)
        return snapshot.copy(
            riders = updatedRiders,
            standings = computeStandings(updatedRiders, snapshot.raceMode),
            isRunning = false,
            isPaused = false,
            isFinished = true,
            avgPlayerSpeedKmh = avgSpd,
            targetDistanceMeters = snapshot.player.distanceMeters.coerceAtLeast(100f)
        )
    }

    fun formatRaceTime(ms: Long): String {
        val totalTenths = (ms / 100L).coerceAtLeast(0L)
        val tenths = totalTenths % 10
        val totalSeconds = totalTenths / 10
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d.%d".format(minutes, seconds, tenths)
    }
}
