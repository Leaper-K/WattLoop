package com.example.firebase

import android.content.Context
import com.example.R
import com.example.data.RiderProfile
import com.example.game.CircuitBiome
import com.example.game.RaceEngine
import com.example.game.RaceMode
import com.example.game.StandardLap
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class WattLoopCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    // -------------------------------------------------------------------------
    // 1. User Profile (/users/{uid})
    // -------------------------------------------------------------------------

    fun observeUserProfile(userId: String): Flow<CloudUserProfile?> = flow {
        val uid = requireUserId()
        require(userId == uid) { "Cannot observe another user's private profile" }
        val docPath = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    unwrapAndThrowFirestoreError(error, OperationType.GET, docPath, uid)
                }
        )
    }

    suspend fun saveUserProfile(userId: String, profile: RiderProfile): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            require(userId == uid) { "Profile write must target authenticated user" }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(CloudUserProfile.toUpdateMap(profile)).await()
            } else {
                docRef.set(CloudUserProfile.toCreateMap(uid, profile)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // 2. Cloud Race Records (/users/{uid}/race_records/{recordId})
    // -------------------------------------------------------------------------

    fun observeRaceHistory(userId: String): Flow<List<CloudRaceRecord>> = flow {
        val uid = requireUserId()
        require(userId == uid) { "Cannot query another user's race history" }
        val path = "users/$uid/race_records"
        emitAll(
            db.collection("users").document(uid).collection("race_records")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CloudRaceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndThrowFirestoreError(error, OperationType.LIST, path, uid)
                }
        )
    }

    suspend fun saveRaceRecord(userId: String, record: CloudRaceRecord): Result<Unit> {
        var docPath = "users/$userId/race_records"
        return try {
            val uid = requireUserId()
            require(userId == uid) { "Race record write must target authenticated user" }
            val docRef = db.collection("users").document(uid).collection("race_records").document()
            docPath = docRef.path
            docRef.set(record.toCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // 3. Leagues (/leagues/{leagueId}) + Google Sheets CSV Export
    // -------------------------------------------------------------------------

    fun observeMyLeagues(userId: String): Flow<List<CloudLeague>> = flow {
        val uid = requireUserId()
        require(userId == uid) { "League query must match authenticated user" }
        val path = "leagues"
        emitAll(
            db.collection("leagues")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CloudLeague::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    unwrapAndThrowFirestoreError(error, OperationType.LIST, path, uid)
                }
        )
    }

    suspend fun createLeague(
        leagueName: String,
        profile: RiderProfile
    ): Result<String> {
        val cleanName = leagueName.trim().take(40)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("League name must be at least 2 characters."))
        }
        val code = generateShortCode(6)
        val docPath = "leagues/$code"
        return try {
            val uid = requireUserId()
            val entry = LeagueStandingEntry(
                nickname = profile.nickname.trim().ifBlank { "Rider" }.take(20),
                best5kmMs = 0L,
                best20kmMs = 0L,
                bestWatts = 0,
                ftpWatts = profile.ftpWatts.coerceIn(80, 600),
                totalRaces = 0,
                jerseyColor = profile.jerseyColor.name,
                lastLapName = ""
            )
            val payload = mapOf(
                "name" to cleanName,
                "joinCode" to code,
                "ownerId" to uid,
                "memberUids" to listOf(uid),
                "standings" to mapOf(uid to entry.toMap()),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("leagues").document(code).set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinLeague(
        rawCode: String,
        profile: RiderProfile
    ): Result<String> {
        val code = sanitizeCode(rawCode)
        if (code.length !in 4..12) {
            return Result.failure(IllegalArgumentException("Enter a 4–12 character league code."))
        }
        val docPath = "leagues/$code"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("leagues").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("League '$code' not found."))
            }
            val league = snap.toObject(CloudLeague::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Could not read league '$code'."))

            if (uid in league.memberUids) {
                return Result.success(code)
            }
            if (league.memberUids.size >= 20) {
                return Result.failure(IllegalStateException("League '$code' is full (20/20 riders)."))
            }

            val entry = LeagueStandingEntry(
                nickname = profile.nickname.trim().ifBlank { "Rider" }.take(20),
                best5kmMs = 0L,
                best20kmMs = 0L,
                bestWatts = 0,
                ftpWatts = profile.ftpWatts.coerceIn(80, 600),
                totalRaces = 0,
                jerseyColor = profile.jerseyColor.name,
                lastLapName = ""
            )
            val nextMembers = league.memberUids + uid
            docRef.update(
                mapOf(
                    "memberUids" to nextMembers,
                    "standings.$uid" to entry.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteLeague(rawCode: String): Result<Unit> {
        val code = sanitizeCode(rawCode)
        if (code.length !in 4..12) {
            return Result.failure(IllegalArgumentException("Invalid league code."))
        }
        val docPath = "leagues/$code"
        return try {
            requireUserId()
            db.collection("leagues").document(code).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinOrCreateFeaturedLeague(
        rawCode: String,
        leagueName: String,
        profile: RiderProfile
    ): Result<String> {
        val code = sanitizeCode(rawCode)
        if (code.length !in 4..12) {
            return Result.failure(IllegalArgumentException("Invalid league code."))
        }
        val docPath = "leagues/$code"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("leagues").document(code)
            val snap = docRef.get().await()
            if (snap.exists()) {
                return joinLeague(code, profile)
            }
            val cleanName = leagueName.trim().take(40).ifBlank { "Club $code" }
            val entry = LeagueStandingEntry(
                nickname = profile.nickname.trim().ifBlank { "Rider" }.take(20),
                best5kmMs = 0L,
                best20kmMs = 0L,
                bestWatts = 0,
                ftpWatts = profile.ftpWatts.coerceIn(80, 600),
                totalRaces = 0,
                jerseyColor = profile.jerseyColor.name,
                lastLapName = ""
            )
            val payload = mapOf(
                "name" to cleanName,
                "joinCode" to code,
                "ownerId" to uid,
                "memberUids" to listOf(uid),
                "standings" to mapOf(uid to entry.toMap()),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncNicknameToMyLeagues(profile: RiderProfile): Result<Unit> {
        val path = "leagues"
        return try {
            val uid = requireUserId()
            val cleanName = profile.nickname.trim().ifBlank { "Rider" }.take(20)
            val querySnap = db.collection("leagues")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            for (doc in querySnap.documents) {
                val league = doc.toObject(CloudLeague::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: continue
                val prev = league.standings[uid] ?: continue
                val updated = prev.copy(
                    nickname = cleanName,
                    ftpWatts = profile.ftpWatts.coerceIn(80, 600),
                    jerseyColor = profile.jerseyColor.name
                )
                doc.reference.update(
                    mapOf(
                        "standings.$uid" to updated.toMap(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncScoreToMyLeagues(
        profile: RiderProfile,
        raceMode: RaceMode,
        finishTimeMs: Long,
        avgWatts: Int,
        lapName: String
    ): Result<Unit> {
        val path = "leagues"
        return try {
            val uid = requireUserId()
            val querySnap = db.collection("leagues")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()

            val clampedTime = finishTimeMs.coerceIn(1L, 86_400_000L)
            val clampedWatts = avgWatts.coerceIn(0, 2500)

            for (doc in querySnap.documents) {
                val league = doc.toObject(CloudLeague::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: continue
                val prev = league.standings[uid]
                val prev5 = prev?.best5kmMs ?: 0L
                val prev20 = prev?.best20kmMs ?: 0L
                val updatedEntry = LeagueStandingEntry(
                    nickname = profile.nickname.trim().ifBlank { "Rider" }.take(20),
                    best5kmMs = if (raceMode == RaceMode.CIRCUIT_5KM) {
                        if (prev5 == 0L || clampedTime < prev5) clampedTime else prev5
                    } else {
                        prev5
                    },
                    best20kmMs = if (raceMode == RaceMode.TIME_TRIAL_20KM) {
                        if (prev20 == 0L || clampedTime < prev20) clampedTime else prev20
                    } else {
                        prev20
                    },
                    bestWatts = maxOf(prev?.bestWatts ?: 0, clampedWatts),
                    ftpWatts = profile.ftpWatts.coerceIn(80, 600),
                    totalRaces = ((prev?.totalRaces ?: 0) + 1).coerceAtMost(100_000),
                    jerseyColor = profile.jerseyColor.name,
                    lastLapName = lapName.take(50)
                )
                doc.reference.update(
                    mapOf(
                        "standings.$uid" to updatedEntry.toMap(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun buildLeagueCsv(league: CloudLeague): String {
        val sb = StringBuilder()
        sb.appendLine("Rank,Rider ID,Rider,Best 5km,Best 20km,Best Avg Watts,FTP Watts,Races,Last Course")
        val sorted = league.standings.entries.sortedWith(
            compareBy<Map.Entry<String, LeagueStandingEntry>> { if (it.value.best5kmMs > 0L) it.value.best5kmMs else Long.MAX_VALUE }
                .thenByDescending { it.value.bestWatts }
                .thenBy { it.value.nickname.lowercase() }
        )
        sorted.forEachIndexed { idx, (uid, entry) ->
            val riderId = RiderProfile.formatRiderId(uid)
            val t5 = if (entry.best5kmMs > 0L) RaceEngine.formatRaceTime(entry.best5kmMs) else "-"
            val t20 = if (entry.best20kmMs > 0L) RaceEngine.formatRaceTime(entry.best20kmMs) else "-"
            val safeName = "\"${entry.nickname.replace("\"", "\"\"")}\""
            val safeCourse = "\"${entry.lastLapName.replace("\"", "\"\"")}\""
            sb.appendLine("${idx + 1},$riderId,$safeName,$t5,$t20,${entry.bestWatts},${entry.ftpWatts},${entry.totalRaces},$safeCourse")
        }
        return sb.toString()
    }

    // -------------------------------------------------------------------------
    // 4. Online Group Race Rooms (Max 5 Players, /race_rooms/{roomId})
    // -------------------------------------------------------------------------

    fun observeRaceRoom(roomCode: String): Flow<CloudRaceRoom?> = flow {
        val uid = requireUserId()
        val code = sanitizeCode(roomCode)
        val path = "race_rooms/$code"
        emitAll(
            db.collection("race_rooms").document(code)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CloudRaceRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    unwrapAndThrowFirestoreError(error, OperationType.GET, path, uid)
                }
        )
    }

    suspend fun createRaceRoom(
        profile: RiderProfile,
        lap: StandardLap,
        biome: CircuitBiome,
        raceMode: RaceMode,
        seed: Long
    ): Result<String> {
        val code = generateShortCode(6)
        val docPath = "race_rooms/$code"
        return try {
            val uid = requireUserId()
            val player = RaceRoomPlayer.fromProfile(profile, ready = true)
            val wireLapId = when (raceMode) {
                RaceMode.POINTS_RACE_5LAPS -> "POINTS_${lap.name}".take(40)
                RaceMode.KOM_CHALLENGE -> if (lap == StandardLap.COL_DU_WATT) lap.name else "KOM_${lap.name}".take(40)
                else -> lap.name
            }
            val wireRaceMode = when (raceMode) {
                RaceMode.TIME_TRIAL_20KM -> RaceMode.TIME_TRIAL_20KM.name
                else -> RaceMode.CIRCUIT_5KM.name
            }
            val payload = mapOf(
                "roomCode" to code,
                "hostId" to uid,
                "status" to "LOBBY",
                "lapId" to wireLapId,
                "biomeName" to biome.name,
                "raceMode" to wireRaceMode,
                "seed" to seed.coerceAtLeast(0L),
                "maxPlayers" to 5,
                "playerUids" to listOf(uid),
                "players" to mapOf(uid to player.toMap()),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("race_rooms").document(code).set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinRaceRoom(
        rawRoomCode: String,
        profile: RiderProfile
    ): Result<String> {
        val code = sanitizeCode(rawRoomCode)
        if (code.length !in 4..12) {
            return Result.failure(IllegalArgumentException("Enter a 4–12 character room code."))
        }
        val docPath = "race_rooms/$code"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("race_rooms").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Race room '$code' not found."))
            }
            val room = snap.toObject(CloudRaceRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Could not read room '$code'."))

            if (uid in room.playerUids) {
                return Result.success(code)
            }
            if (room.status != "LOBBY") {
                return Result.failure(IllegalStateException("Race room '$code' is already ${room.status.lowercase()}."))
            }
            if (room.playerUids.size >= 5) {
                return Result.failure(IllegalStateException("Race room '$code' is full (5/5 riders max)."))
            }

            val player = RaceRoomPlayer.fromProfile(profile, ready = false)
            docRef.update(
                mapOf(
                    "playerUids" to (room.playerUids + uid),
                    "players.$uid" to player.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateRoomPlayerTelemetry(
        roomCode: String,
        player: RaceRoomPlayer
    ): Result<Unit> {
        val code = sanitizeCode(roomCode)
        val docPath = "race_rooms/$code"
        return try {
            val uid = requireUserId()
            db.collection("race_rooms").document(code)
                .update(
                    mapOf(
                        "players.$uid" to player.toMap(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun startRaceRoom(roomCode: String): Result<Unit> {
        val code = sanitizeCode(roomCode)
        val docPath = "race_rooms/$code"
        return try {
            requireUserId()
            db.collection("race_rooms").document(code)
                .update(
                    mapOf(
                        "status" to "RACING",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun finishRaceRoom(roomCode: String): Result<Unit> {
        val code = sanitizeCode(roomCode)
        val docPath = "race_rooms/$code"
        return try {
            requireUserId()
            db.collection("race_rooms").document(code)
                .update(
                    mapOf(
                        "status" to "FINISHED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun leaveRaceRoom(roomCode: String): Result<Unit> {
        val code = sanitizeCode(roomCode)
        val docPath = "race_rooms/$code"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("race_rooms").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val room = snap.toObject(CloudRaceRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.success(Unit)

            if (room.playerUids.size <= 1 && room.hostId == uid) {
                docRef.delete().await()
            } else if (uid in room.playerUids) {
                docRef.update(
                    mapOf(
                        "playerUids" to FieldValue.arrayRemove(uid),
                        "players.$uid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun unwrapAndThrowFirestoreError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    companion object {
        private val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()

        fun generateShortCode(length: Int = 6): String {
            return buildString(length) {
                repeat(length) {
                    append(CODE_CHARS[Random.nextInt(CODE_CHARS.size)])
                }
            }
        }

        fun sanitizeCode(raw: String): String {
            return raw.trim().uppercase().replace(Regex("[^A-Z0-9_-]"), "")
        }
    }
}
