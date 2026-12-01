package com.example.strava

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Single 1-second telemetry sample recorded during a WattLoop ride for Strava .TCX export/upload.
 */
data class WorkoutTrackpoint(
    val timestampMillis: Long,
    val distanceMeters: Float,
    val altitudeMeters: Float,
    val speedMps: Float,
    val watts: Int,
    val cadenceRpm: Int,
    val heartRateBpm: Int
)

/**
 * Generates standards-compliant Garmin/Strava Training Center XML (.tcx) files
 * including power (Watts), cadence (RPM), heart rate (BPM), speed (m/s), distance, and elevation.
 */
object TcxWorkoutBuilder {

    fun buildTcxXml(
        workoutName: String,
        startTimeMillis: Long,
        durationMs: Long,
        totalDistanceMeters: Float,
        avgWatts: Int,
        trackpoints: List<WorkoutTrackpoint>,
        sport: String = "Biking",
        caloriesOverride: Int? = null
    ): String {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val startIso = isoFormatter.format(Date(startTimeMillis))
        val totalSeconds = (durationMs / 1000.0).coerceAtLeast(1.0)
        // Approximate cycling calories: kJ ≈ kcal for human cycling (~24% mechanical efficiency)
        val approxCalories = caloriesOverride?.coerceAtLeast(1)
            ?: ((avgWatts.coerceAtLeast(0) * totalSeconds) / 1000.0).roundToInt().coerceAtLeast(1)
        val safeName = escapeXml(workoutName.take(80))

        val points = if (trackpoints.isNotEmpty()) {
            trackpoints
        } else {
            // Fallback minimal 2-point track if race was finished very quickly
            listOf(
                WorkoutTrackpoint(startTimeMillis, 0f, 10f, 0f, avgWatts, 85, 0),
                WorkoutTrackpoint(startTimeMillis + durationMs.coerceAtLeast(1000L), totalDistanceMeters, 10f, 8f, avgWatts, 85, 0)
            )
        }

        val maxSpeedMps = points.maxOfOrNull { it.speedMps } ?: 0f
        val hrPoints = points.filter { it.heartRateBpm > 0 }
        val avgHr = if (hrPoints.isNotEmpty()) hrPoints.map { it.heartRateBpm }.average().roundToInt() else 0
        val maxHr = hrPoints.maxOfOrNull { it.heartRateBpm } ?: 0
        val avgCadence = points.map { it.cadenceRpm }.average().roundToInt().coerceIn(0, 250)

        return buildString(points.size * 220 + 1024) {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine(
                """<TrainingCenterDatabase xmlns="http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2" """ +
                    """xmlns:ns3="http://www.garmin.com/xmlschemas/ActivityExtension/v2" """ +
                    """xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">"""
            )
            appendLine("  <Activities>")
            appendLine("""    <Activity Sport="$sport">""")
            appendLine("      <Id>$startIso</Id>")
            appendLine("""      <Lap StartTime="$startIso">""")
            appendLine("        <TotalTimeSeconds>${String.format(Locale.US, "%.1f", totalSeconds)}</TotalTimeSeconds>")
            appendLine("        <DistanceMeters>${String.format(Locale.US, "%.1f", totalDistanceMeters.coerceAtLeast(0f))}</DistanceMeters>")
            appendLine("        <MaximumSpeed>${String.format(Locale.US, "%.2f", maxSpeedMps.coerceAtLeast(0f))}</MaximumSpeed>")
            appendLine("        <Calories>$approxCalories</Calories>")
            if (avgHr > 0) {
                appendLine("        <AverageHeartRateBpm><Value>$avgHr</Value></AverageHeartRateBpm>")
                appendLine("        <MaximumHeartRateBpm><Value>$maxHr</Value></MaximumHeartRateBpm>")
            }
            appendLine("        <Intensity>Active</Intensity>")
            appendLine("        <Cadence>$avgCadence</Cadence>")
            appendLine("        <TriggerMethod>Manual</TriggerMethod>")
            appendLine("        <Track>")
            for (pt in points) {
                appendLine("          <Trackpoint>")
                appendLine("            <Time>${isoFormatter.format(Date(pt.timestampMillis))}</Time>")
                appendLine("            <AltitudeMeters>${String.format(Locale.US, "%.1f", pt.altitudeMeters)}</AltitudeMeters>")
                appendLine("            <DistanceMeters>${String.format(Locale.US, "%.1f", pt.distanceMeters.coerceAtLeast(0f))}</DistanceMeters>")
                if (pt.heartRateBpm in 30..240) {
                    appendLine("            <HeartRateBpm><Value>${pt.heartRateBpm}</Value></HeartRateBpm>")
                }
                appendLine("            <Cadence>${pt.cadenceRpm.coerceIn(0, 250)}</Cadence>")
                appendLine("            <Extensions>")
                appendLine("              <ns3:TPX>")
                appendLine("                <ns3:Speed>${String.format(Locale.US, "%.2f", pt.speedMps.coerceAtLeast(0f))}</ns3:Speed>")
                appendLine("                <ns3:Watts>${pt.watts.coerceIn(0, 2500)}</ns3:Watts>")
                appendLine("              </ns3:TPX>")
                appendLine("            </Extensions>")
                appendLine("          </Trackpoint>")
            }
            appendLine("        </Track>")
            appendLine("      </Lap>")
            appendLine("      <Notes>$safeName</Notes>")
            appendLine("    </Activity>")
            appendLine("  </Activities>")
            appendLine("</TrainingCenterDatabase>")
        }
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
