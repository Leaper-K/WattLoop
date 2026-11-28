package com.example.training

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.roundToInt

data class AiWorkoutResult(
    val workout: StructuredWorkout,
    val usedAi: Boolean,
    val note: String
)

object AiWorkoutGenerator {

    private const val GEMINI_ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"

    suspend fun generateFromPrompt(
        prompt: String,
        ftpWatts: Int
    ): AiWorkoutResult = withContext(Dispatchers.IO) {
        val cleaned = prompt.trim()
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isNotBlank() && apiKey != "MY_GEMINI_API_KEY") {
            val aiWorkout = runCatching { callGemini(cleaned, ftpWatts, apiKey) }.getOrNull()
            if (aiWorkout != null && aiWorkout.blocks.isNotEmpty()) {
                return@withContext AiWorkoutResult(
                    workout = aiWorkout,
                    usedAi = true,
                    note = "Built with Gemini AI for ${ftpWatts}W FTP"
                )
            }
        }
        val fallback = buildDeterministicFallback(cleaned)
        AiWorkoutResult(
            workout = fallback,
            usedAi = false,
            note = "Built with offline smart parser (review & customize blocks below)"
        )
    }

    private fun callGemini(prompt: String, ftpWatts: Int, apiKey: String): StructuredWorkout? {
        val systemInstruction = """
            You are an expert cycling coach building structured indoor ERG workouts for a cyclist with FTP = ${ftpWatts}W.
            Return ONLY valid JSON matching this exact schema:
            {
              "title": "Short catchy workout name",
              "category": "Endurance | Sweet Spot | Threshold | VO2 Max | Anaerobic | Recovery | Custom",
              "description": "One concise sentence describing the session goal.",
              "blocks": [
                {
                  "label": "Block name",
                  "durationSec": 300,
                  "startPercentFtp": 55,
                  "endPercentFtp": 75,
                  "targetCadenceRpm": 90,
                  "type": "WARMUP | STEADY | INTERVAL_WORK | INTERVAL_REST | COOLDOWN | FREE_SPIN"
                }
              ]
            }
            Rules:
            - Always include a warmup and cooldown unless the user explicitly asks not to.
            - Expand repeated intervals into individual work/rest blocks (max 60 blocks).
            - For micro-intervals like 40/20, 30/30, or 30/15, use exact second durations (e.g. 40s work / 20s float) grouped into 2-3 sets with a 3-4 minute recovery spin between sets.
            - Keep startPercentFtp and endPercentFtp between 40 and 180.
            - Keep durationSec between 10 and 3600.
        """.trimIndent()

        val requestJson = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(
                    JSONObject().put("text", "$systemInstruction\n\nUser request: $prompt")
                ))
            ))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("temperature", 0.4)
            })
        }

        val url = URL("$GEMINI_ENDPOINT?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 18_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }

        conn.outputStream.use { os ->
            os.write(requestJson.toString().toByteArray(Charsets.UTF_8))
        }

        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            return null
        }

        val responseText = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()

        val root = JSONObject(responseText)
        val rawText = root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.trim()
            ?: return null

        return parseWorkoutJson(rawText)
    }

    internal fun parseWorkoutJson(rawJson: String): StructuredWorkout? {
        val cleaned = rawJson
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(cleaned)
        val blocksArr = obj.optJSONArray("blocks") ?: return null
        val blocks = buildList {
            for (i in 0 until blocksArr.length().coerceAtMost(64)) {
                val b = blocksArr.optJSONObject(i) ?: continue
                val startPct = b.optInt("startPercentFtp", 70).coerceIn(40, 200)
                val endPct = b.optInt("endPercentFtp", startPct).coerceIn(40, 200)
                val duration = b.optInt("durationSec", 180).coerceIn(10, 3600)
                val type = runCatching {
                    BlockType.valueOf(b.optString("type", BlockType.STEADY.name).uppercase())
                }.getOrDefault(BlockType.STEADY)
                val cad = if (b.has("targetCadenceRpm") && !b.isNull("targetCadenceRpm")) {
                    b.optInt("targetCadenceRpm").takeIf { it in 50..130 }
                } else null
                add(
                    WorkoutBlock(
                        id = UUID.randomUUID().toString(),
                        label = b.optString("label", "Block ${i + 1}").take(40),
                        durationSec = duration,
                        startPercentFtp = startPct,
                        endPercentFtp = endPct,
                        targetCadenceRpm = cad,
                        type = type
                    )
                )
            }
        }
        if (blocks.isEmpty()) return null
        return StructuredWorkout(
            id = "ai_${UUID.randomUUID().toString().take(8)}",
            title = obj.optString("title", "AI Custom Session").take(48),
            category = obj.optString("category", "AI Custom").take(24),
            description = obj.optString("description", "Custom ERG workout generated from your prompt.").take(160),
            blocks = blocks,
            isCustom = true
        )
    }

    internal fun buildDeterministicFallback(prompt: String): StructuredWorkout {
        val lower = prompt.lowercase()
        val minutesMatch = Regex("""(\d{2,3})\s*(min|m\b)""").find(lower)
        val totalMin = minutesMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(15, 120) ?: 40

        val slashMatch = Regex("""\b(\d{2})\s*/\s*(\d{2})\b""").find(lower)
        val slashOnSec = slashMatch?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 10..90 }
        val slashOffSec = slashMatch?.groupValues?.get(2)?.toIntOrNull()?.takeIf { it in 10..90 }

        val repeatMatch = Regex("""(\d+)\s*[x×]\s*(\d+)\s*(min|m|sec|s)?""").find(lower)
        val reps = repeatMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(2, 16)
        val repDurRaw = repeatMatch?.groupValues?.get(2)?.toIntOrNull()
        val repUnit = repeatMatch?.groupValues?.get(3).orEmpty()

        val (category, workPct, restPct, workLabel) = when {
            slashOnSec != null && slashOffSec != null -> Quad("Anaerobic", 125, 55, "Surge")
            "vo2" in lower || "115" in lower || "120" in lower -> Quad("VO2 Max", 115, 52, "VO2 Effort")
            "sprint" in lower || "anaerobic" in lower || "40/20" in lower -> Quad("Anaerobic", 130, 52, "Sprint Surge")
            "threshold" in lower || "ftp" in lower -> Quad("Threshold", 100, 55, "Threshold")
            "sweet" in lower || "climb" in lower || "tempo" in lower -> Quad("Sweet Spot", 90, 55, "Sweet Spot")
            "recover" in lower || "easy" in lower -> Quad("Recovery", 55, 50, "Easy Spin")
            "z2" in lower || "zone 2" in lower || "endurance" in lower -> Quad("Endurance", 68, 55, "Zone 2")
            else -> Quad("Sweet Spot", 88, 55, "Main Effort")
        }

        val warmupSec = if (totalMin <= 25) 4 * 60 else 7 * 60
        val cooldownSec = if (totalMin <= 25) 3 * 60 else 5 * 60
        val blocks = mutableListOf<WorkoutBlock>()
        blocks += WorkoutBlock(label = "Warmup Ramp", durationSec = warmupSec, startPercentFtp = 48, endPercentFtp = 72, targetCadenceRpm = 88, type = BlockType.WARMUP)

        if (slashOnSec != null && slashOffSec != null) {
            val mainBudgetSec = ((totalMin * 60) - warmupSec - cooldownSec).coerceAtLeast(360)
            val cycleSec = (slashOnSec + slashOffSec).coerceAtLeast(20)
            val setCount = if (mainBudgetSec >= 22 * 60) 3 else 2
            val midRecoverySec = if (mainBudgetSec >= 16 * 60) 4 * 60 else 3 * 60
            val workBudgetSec = (mainBudgetSec - midRecoverySec * (setCount - 1)).coerceAtLeast(cycleSec * setCount * 4)
            val repsPerSet = (reps ?: (workBudgetSec / (setCount * cycleSec))).coerceIn(4, 12)
            repeat(setCount) { setIdx ->
                repeat(repsPerSet) { repIdx ->
                    blocks += WorkoutBlock(
                        label = "Set ${setIdx + 1} • $workLabel ${repIdx + 1}",
                        durationSec = slashOnSec,
                        startPercentFtp = workPct,
                        endPercentFtp = workPct,
                        targetCadenceRpm = 102,
                        type = BlockType.INTERVAL_WORK
                    )
                    blocks += WorkoutBlock(
                        label = "Float",
                        durationSec = slashOffSec,
                        startPercentFtp = restPct,
                        endPercentFtp = restPct,
                        targetCadenceRpm = 82,
                        type = BlockType.INTERVAL_REST
                    )
                }
                if (setIdx < setCount - 1) {
                    blocks += WorkoutBlock(
                        label = "Mid-Set Recovery",
                        durationSec = midRecoverySec,
                        startPercentFtp = 52,
                        endPercentFtp = 52,
                        targetCadenceRpm = 82,
                        type = BlockType.INTERVAL_REST
                    )
                }
            }
        } else if (reps != null && repDurRaw != null) {
            val workSec = if (repUnit.startsWith("s")) repDurRaw.coerceIn(15, 300) else (repDurRaw * 60).coerceIn(60, 1800)
            val restSec = (workSec * 0.55f).roundToInt().coerceIn(20, 300)
            repeat(reps) { idx ->
                blocks += WorkoutBlock(
                    label = "$workLabel #${idx + 1}",
                    durationSec = workSec,
                    startPercentFtp = workPct,
                    endPercentFtp = workPct,
                    targetCadenceRpm = if (workPct >= 110) 98 else 90,
                    type = BlockType.INTERVAL_WORK
                )
                if (idx < reps - 1) {
                    blocks += WorkoutBlock(
                        label = "Recovery",
                        durationSec = restSec,
                        startPercentFtp = restPct,
                        endPercentFtp = restPct,
                        targetCadenceRpm = 82,
                        type = BlockType.INTERVAL_REST
                    )
                }
            }
        } else {
            val mainSec = ((totalMin * 60) - warmupSec - cooldownSec).coerceAtLeast(300)
            if (workPct >= 88) {
                val intervalCount = (mainSec / 540).coerceIn(2, 5)
                val restSec = 180
                val workSec = ((mainSec - restSec * (intervalCount - 1)) / intervalCount).coerceAtLeast(180)
                repeat(intervalCount) { idx ->
                    blocks += WorkoutBlock(
                        label = "$workLabel #${idx + 1}",
                        durationSec = workSec,
                        startPercentFtp = workPct,
                        endPercentFtp = workPct,
                        targetCadenceRpm = 90,
                        type = BlockType.INTERVAL_WORK
                    )
                    if (idx < intervalCount - 1) {
                        blocks += WorkoutBlock(
                            label = "Recovery",
                            durationSec = restSec,
                            startPercentFtp = restPct,
                            endPercentFtp = restPct,
                            targetCadenceRpm = 82,
                            type = BlockType.INTERVAL_REST
                        )
                    }
                }
            } else {
                blocks += WorkoutBlock(
                    label = workLabel,
                    durationSec = mainSec,
                    startPercentFtp = workPct,
                    endPercentFtp = workPct,
                    targetCadenceRpm = 88,
                    type = BlockType.STEADY
                )
            }
        }

        blocks += WorkoutBlock(label = "Cooldown Ramp", durationSec = cooldownSec, startPercentFtp = 60, endPercentFtp = 45, targetCadenceRpm = 80, type = BlockType.COOLDOWN)

        return StructuredWorkout(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            title = if (prompt.isNotBlank()) prompt.take(34).replaceFirstChar { it.uppercase() } else "$category Session",
            category = category,
            description = "Structured $category ERG session (${blocks.sumOf { it.durationSec } / 60} min).",
            blocks = blocks,
            isCustom = true
        )
    }

    private data class Quad(val category: String, val workPct: Int, val restPct: Int, val label: String)
}
