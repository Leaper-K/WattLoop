package com.example.training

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

private val Context.workoutDataStore: DataStore<Preferences> by preferencesDataStore(name = "wattloop_custom_workouts")

class WorkoutStore(private val context: Context) {
    private val keyWorkoutsJson = stringPreferencesKey("custom_workouts_json")

    val customWorkoutsFlow: Flow<List<StructuredWorkout>> = context.workoutDataStore.data.map { prefs ->
        val raw = prefs[keyWorkoutsJson].orEmpty()
        if (raw.isBlank()) emptyList() else decodeWorkouts(raw)
    }

    suspend fun saveWorkout(workout: StructuredWorkout) {
        val toSave = workout.copy(isCustom = true)
        context.workoutDataStore.edit { prefs ->
            val current = decodeWorkouts(prefs[keyWorkoutsJson].orEmpty()).toMutableList()
            val existingIdx = current.indexOfFirst { it.id == toSave.id }
            if (existingIdx >= 0) {
                current[existingIdx] = toSave
            } else {
                current.add(0, toSave)
            }
            prefs[keyWorkoutsJson] = encodeWorkouts(current)
        }
    }

    suspend fun deleteWorkout(workoutId: String) {
        context.workoutDataStore.edit { prefs ->
            val filtered = decodeWorkouts(prefs[keyWorkoutsJson].orEmpty()).filterNot { it.id == workoutId }
            prefs[keyWorkoutsJson] = encodeWorkouts(filtered)
        }
    }

    companion object {
        fun encodeWorkouts(list: List<StructuredWorkout>): String {
            val arr = JSONArray()
            list.forEach { w ->
                val obj = JSONObject()
                obj.put("id", w.id)
                obj.put("title", w.title)
                obj.put("category", w.category)
                obj.put("description", w.description)
                val blocksArr = JSONArray()
                w.blocks.forEach { b ->
                    val bObj = JSONObject()
                    bObj.put("id", b.id)
                    bObj.put("label", b.label)
                    bObj.put("durationSec", b.durationSec)
                    bObj.put("startPercentFtp", b.startPercentFtp)
                    bObj.put("endPercentFtp", b.endPercentFtp)
                    if (b.targetCadenceRpm != null) bObj.put("targetCadenceRpm", b.targetCadenceRpm)
                    bObj.put("type", b.type.name)
                    blocksArr.put(bObj)
                }
                obj.put("blocks", blocksArr)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeWorkouts(json: String): List<StructuredWorkout> = runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val blocksArr = obj.optJSONArray("blocks") ?: JSONArray()
                    val blocks = buildList {
                        for (j in 0 until blocksArr.length()) {
                            val b = blocksArr.getJSONObject(j)
                            val type = runCatching {
                                BlockType.valueOf(b.optString("type", BlockType.STEADY.name))
                            }.getOrDefault(BlockType.STEADY)
                            val cadence = if (b.has("targetCadenceRpm") && !b.isNull("targetCadenceRpm")) {
                                b.optInt("targetCadenceRpm").takeIf { it in 40..140 }
                            } else null
                            add(
                                WorkoutBlock(
                                    id = b.optString("id").ifBlank { "blk_$j" },
                                    label = b.optString("label", "Block ${j + 1}"),
                                    durationSec = b.optInt("durationSec", 300).coerceIn(10, 7200),
                                    startPercentFtp = b.optInt("startPercentFtp", 70).coerceIn(35, 220),
                                    endPercentFtp = b.optInt("endPercentFtp", b.optInt("startPercentFtp", 70)).coerceIn(35, 220),
                                    targetCadenceRpm = cadence,
                                    type = type
                                )
                            )
                        }
                    }
                    if (blocks.isNotEmpty()) {
                        add(
                            StructuredWorkout(
                                id = obj.optString("id").ifBlank { "custom_$i" },
                                title = obj.optString("title", "Custom Workout"),
                                category = obj.optString("category", "Custom"),
                                description = obj.optString("description", ""),
                                blocks = blocks,
                                isCustom = true
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
