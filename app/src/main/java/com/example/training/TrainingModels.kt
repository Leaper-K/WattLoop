package com.example.training

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.BubblegumViolet
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.SunGold
import com.example.ui.theme.Tangerine
import java.util.UUID
import kotlin.math.roundToInt

enum class BlockType(val label: String) {
    WARMUP("Warmup"),
    STEADY("Steady"),
    INTERVAL_WORK("Work"),
    INTERVAL_REST("Rest"),
    COOLDOWN("Cooldown"),
    FREE_SPIN("Free Spin")
}

data class WorkoutBlock(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val durationSec: Int,
    val startPercentFtp: Int,
    val endPercentFtp: Int = startPercentFtp,
    val targetCadenceRpm: Int? = null,
    val type: BlockType = BlockType.STEADY
) {
    val isRamp: Boolean get() = startPercentFtp != endPercentFtp
    val avgPercentFtp: Int get() = ((startPercentFtp + endPercentFtp) / 2f).roundToInt()

    fun targetPercentAt(blockElapsedSec: Int): Int {
        if (!isRamp || durationSec <= 1) return startPercentFtp
        val frac = (blockElapsedSec.toFloat() / durationSec.toFloat()).coerceIn(0f, 1f)
        return (startPercentFtp + (endPercentFtp - startPercentFtp) * frac).roundToInt()
    }

    fun targetWattsAt(blockElapsedSec: Int, ftpWatts: Int, ergBiasPercent: Int = 100): Int {
        val pct = targetPercentAt(blockElapsedSec)
        val raw = ftpWatts * (pct / 100f) * (ergBiasPercent / 100f)
        return raw.roundToInt().coerceIn(50, 900)
    }
}

data class StructuredWorkout(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val category: String,
    val description: String,
    val blocks: List<WorkoutBlock>,
    val isCustom: Boolean = false
) {
    val totalDurationSec: Int
        get() = blocks.sumOf { it.durationSec.coerceAtLeast(1) }

    val totalDurationMinutes: Int
        get() = (totalDurationSec / 60f).roundToInt().coerceAtLeast(1)

    val estimatedTss: Int
        get() {
            if (blocks.isEmpty()) return 0
            val weighted = blocks.sumOf { b ->
                val intensity = (b.avgPercentFtp / 100.0)
                (b.durationSec / 3600.0) * intensity * intensity * 100.0
            }
            return weighted.roundToInt().coerceAtLeast(1)
        }
}

object TrainingZones {
    fun zoneName(percentFtp: Int): String = when {
        percentFtp < 56 -> "Z1 Recovery"
        percentFtp < 76 -> "Z2 Endurance"
        percentFtp < 91 -> "Z3 Tempo"
        percentFtp < 106 -> "Z4 Threshold"
        percentFtp < 121 -> "Z5 VO2 Max"
        percentFtp < 151 -> "Z6 Anaerobic"
        else -> "Z7 Sprint"
    }

    fun zoneShort(percentFtp: Int): String = when {
        percentFtp < 56 -> "Z1"
        percentFtp < 76 -> "Z2"
        percentFtp < 91 -> "Z3"
        percentFtp < 106 -> "Z4"
        percentFtp < 121 -> "Z5"
        percentFtp < 151 -> "Z6"
        else -> "Z7"
    }

    fun zoneColor(percentFtp: Int): Color = when {
        percentFtp < 56 -> Color(0xFF94A3B8)
        percentFtp < 76 -> SkyCyan
        percentFtp < 91 -> MintSprint
        percentFtp < 106 -> SunGold
        percentFtp < 121 -> Tangerine
        percentFtp < 151 -> CoralClimb
        else -> BubblegumViolet
    }

    fun formatDuration(totalSec: Int): String {
        val clamped = totalSec.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return "%02d:%02d".format(mins, secs)
    }
}

