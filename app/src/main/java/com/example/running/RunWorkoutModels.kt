package com.example.running

import java.util.UUID
import kotlin.math.roundToInt

enum class RunBlockType(val label: String) {
    WARMUP("Warmup"),
    STEADY("Steady"),
    WORK("Work"),
    RECOVERY("Recovery"),
    COOLDOWN("Cooldown"),
    TEST("Test")
}

/**
 * One interval of a treadmill workout.
 * - Duration is time-based ([durationSec]) unless [distanceMeters] > 0.
 * - Target pace is % of FTPace (ramped start→end), or an absolute speed when [fixedStartKmh] is set
 *   (used by the FTPace tests and Free Run).
 * - Incline is an XV9 level 0–12 (ramped start→end).
 */
data class RunBlock(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val durationSec: Int = 300,
    val distanceMeters: Int = 0,
    val startPct: Int = 80,
    val endPct: Int = startPct,
    val inclineLevel: Int = 0,
    val endInclineLevel: Int = inclineLevel,
    val type: RunBlockType = RunBlockType.STEADY,
    val fixedStartKmh: Float? = null,
    val fixedEndKmh: Float? = fixedStartKmh,
    val selfPaced: Boolean = false
) {
    val isDistanceBased: Boolean get() = distanceMeters > 0
    val isFixedSpeed: Boolean get() = fixedStartKmh != null

    fun baseSpeedAt(fraction: Float, ftPaceKmh: Float): Float {
        val f = fraction.coerceIn(0f, 1f)
        val fs = fixedStartKmh
        return if (fs != null) {
            val fe = fixedEndKmh ?: fs
            fs + (fe - fs) * f
        } else {
            val pct = startPct + (endPct - startPct) * f
            ftPaceKmh * pct / 100f
        }
    }

    fun inclineAt(fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        return (inclineLevel + (endInclineLevel - inclineLevel) * f).roundToInt()
            .coerceIn(Xv9Limits.MIN_INCLINE_LEVEL, Xv9Limits.MAX_INCLINE_LEVEL)
    }

    fun avgSpeedKmh(ftPaceKmh: Float, maxKmh: Float = Xv9Limits.MAX_SPEED_KMH): Float =
        RunMath.clampSpeed(baseSpeedAt(0.5f, ftPaceKmh), maxKmh)

    fun avgPct(ftPaceKmh: Float): Float = baseSpeedAt(0.5f, ftPaceKmh) / ftPaceKmh.coerceAtLeast(1f) * 100f

    fun estimatedDurationSec(ftPaceKmh: Float): Int =
        if (isDistanceBased) {
            val mps = avgSpeedKmh(ftPaceKmh) / 3.6f
            (distanceMeters / mps.coerceAtLeast(0.3f)).roundToInt().coerceAtLeast(1)
        } else durationSec.coerceAtLeast(1)

    fun estimatedDistanceMeters(ftPaceKmh: Float): Float =
        if (isDistanceBased) distanceMeters.toFloat() else avgSpeedKmh(ftPaceKmh) / 3.6f * durationSec

    fun estimatedClimbMeters(ftPaceKmh: Float): Float {
        val avgIncline = (inclineLevel + endInclineLevel) / 2f
        return estimatedDistanceMeters(ftPaceKmh) * Xv9Limits.PERCENT_PER_LEVEL * avgIncline / 100f
    }
}

data class RunWorkout(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val category: String,
    val description: String,
    val blocks: List<RunBlock>,
    val isCustom: Boolean = false
) {
    fun estimatedDurationSec(ftPaceKmh: Float): Int = blocks.sumOf { it.estimatedDurationSec(ftPaceKmh) }
    fun estimatedDistanceMeters(ftPaceKmh: Float): Float = blocks.sumOf { it.estimatedDistanceMeters(ftPaceKmh).toDouble() }.toFloat()
    fun estimatedClimbMeters(ftPaceKmh: Float): Float = blocks.sumOf { it.estimatedClimbMeters(ftPaceKmh).toDouble() }.toFloat()
    val maxIncline: Int get() = blocks.maxOfOrNull { maxOf(it.inclineLevel, it.endInclineLevel) } ?: 0
}

object RunWorkoutPresets {
    private fun wu(id: String, min: Int = 8, from: Int = 68, to: Int = 82) =
        RunBlock(id, "Warmup", min * 60, startPct = from, endPct = to, type = RunBlockType.WARMUP)

    private fun cd(id: String, min: Int = 5, from: Int = 75, to: Int = 62) =
        RunBlock(id, "Cooldown", min * 60, startPct = from, endPct = to, type = RunBlockType.COOLDOWN)

