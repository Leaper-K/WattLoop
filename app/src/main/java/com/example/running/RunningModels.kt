package com.example.running

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.BubblegumViolet
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.SunGold
import com.example.ui.theme.Tangerine
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Everlast XV9 treadmill limits as exposed by the ESP32 FTMS bridge (firmware/xv9-bridge).
 */
object Xv9Limits {
    const val MIN_SPEED_KMH = 1.0f
    const val MAX_SPEED_KMH = 16.0f
    const val SPEED_STEP_KMH = 0.1f
    const val MIN_INCLINE_LEVEL = 0
    const val MAX_INCLINE_LEVEL = 12

    /**
     * FTMS Target Inclination is sent in 0.1 % units. The XV9 bridge maps its integer
     * incline levels 0–12 onto that field; we treat 1 level == 1.0 % grade.
     * If your bridge uses a different mapping, change this one constant.
     */
    const val PERCENT_PER_LEVEL = 1.0f

    val INCLINE_PRESETS = listOf(0, 3, 6, 9, 12)

    fun levelToPercent(level: Int): Float = level * PERCENT_PER_LEVEL
    fun percentToLevel(percent: Float): Int =
        (percent / PERCENT_PER_LEVEL).roundToInt().coerceIn(MIN_INCLINE_LEVEL, MAX_INCLINE_LEVEL)
}

/** 6 runner pace zones expressed as % of Functional Threshold Pace (FTPace, as a speed). */
enum class PaceZone(
    val short: String,
    val title: String,
    val lowPct: Int,
    val highPct: Int,
    val representativePct: Int,
    val purpose: String
) {
    Z1("Z1", "Recovery", 0, 77, 70, "Warmup, cooldown, active recovery"),
    Z2("Z2", "Aerobic / Endurance", 77, 88, 83, "Base building, long runs"),
    Z3("Z3", "Tempo", 88, 95, 92, "Aerobic strength, marathon pace"),
    Z4("Z4", "Threshold", 95, 102, 99, "Lactate threshold / cruise intervals"),
    Z5("Z5", "VO2 Max", 102, 112, 107, "Short hard intervals (2–4 min)"),
    Z6("Z6", "Anaerobic / Speed", 112, 999, 118, "Strides, sprints");

    val label: String get() = "$short $title"

    val color: Color
        get() = when (this) {
            Z1 -> Color(0xFF94A3B8)
            Z2 -> SkyCyan
            Z3 -> MintSprint
            Z4 -> SunGold
            Z5 -> Tangerine
            Z6 -> CoralClimb
        }

    companion object {
        fun forPercent(pct: Float): PaceZone = entries.firstOrNull { pct < it.highPct } ?: Z6
        fun forPercent(pct: Int): PaceZone = forPercent(pct.toFloat())
    }
}

/** Speed range (km/h) of one zone for a given FTPace, clamped to the treadmill range. */
data class PaceZoneRange(
    val zone: PaceZone,
    val lowKmh: Float?,
    val highKmh: Float?
)

data class RunnerProfile(
    val ftPaceKmh: Float = 10.0f,
    val ftPaceSource: String = "Default",
    val ftPaceUpdatedAtMs: Long = 0L,
    val rampMultiplier: Float = 0.76f,
    val rampBaselineKmh: Float = 7.0f,
    val thresholdTestStartKmh: Float = 10.0f,
    val outdoorBaselineEnabled: Boolean = false,
    val gapEffortLockDefault: Boolean = false,
    val maxSpeedKmh: Float = Xv9Limits.MAX_SPEED_KMH,
    val cueSoundEnabled: Boolean = true,
    val cueVibrationEnabled: Boolean = true,
    val forceSimulator: Boolean = false
) {
    val safeMaxSpeedKmh: Float
        get() = maxSpeedKmh.coerceIn(4f, Xv9Limits.MAX_SPEED_KMH)
}

object RunMath {
    /** Grade-adjusted effort: each 1 % of incline ≈ +4.5 % metabolic cost (ACSM running equation). */
    const val GAP_FACTOR_PER_PERCENT = 0.045f

