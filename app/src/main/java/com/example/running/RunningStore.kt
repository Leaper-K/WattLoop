package com.example.running

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.runningDataStore: DataStore<Preferences> by preferencesDataStore(name = "wattloop_running")

/** Post-run summary kept in local history. */
data class RunHistoryEntry(
    val id: String,
    val timestampMs: Long,
    val title: String,
    val kind: RunSessionKind,
    val durationSec: Int,
    val distanceM: Float,
    val elevationGainM: Float,
    val avgSpeedKmh: Float,
    val avgGapKmh: Float,
    val avgHrBpm: Int,
    val zoneSeconds: List<Int>,
    val testFtPaceKmh: Float? = null
)

class RunningStore(private val context: Context) {
    private val keyProfile = stringPreferencesKey("runner_profile_json")
    private val keyWorkouts = stringPreferencesKey("custom_run_workouts_json")
    private val keyHistory = stringPreferencesKey("run_history_json")

    val profileFlow: Flow<RunnerProfile> = context.runningDataStore.data.map { prefs ->
        decodeProfile(prefs[keyProfile].orEmpty())
    }

    val customWorkoutsFlow: Flow<List<RunWorkout>> = context.runningDataStore.data.map { prefs ->
        decodeWorkouts(prefs[keyWorkouts].orEmpty())
    }

    val historyFlow: Flow<List<RunHistoryEntry>> = context.runningDataStore.data.map { prefs ->
        decodeHistory(prefs[keyHistory].orEmpty())
    }

    suspend fun saveProfile(profile: RunnerProfile) {
        context.runningDataStore.edit { it[keyProfile] = encodeProfile(profile) }
    }

    suspend fun saveWorkout(workout: RunWorkout) {
        val toSave = workout.copy(isCustom = true)
        context.runningDataStore.edit { prefs ->
            val list = decodeWorkouts(prefs[keyWorkouts].orEmpty()).toMutableList()
            val idx = list.indexOfFirst { it.id == toSave.id }
            if (idx >= 0) list[idx] = toSave else list.add(0, toSave)
            prefs[keyWorkouts] = encodeWorkouts(list)
        }
    }

    suspend fun deleteWorkout(id: String) {
        context.runningDataStore.edit { prefs ->
            prefs[keyWorkouts] = encodeWorkouts(decodeWorkouts(prefs[keyWorkouts].orEmpty()).filterNot { it.id == id })
        }
    }

    suspend fun addHistory(entry: RunHistoryEntry) {
        context.runningDataStore.edit { prefs ->
            val list = listOf(entry) + decodeHistory(prefs[keyHistory].orEmpty()).filterNot { it.id == entry.id }
            prefs[keyHistory] = encodeHistory(list.take(MAX_HISTORY))
        }
    }

    suspend fun clearHistory() {
        context.runningDataStore.edit { it.remove(keyHistory) }
    }