    val ALL: List<RunWorkout> = listOf(
        RunWorkout(
            id = "run_z2_base",
            title = "Easy Z2 Base",
            category = "Endurance",
            description = "Relaxed 40-minute aerobic run at 83% FTPace with a gentle Level 1 incline.",
            blocks = listOf(
                wu("z2_w", 5, 68, 80),
                RunBlock("z2_m", "Steady Zone 2", 30 * 60, startPct = 83, inclineLevel = 1, type = RunBlockType.STEADY),
                cd("z2_c")
            )
        ),
        RunWorkout(
            id = "run_tempo_cruise",
            title = "Tempo Cruise",
            category = "Tempo",
            description = "Two 12-minute marathon-pace cruises at 92% FTPace to build aerobic strength.",
            blocks = listOf(
                wu("tc_w", 8, 68, 85),
                RunBlock("tc_1", "Tempo #1", 12 * 60, startPct = 92, inclineLevel = 1, type = RunBlockType.WORK),
                RunBlock("tc_r", "Easy Jog", 3 * 60, startPct = 72, type = RunBlockType.RECOVERY),
                RunBlock("tc_2", "Tempo #2", 12 * 60, startPct = 92, inclineLevel = 1, type = RunBlockType.WORK),
                cd("tc_c")
            )
        ),
        RunWorkout(
            id = "run_threshold_3x8",
            title = "3×8 min Threshold",
            category = "Threshold",
            description = "Classic cruise intervals right at threshold (100% FTPace) with 2-minute jog recoveries.",
            blocks = buildList {
                add(wu("th_w", 10, 68, 88))
                repeat(3) { i ->
                    add(RunBlock("th_on_$i", "Threshold #${i + 1}", 8 * 60, startPct = 100, inclineLevel = 1, type = RunBlockType.WORK))
                    if (i < 2) add(RunBlock("th_off_$i", "Jog Recovery", 2 * 60, startPct = 70, type = RunBlockType.RECOVERY))
                }
                add(cd("th_c"))
            }
        ),
        RunWorkout(
            id = "run_vo2_5x3",
            title = "5×3 min VO2 Max",
            category = "VO2 Max",
            description = "Five hard 3-minute efforts at 108% FTPace to raise your aerobic ceiling.",
            blocks = buildList {
                add(wu("v_w", 10, 68, 88))
                repeat(5) { i ->
                    add(RunBlock("v_on_$i", "VO2 #${i + 1}", 3 * 60, startPct = 108, inclineLevel = 1, type = RunBlockType.WORK))
                    if (i < 4) add(RunBlock("v_off_$i", "Easy Jog", 2 * 60, startPct = 68, type = RunBlockType.RECOVERY))
                }
                add(cd("v_c"))
            }
        ),
        RunWorkout(
            id = "run_hill_repeats",
            title = "Hill Repeats",
            category = "Hills",
            description = "Six 2-minute climbs at Level 6–8 (80% FTPace belt speed ≈ threshold+ effort) with flat jog recoveries.",
            blocks = buildList {
                add(wu("h_w", 8, 68, 82))
                val inclines = listOf(6, 7, 8, 8, 7, 6)
                inclines.forEachIndexed { i, lvl ->
                    add(RunBlock("h_on_$i", "Hill #${i + 1} · L$lvl", 2 * 60, startPct = 80, inclineLevel = lvl, type = RunBlockType.WORK))
                    if (i < inclines.lastIndex) add(RunBlock("h_off_$i", "Flat Jog", 2 * 60, startPct = 70, type = RunBlockType.RECOVERY))
                }
                add(cd("h_c"))
            }
        ),
        RunWorkout(
            id = "run_rolling_hills",
            title = "Rolling Hills",
            category = "Hills",
            description = "30 minutes of undulating Level 1–6 terrain at a steady 82% FTPace belt speed.",
            blocks = buildList {
                add(wu("rh_w", 6, 68, 80))
                val profile = listOf(2, 4, 6, 3, 1, 5, 3, 6, 2, 4)
                profile.forEachIndexed { i, lvl ->
                    add(RunBlock("rh_$i", "Roller ${i + 1} · L$lvl", 3 * 60, startPct = 82, inclineLevel = lvl, type = RunBlockType.STEADY))
                }
                add(cd("rh_c"))
            }
        ),
        RunWorkout(
            id = "run_progressive_long",
            title = "Progressive Long Run",
            category = "Endurance",
            description = "60-minute long run that builds from Z2 to threshold over the final 15 minutes.",
            blocks = listOf(
                wu("pl_w", 5, 68, 78),
                RunBlock("pl_1", "Easy Z2", 20 * 60, startPct = 80, inclineLevel = 1, type = RunBlockType.STEADY),
                RunBlock("pl_2", "Steady Z2+", 15 * 60, startPct = 86, inclineLevel = 1, type = RunBlockType.STEADY),
                RunBlock("pl_3", "Tempo", 10 * 60, startPct = 91, inclineLevel = 1, type = RunBlockType.WORK),
                RunBlock("pl_4", "Threshold Finish", 5 * 60, startPct = 97, inclineLevel = 1, type = RunBlockType.WORK),
                cd("pl_c")
            )
        )
    )
}