    fun clampSpeed(kmh: Float, maxKmh: Float = Xv9Limits.MAX_SPEED_KMH): Float {
        val clamped = kmh.coerceIn(Xv9Limits.MIN_SPEED_KMH, maxKmh.coerceAtMost(Xv9Limits.MAX_SPEED_KMH))
        return (clamped * 10f).roundToInt() / 10f
    }

    fun roundTenth(kmh: Float): Float = (kmh * 10f).roundToInt() / 10f

    /** Flat-equivalent (grade-adjusted) speed for a belt speed at an incline. */
    fun gapSpeed(speedKmh: Float, inclinePercent: Float): Float =
        speedKmh * (1f + GAP_FACTOR_PER_PERCENT * inclinePercent.coerceAtLeast(0f))

    /** Belt speed at [inclinePercent] that produces the same effort as [flatSpeedKmh] on the flat. */
    fun beltSpeedForGap(flatSpeedKmh: Float, inclinePercent: Float): Float =
        flatSpeedKmh / (1f + GAP_FACTOR_PER_PERCENT * inclinePercent.coerceAtLeast(0f))

    fun paceSecPerKm(speedKmh: Float): Int? =
        if (speedKmh < 0.5f) null else (3600f / speedKmh).roundToInt()

    /** "5:15 /km" style pace string, or "--:--" when stationary. */
    fun formatPace(speedKmh: Float, withUnit: Boolean = true): String {
        val sec = paceSecPerKm(speedKmh) ?: return if (withUnit) "--:-- /km" else "--:--"
        val txt = "%d:%02d".format(Locale.US, sec / 60, sec % 60)
        return if (withUnit) "$txt /km" else txt
    }

    fun formatSpeed(speedKmh: Float): String = "%.1f km/h".format(Locale.US, speedKmh)

    fun formatDuration(totalSec: Int): String {
        val s = totalSec.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(Locale.US, h, m, sec) else "%02d:%02d".format(Locale.US, m, sec)
    }

    /** Parses "m:ss" (pace per km) into km/h. Returns null when invalid. */
    fun parsePaceToKmh(text: String): Float? {
        val parts = text.trim().split(":")
        if (parts.size != 2) return null
        val m = parts[0].trim().toIntOrNull() ?: return null
        val s = parts[1].trim().toIntOrNull() ?: return null
        if (m < 0 || s !in 0..59) return null
        val total = m * 60 + s
        if (total < 150 || total > 1800) return null // 2:30–30:00 /km
        return 3600f / total
    }

    /** Parses "h:mm:ss" or "mm:ss" into seconds. */
    fun parseDurationToSec(text: String): Int? {
        val parts = text.trim().split(":").map { it.trim().toIntOrNull() ?: return null }
        return when (parts.size) {
            2 -> if (parts[1] in 0..59) parts[0] * 60 + parts[1] else null
            3 -> if (parts[1] in 0..59 && parts[2] in 0..59) parts[0] * 3600 + parts[1] * 60 + parts[2] else null
            else -> null
        }?.takeIf { it > 0 }
    }

    /**
     * Estimates Functional Threshold Pace from a recent race using Riegel's endurance model
     * (T2 = T1 · (D2/D1)^1.06): FTPace ≈ the speed you could hold for 60 minutes.
     */
    fun ftPaceFromRaceTime(distanceKm: Float, timeSec: Int): Float? {
        if (distanceKm <= 0f || timeSec <= 0) return null
        val oneHourDistanceKm = distanceKm * (3600.0 / timeSec).pow(1.0 / 1.06)
        val kmh = oneHourDistanceKm.toFloat()
        return if (kmh in 4f..30f) roundTenth(kmh) else null
    }

    fun zonesFor(ftPaceKmh: Float, maxKmh: Float = Xv9Limits.MAX_SPEED_KMH): List<PaceZoneRange> =
        PaceZone.entries.map { z ->
            val lo = if (z.lowPct <= 0) null else clampSpeed(ftPaceKmh * z.lowPct / 100f, maxKmh)
            val hi = if (z.highPct >= 999) null else clampSpeed(ftPaceKmh * z.highPct / 100f, maxKmh)
            PaceZoneRange(z, lo, hi)
        }

    fun zoneForSpeed(speedKmh: Float, ftPaceKmh: Float): PaceZone =
        PaceZone.forPercent(speedKmh / ftPaceKmh.coerceAtLeast(1f) * 100f)
}
