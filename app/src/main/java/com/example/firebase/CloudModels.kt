package com.example.firebase

import androidx.annotation.Keep
import com.example.data.AvatarEyewear
import com.example.data.AvatarHairStyle
import com.example.data.AvatarJerseyColor
import com.example.data.AvatarSkinTone
import com.example.data.AvatarVibe
import com.example.data.RiderProfile
import com.example.game.CircuitBiome
import com.example.game.RaceMode
import com.example.game.StandardLap
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    val userId: String = "",
    val nickname: String = "Rider 1",
    val ftpWatts: Int = 200,
    val vibe: String = AvatarVibe.GRIN.name,
    val eyewear: String = AvatarEyewear.AERO_SHADES.name,
    val hairStyle: String = AvatarHairStyle.WINDY_HAIR.name,
    val skinTone: String = AvatarSkinTone.WARM_PEACH.name,
    val jerseyColor: String = AvatarJerseyColor.VOLT.name,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toRiderProfile(): RiderProfile {
        return RiderProfile(
            nickname = nickname.ifBlank { "Rider 1" }.take(20),
            ftpWatts = ftpWatts.coerceIn(80, 600),
            vibe = AvatarVibe.entries.firstOrNull { it.name == vibe } ?: AvatarVibe.GRIN,
            eyewear = AvatarEyewear.entries.firstOrNull { it.name == eyewear } ?: AvatarEyewear.AERO_SHADES,
            hairStyle = AvatarHairStyle.entries.firstOrNull { it.name == hairStyle } ?: AvatarHairStyle.WINDY_HAIR,
            skinTone = AvatarSkinTone.entries.firstOrNull { it.name == skinTone } ?: AvatarSkinTone.WARM_PEACH,
            jerseyColor = AvatarJerseyColor.entries.firstOrNull { it.name == jerseyColor } ?: AvatarJerseyColor.VOLT
        )
    }

    companion object {
        fun toCreateMap(uid: String, profile: RiderProfile): Map<String, Any> {
            val cleanName = profile.nickname.trim().ifBlank { "Rider 1" }.take(20)
            return mapOf(
                "userId" to uid,
                "nickname" to cleanName,
                "ftpWatts" to profile.ftpWatts.coerceIn(80, 600),
                "vibe" to profile.vibe.name,
                "eyewear" to profile.eyewear.name,
                "hairStyle" to profile.hairStyle.name,
                "skinTone" to profile.skinTone.name,
                "jerseyColor" to profile.jerseyColor.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        fun toUpdateMap(profile: RiderProfile): Map<String, Any> {
            val cleanName = profile.nickname.trim().ifBlank { "Rider 1" }.take(20)
            return mapOf(
                "nickname" to cleanName,
                "ftpWatts" to profile.ftpWatts.coerceIn(80, 600),
                "vibe" to profile.vibe.name,
                "eyewear" to profile.eyewear.name,
                "hairStyle" to profile.hairStyle.name,
                "skinTone" to profile.skinTone.name,
                "jerseyColor" to profile.jerseyColor.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudRaceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lapId: String = StandardLap.PANCAKE_ALLEY.name,
    val lapName: String = StandardLap.PANCAKE_ALLEY.displayName,
    val biomeName: String = CircuitBiome.SUNNY_TOYBOX.displayName,
    val raceMode: String = RaceMode.CIRCUIT_5KM.name,
    val distanceKm: Int = 5,
    val seed: Long = 0L,
    val rank: Int = 1,
    val finishTimeMs: Long = 1L,
    val avgWatts: Int = 0,
    val avgCadenceRpm: Int = 0,
    val maxSpeedKmh: Double = 0.0,
    val avgHeartRateBpm: Int = 0,
    val maxHeartRateBpm: Int = 0,
    val sarcasticComment: String = "",
    val usedBleTrainer: Boolean = false,
    val createdAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "lapId" to lapId.take(40).ifBlank { StandardLap.PANCAKE_ALLEY.name },
        "lapName" to lapName.take(50).ifBlank { StandardLap.PANCAKE_ALLEY.displayName },
        "biomeName" to biomeName.take(40).ifBlank { CircuitBiome.SUNNY_TOYBOX.displayName },
        "raceMode" to if (raceMode == RaceMode.TIME_TRIAL_20KM.name) RaceMode.TIME_TRIAL_20KM.name else RaceMode.CIRCUIT_5KM.name,
        "distanceKm" to distanceKm.coerceIn(1, 100),
        "seed" to seed.coerceAtLeast(0L),
        "rank" to rank.coerceIn(1, 10),
        "finishTimeMs" to finishTimeMs.coerceIn(1L, 86_400_000L),
        "avgWatts" to avgWatts.coerceIn(0, 2500),
        "avgCadenceRpm" to avgCadenceRpm.coerceIn(0, 250),
        "maxSpeedKmh" to maxSpeedKmh.coerceIn(0.0, 150.0),
        "avgHeartRateBpm" to avgHeartRateBpm.coerceIn(0, 250),
        "maxHeartRateBpm" to maxHeartRateBpm.coerceIn(0, 250),
        "sarcasticComment" to sarcasticComment.take(280),
        "usedBleTrainer" to usedBleTrainer,
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class LeagueStandingEntry(
    val nickname: String = "Rider",
    val best5kmMs: Long = 0L,
    val best20kmMs: Long = 0L,
    val bestWatts: Int = 0,
    val ftpWatts: Int = 200,
    val totalRaces: Int = 0,
    val jerseyColor: String = AvatarJerseyColor.VOLT.name,
    val lastLapName: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "nickname" to nickname.trim().ifBlank { "Rider" }.take(20),
        "best5kmMs" to best5kmMs.coerceIn(0L, 86_400_000L),
        "best20kmMs" to best20kmMs.coerceIn(0L, 86_400_000L),
        "bestWatts" to bestWatts.coerceIn(0, 2500),
        "ftpWatts" to ftpWatts.coerceIn(80, 600),
        "totalRaces" to totalRaces.coerceIn(0, 100_000),
        "jerseyColor" to jerseyColor.take(24).ifBlank { AvatarJerseyColor.VOLT.name },
        "lastLapName" to lastLapName.take(50)
    )
}

@Keep
@IgnoreExtraProperties
data class CloudLeague(
    @DocumentId val id: String = "",
    val name: String = "",
    val joinCode: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val standings: Map<String, LeagueStandingEntry> = emptyMap(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RaceRoomPlayer(
    val nickname: String = "Rider",
    val shortTag: String = "RDR",
    val jerseyColor: String = AvatarJerseyColor.VOLT.name,
    val ftpWatts: Int = 200,
    val distanceMeters: Double = 0.0,
    val speedMps: Double = 0.0,
    val powerWatts: Int = 0,
    val cadenceRpm: Int = 0,
    val finished: Boolean = false,
    val finishTimeMs: Long = 0L,
    val ready: Boolean = false,
    val isSpeaking: Boolean = false,
    val voiceMuted: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "nickname" to nickname.trim().ifBlank { "Rider" }.take(20),
        "shortTag" to shortTag.trim().ifBlank { "RDR" }.take(6),
        "jerseyColor" to jerseyColor.take(24).ifBlank { AvatarJerseyColor.VOLT.name },
        "ftpWatts" to ftpWatts.coerceIn(80, 600),
        "distanceMeters" to distanceMeters.coerceIn(0.0, 25_000.0),
        "speedMps" to speedMps.coerceIn(0.0, 40.0),
        "powerWatts" to powerWatts.coerceIn(0, 2500),
        "cadenceRpm" to cadenceRpm.coerceIn(0, 250),
        "finished" to finished,
        "finishTimeMs" to finishTimeMs.coerceIn(0L, 86_400_000L),
        "ready" to ready
    )

    companion object {
        fun fromProfile(profile: RiderProfile, ready: Boolean = false): RaceRoomPlayer = RaceRoomPlayer(
            nickname = profile.nickname.trim().ifBlank { "Rider" }.take(20),
            shortTag = profile.shortTag.take(6),
            jerseyColor = profile.jerseyColor.name,
            ftpWatts = profile.ftpWatts.coerceIn(80, 600),
            distanceMeters = 0.0,
            speedMps = 0.0,
            powerWatts = 0,
            cadenceRpm = 0,
            finished = false,
            finishTimeMs = 0L,
            ready = ready
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudRaceRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostId: String = "",
    val status: String = "LOBBY",
    val lapId: String = StandardLap.PANCAKE_ALLEY.name,
    val biomeName: String = CircuitBiome.SUNNY_TOYBOX.name,
    val raceMode: String = RaceMode.CIRCUIT_5KM.name,
    val seed: Long = 10101L,
    val maxPlayers: Int = 5,
    val playerUids: List<String> = emptyList(),
    val players: Map<String, RaceRoomPlayer> = emptyMap(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolveLap(): StandardLap {
        val clean = lapId.removePrefix("POINTS_").removePrefix("KOM_")
        return StandardLap.fromNameOrDefault(clean)
    }

    fun resolveBiome(): CircuitBiome =
        CircuitBiome.entries.firstOrNull { it.name == biomeName } ?: CircuitBiome.SUNNY_TOYBOX

    fun resolveRaceMode(): RaceMode {
        if (lapId.startsWith("POINTS_") || raceMode == RaceMode.POINTS_RACE_5LAPS.name) {
            return RaceMode.POINTS_RACE_5LAPS
        }
        if (lapId.startsWith("KOM_") || resolveLap() == StandardLap.COL_DU_WATT || raceMode == RaceMode.KOM_CHALLENGE.name) {
            return RaceMode.KOM_CHALLENGE
        }
        if (raceMode == RaceMode.TIME_TRIAL_20KM.name) {
            return RaceMode.TIME_TRIAL_20KM
        }
        return RaceMode.CIRCUIT_5KM
    }
}