/** Builders for the FTPace tests and Free Run (absolute-speed sessions). */
object RunTestProtocols {
    const val RAMP_WARMUP_SEC = 5 * 60
    const val RAMP_STEP_SEC = 60
    const val RAMP_STEP_KMH = 0.5f
    const val COOLDOWN_SEC = 5 * 60
    const val THRESHOLD_TEST_SEC = 20 * 60
    const val THRESHOLD_WARMUP_SEC = 10 * 60
    const val THRESHOLD_FACTOR = 0.95f

    private fun cooldown(id: String) = RunBlock(
        id = id,
        label = "Cooldown Walk/Jog",
        durationSec = COOLDOWN_SEC,
        type = RunBlockType.COOLDOWN,
        fixedStartKmh = 6.0f,
        fixedEndKmh = 4.5f
    )

    fun rampTest(baselineKmh: Float, maxSpeedKmh: Float): RunWorkout {
        val maxKmh = maxSpeedKmh.coerceIn(4f, Xv9Limits.MAX_SPEED_KMH)
        val baseline = RunMath.roundTenth(baselineKmh.coerceIn(4f, maxKmh))
        val warmup = RunMath.roundTenth((baseline - 1.5f).coerceAtLeast(4.0f))
        val blocks = buildList {
            add(
                RunBlock(
                    id = "ramp_wu",
                    label = "Easy Warmup",
                    durationSec = RAMP_WARMUP_SEC,
                    type = RunBlockType.WARMUP,
                    fixedStartKmh = warmup
                )
            )
            var step = 0
            var speed = baseline
            while (speed <= maxKmh + 0.001f && step < 40) {
                add(
                    RunBlock(
                        id = "ramp_step_$step",
                        label = "Step ${step + 1} · ${RunMath.formatSpeed(speed)}",
                        durationSec = RAMP_STEP_SEC,
                        type = RunBlockType.WORK,
                        fixedStartKmh = speed
                    )
                )
                step++
                speed = RunMath.roundTenth(speed + RAMP_STEP_KMH)
            }
            add(cooldown("ramp_cd"))
        }
        return RunWorkout(
            id = "test_ramp",
            title = "FTPace Ramp Test",
            category = "Test",
            description = "5 min warmup, then +0.5 km/h every minute from ${RunMath.formatSpeed(baseline)} until you tap STOP.",
            blocks = blocks
        )
    }

    fun thresholdTest(startKmh: Float, maxSpeedKmh: Float): RunWorkout {
        val maxKmh = maxSpeedKmh.coerceIn(4f, Xv9Limits.MAX_SPEED_KMH)
        val start = RunMath.roundTenth(startKmh.coerceIn(5f, maxKmh))
        return RunWorkout(
            id = "test_threshold_20",
            title = "20-Minute Threshold Test",
            category = "Test",
            description = "10 min progressive warmup, 20 min max sustainable effort (tap ±0.1 km/h), 5 min cooldown.",
            blocks = listOf(
                RunBlock(
                    id = "thr_wu",
                    label = "Progressive Warmup",
                    durationSec = THRESHOLD_WARMUP_SEC,
                    type = RunBlockType.WARMUP,
                    fixedStartKmh = RunMath.roundTenth((start - 3f).coerceAtLeast(5f)),
                    fixedEndKmh = RunMath.roundTenth((start - 0.5f).coerceAtLeast(5f))
                ),
                RunBlock(
                    id = "thr_test",
                    label = "20-Min Max Effort",
                    durationSec = THRESHOLD_TEST_SEC,
                    type = RunBlockType.TEST,
                    fixedStartKmh = start,
                    selfPaced = true
                ),
                cooldown("thr_cd")
            )
        )
    }

    fun freeRun(startKmh: Float): RunWorkout = RunWorkout(
        id = "free_run",
        title = "Free Run",
        category = "Free Run",
        description = "Open-ended run — you control speed and incline.",
        blocks = listOf(
            RunBlock(
                id = "free",
                label = "Free Run",
                durationSec = 0,
                type = RunBlockType.STEADY,
                fixedStartKmh = RunMath.roundTenth(startKmh),
                selfPaced = true
            )
        )
    )
}