object WorkoutPresets {
    val ALL: List<StructuredWorkout> = listOf(
        StructuredWorkout(
            id = "preset_z2_base",
            title = "Zone 2 Aerobic Base",
            category = "Endurance",
            description = "Steady fat-burning aerobic engine builder at 68% FTP with smooth warmup and cooldown.",
            blocks = listOf(
                WorkoutBlock("z2_w", "Warmup Ramp", 8 * 60, 48, 65, 85, BlockType.WARMUP),
                WorkoutBlock("z2_m", "Steady Zone 2", 32 * 60, 68, 68, 88, BlockType.STEADY),
                WorkoutBlock("z2_c", "Cooldown Ramp", 5 * 60, 62, 45, 80, BlockType.COOLDOWN)
            )
        ),
        StructuredWorkout(
            id = "preset_sweet_spot",
            title = "Sweet Spot 3×8",
            category = "Sweet Spot",
            description = "High bang-for-buck 90% FTP blocks to raise sustainable threshold power without full exhaustion.",
            blocks = buildList {
                add(WorkoutBlock("ss_w", "Warmup Ramp", 8 * 60, 50, 75, 88, BlockType.WARMUP))
                repeat(3) { i ->
                    add(WorkoutBlock("ss_on_$i", "Sweet Spot #${i + 1}", 8 * 60, 90, 90, 90, BlockType.INTERVAL_WORK))
                    if (i < 2) {
                        add(WorkoutBlock("ss_off_$i", "Recovery Spin", 3 * 60, 55, 55, 82, BlockType.INTERVAL_REST))
                    }
                }
                add(WorkoutBlock("ss_c", "Cooldown Ramp", 5 * 60, 65, 45, 80, BlockType.COOLDOWN))
            }
        ),
        StructuredWorkout(
            id = "preset_threshold_2x15",
            title = "Threshold 2×15",
            category = "Threshold",
            description = "Classic race-pace FTP builder: two sustained 15-minute efforts right at 100% FTP.",
            blocks = listOf(
                WorkoutBlock("th_w", "Warmup Ramp", 8 * 60, 50, 80, 90, BlockType.WARMUP),
                WorkoutBlock("th_1", "Threshold Block 1", 15 * 60, 100, 100, 92, BlockType.INTERVAL_WORK),
                WorkoutBlock("th_r", "Active Recovery", 5 * 60, 55, 55, 82, BlockType.INTERVAL_REST),
                WorkoutBlock("th_2", "Threshold Block 2", 15 * 60, 100, 100, 92, BlockType.INTERVAL_WORK),
                WorkoutBlock("th_c", "Cooldown Ramp", 5 * 60, 65, 45, 80, BlockType.COOLDOWN)
            )
        ),
        StructuredWorkout(
            id = "preset_vo2_5x3",
            title = "VO2 Max 5×3",
            category = "VO2 Max",
            description = "Five punchy 3-minute climbs at 115% FTP to push your aerobic ceiling higher.",
            blocks = buildList {
                add(WorkoutBlock("v_w", "Warmup Ramp", 8 * 60, 50, 78, 90, BlockType.WARMUP))
                repeat(5) { i ->
                    add(WorkoutBlock("v_on_$i", "VO2 Effort #${i + 1}", 3 * 60, 115, 115, 96, BlockType.INTERVAL_WORK))
                    if (i < 4) {
                        add(WorkoutBlock("v_off_$i", "Easy Recovery", 3 * 60, 52, 52, 80, BlockType.INTERVAL_REST))
                    }
                }
                add(WorkoutBlock("v_c", "Cooldown Ramp", 5 * 60, 60, 45, 80, BlockType.COOLDOWN))
            }
        ),
        StructuredWorkout(
            id = "preset_40_20",
            title = "40/20 Micro-Sprints",
            category = "Anaerobic",
            description = "Two blistering sets of 8×(40s @ 125% / 20s @ 55%) to sharpen crit & sprint attacks.",
            blocks = buildList {
                add(WorkoutBlock("m_w", "Warmup Ramp", 7 * 60, 50, 78, 90, BlockType.WARMUP))
                repeat(2) { setIdx ->
                    repeat(8) { rep ->
                        add(WorkoutBlock("m_on_${setIdx}_$rep", "Set ${setIdx + 1} • Surge ${rep + 1}", 40, 125, 125, 102, BlockType.INTERVAL_WORK))
                        add(WorkoutBlock("m_off_${setIdx}_$rep", "Float", 20, 55, 55, 82, BlockType.INTERVAL_REST))
                    }
                    if (setIdx == 0) {
                        add(WorkoutBlock("m_mid", "Mid-Set Recovery", 4 * 60, 52, 52, 82, BlockType.INTERVAL_REST))
                    }
                }
                add(WorkoutBlock("m_c", "Cooldown Ramp", 5 * 60, 60, 45, 80, BlockType.COOLDOWN))
            }
        ),
        StructuredWorkout(
            id = "preset_recovery",
            title = "Active Recovery Spin",
            category = "Recovery",
            description = "Light 30-minute leg flush at 55% FTP to promote blood flow between hard race days.",
            blocks = listOf(
                WorkoutBlock("rec_w", "Gentle Start", 5 * 60, 45, 55, 85, BlockType.WARMUP),
                WorkoutBlock("rec_m", "Easy Spin", 20 * 60, 55, 55, 88, BlockType.STEADY),
                WorkoutBlock("rec_c", "Easy Wind-Down", 5 * 60, 55, 42, 80, BlockType.COOLDOWN)
            )
        )
    )
}