    companion object {
        const val MAX_HISTORY = 60

        fun encodeProfile(p: RunnerProfile): String = JSONObject().apply {
            put("ftPaceKmh", p.ftPaceKmh.toDouble())
            put("ftPaceSource", p.ftPaceSource)
            put("ftPaceUpdatedAtMs", p.ftPaceUpdatedAtMs)
            put("rampMultiplier", p.rampMultiplier.toDouble())
            put("rampBaselineKmh", p.rampBaselineKmh.toDouble())
            put("thresholdTestStartKmh", p.thresholdTestStartKmh.toDouble())
            put("outdoorBaselineEnabled", p.outdoorBaselineEnabled)
            put("gapEffortLockDefault", p.gapEffortLockDefault)
            put("maxSpeedKmh", p.maxSpeedKmh.toDouble())
            put("cueSoundEnabled", p.cueSoundEnabled)
            put("cueVibrationEnabled", p.cueVibrationEnabled)
            put("forceSimulator", p.forceSimulator)
        }.toString()

        fun decodeProfile(json: String): RunnerProfile {
            if (json.isBlank()) return RunnerProfile()
            return runCatching {
                val o = JSONObject(json)
                val d = RunnerProfile()
                RunnerProfile(
                    ftPaceKmh = o.optDouble("ftPaceKmh", d.ftPaceKmh.toDouble()).toFloat().coerceIn(4f, 30f),
                    ftPaceSource = o.optString("ftPaceSource", d.ftPaceSource),
                    ftPaceUpdatedAtMs = o.optLong("ftPaceUpdatedAtMs", 0L),
                    rampMultiplier = o.optDouble("rampMultiplier", d.rampMultiplier.toDouble()).toFloat().coerceIn(0.5f, 1.0f),
                    rampBaselineKmh = o.optDouble("rampBaselineKmh", d.rampBaselineKmh.toDouble()).toFloat().coerceIn(4f, 16f),
                    thresholdTestStartKmh = o.optDouble("thresholdTestStartKmh", d.thresholdTestStartKmh.toDouble()).toFloat().coerceIn(5f, 16f),
                    outdoorBaselineEnabled = o.optBoolean("outdoorBaselineEnabled", d.outdoorBaselineEnabled),
                    gapEffortLockDefault = o.optBoolean("gapEffortLockDefault", d.gapEffortLockDefault),
                    maxSpeedKmh = o.optDouble("maxSpeedKmh", d.maxSpeedKmh.toDouble()).toFloat().coerceIn(4f, Xv9Limits.MAX_SPEED_KMH),
                    cueSoundEnabled = o.optBoolean("cueSoundEnabled", true),
                    cueVibrationEnabled = o.optBoolean("cueVibrationEnabled", true),
                    forceSimulator = o.optBoolean("forceSimulator", false)
                )
            }.getOrDefault(RunnerProfile())
        }

        fun encodeWorkouts(list: List<RunWorkout>): String {
            val arr = JSONArray()
            list.forEach { w ->
                val blocks = JSONArray()
                w.blocks.forEach { b ->
                    blocks.put(JSONObject().apply {
                        put("id", b.id)
                        put("label", b.label)
                        put("durationSec", b.durationSec)
                        put("distanceMeters", b.distanceMeters)
                        put("startPct", b.startPct)
                        put("endPct", b.endPct)
                        put("inclineLevel", b.inclineLevel)
                        put("endInclineLevel", b.endInclineLevel)
                        put("type", b.type.name)
                    })
                }
                arr.put(JSONObject().apply {
                    put("id", w.id)
                    put("title", w.title)
                    put("category", w.category)
                    put("description", w.description)
                    put("blocks", blocks)
                })
            }
            return arr.toString()
        }

        fun decodeWorkouts(json: String): List<RunWorkout> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val bArr = o.optJSONArray("blocks") ?: JSONArray()
                        val blocks = buildList {
                            for (j in 0 until bArr.length()) {
                                val b = bArr.getJSONObject(j)
                                val start = b.optInt("startPct", 80).coerceIn(40, 140)
                                val incline = b.optInt("inclineLevel", 0).coerceIn(0, Xv9Limits.MAX_INCLINE_LEVEL)
                                add(
                                    RunBlock(
                                        id = b.optString("id").ifBlank { "rb_$j" },
                                        label = b.optString("label", "Block ${j + 1}"),
                                        durationSec = b.optInt("durationSec", 300).coerceIn(0, 4 * 3600),
                                        distanceMeters = b.optInt("distanceMeters", 0).coerceIn(0, 50_000),
                                        startPct = start,
                                        endPct = b.optInt("endPct", start).coerceIn(40, 140),
                                        inclineLevel = incline,
                                        endInclineLevel = b.optInt("endInclineLevel", incline).coerceIn(0, Xv9Limits.MAX_INCLINE_LEVEL),
                                        type = runCatching { RunBlockType.valueOf(b.optString("type")) }.getOrDefault(RunBlockType.STEADY)
                                    )
                                )
                            }
                        }.filter { it.durationSec >= 10 || it.distanceMeters >= 50 }
                        if (blocks.isNotEmpty()) {
                            add(
                                RunWorkout(
                                    id = o.optString("id").ifBlank { "custom_run_$i" },
                                    title = o.optString("title", "Custom Run"),
                                    category = o.optString("category", "Custom"),
                                    description = o.optString("description", ""),
                                    blocks = blocks,
                                    isCustom = true
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun encodeHistory(list: List<RunHistoryEntry>): String {
            val arr = JSONArray()
            list.forEach { h ->
                arr.put(JSONObject().apply {
                    put("id", h.id)
                    put("timestampMs", h.timestampMs)
                    put("title", h.title)
                    put("kind", h.kind.name)
                    put("durationSec", h.durationSec)
                    put("distanceM", h.distanceM.toDouble())
                    put("elevationGainM", h.elevationGainM.toDouble())
                    put("avgSpeedKmh", h.avgSpeedKmh.toDouble())
                    put("avgGapKmh", h.avgGapKmh.toDouble())
                    put("avgHrBpm", h.avgHrBpm)
                    put("zoneSeconds", JSONArray(h.zoneSeconds))
                    h.testFtPaceKmh?.let { put("testFtPaceKmh", it.toDouble()) }
                })
            }
            return arr.toString()
        }

        fun decodeHistory(json: String): List<RunHistoryEntry> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val zArr = o.optJSONArray("zoneSeconds") ?: JSONArray()
                        val zones = List(PaceZone.entries.size) { idx -> if (idx < zArr.length()) zArr.optInt(idx) else 0 }
                        add(
                            RunHistoryEntry(
                                id = o.optString("id", "run_$i"),
                                timestampMs = o.optLong("timestampMs"),
                                title = o.optString("title", "Run"),
                                kind = runCatching { RunSessionKind.valueOf(o.optString("kind")) }.getOrDefault(RunSessionKind.WORKOUT),
                                durationSec = o.optInt("durationSec"),
                                distanceM = o.optDouble("distanceM", 0.0).toFloat(),
                                elevationGainM = o.optDouble("elevationGainM", 0.0).toFloat(),
                                avgSpeedKmh = o.optDouble("avgSpeedKmh", 0.0).toFloat(),
                                avgGapKmh = o.optDouble("avgGapKmh", 0.0).toFloat(),
                                avgHrBpm = o.optInt("avgHrBpm"),
                                zoneSeconds = zones,
                                testFtPaceKmh = if (o.has("testFtPaceKmh")) o.optDouble("testFtPaceKmh").toFloat() else null
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
