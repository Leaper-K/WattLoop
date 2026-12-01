package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.running.PaceZone
import com.example.running.RunBlock
import com.example.running.RunBlockType
import com.example.running.RunMath
import com.example.running.RunTestProtocols
import com.example.running.RunWorkout
import com.example.running.Xv9Limits
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

fun newCustomRunWorkout(): RunWorkout = RunWorkout(
    id = "custom_run_${UUID.randomUUID().toString().take(8)}",
    title = "My Treadmill Session",
    category = "Custom",
    description = "Custom pace + incline workout.",
    blocks = listOf(
        RunBlock(label = "Warmup", durationSec = 300, startPct = 68, endPct = 80, type = RunBlockType.WARMUP),
        RunBlock(label = "Main Block", durationSec = 600, startPct = 92, inclineLevel = 2, type = RunBlockType.WORK),
        RunBlock(label = "Cooldown", durationSec = 300, startPct = 75, endPct = 62, type = RunBlockType.COOLDOWN)
    ),
    isCustom = true
)

private fun f1(v: Float) = "%.1f".format(Locale.US, v)

@Composable
fun RampTestSetupDialog(
    initialBaselineKmh: Float,
    multiplier: Float,
    maxSpeedKmh: Float,
    onDismiss: () -> Unit,
    onStart: (Float) -> Unit
) {
    var baseline by remember { mutableStateOf(initialBaselineKmh.coerceIn(5f, 12f)) }
    val steps = (((maxSpeedKmh - baseline) / RunTestProtocols.RAMP_STEP_KMH).toInt() + 1).coerceAtLeast(1)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("FTPace Ramp Test") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("5 min easy warmup at ${f1((baseline - 1.5f).coerceAtLeast(4f))} km/h, then +0.5 km/h every minute starting at your baseline until you tap STOP. Ends with a 5 min cooldown.")
                Text("Baseline: ${f1(baseline)} km/h (${RunMath.formatPace(baseline)})", fontWeight = FontWeight.Bold)
                Slider(
                    value = baseline,
                    onValueChange = { baseline = (it * 2).roundToInt() / 2f },
                    valueRange = 5f..12f
                )
                Text(
                    "Up to $steps steps (cap ${f1(maxSpeedKmh)} km/h). FTPace = ${(multiplier * 100).roundToInt()}% of your best completed minute.",
                    fontSize = 12.sp, color = Color.Gray
                )
            }
        },
        confirmButton = { Button(onClick = { onStart(baseline) }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ThresholdTestSetupDialog(
    initialStartKmh: Float,
    maxSpeedKmh: Float,
    onDismiss: () -> Unit,
    onStart: (Float) -> Unit
) {
    var start by remember { mutableStateOf(initialStartKmh.coerceIn(6f, maxSpeedKmh)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("20-Minute Threshold Test") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("10 min progressive warmup → 20 min at your max sustainable pace (tap ±0.1 km/h freely) → 5 min cooldown. FTPace = 95% of your 20-min average speed.")
                Text("Starting effort speed: ${f1(start)} km/h (${RunMath.formatPace(start)})", fontWeight = FontWeight.Bold)
                Slider(
                    value = start,
                    onValueChange = { start = (it * 10).roundToInt() / 10f },
                    valueRange = 6f..maxSpeedKmh.coerceAtLeast(7f)
                )
                Text("Tip: start a little conservative — you can speed up in the second half.", fontSize = 12.sp, color = Color.Gray)
            }
        },
        confirmButton = { Button(onClick = { onStart(start) }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ManualFtPaceDialog(
    currentFtPaceKmh: Float,
    onDismiss: () -> Unit,
    onSave: (Float, String) -> Unit
) {
    var useRace by remember { mutableStateOf(false) }
    var paceText by remember { mutableStateOf(RunMath.formatPace(currentFtPaceKmh, false)) }
    val raceOptions = listOf("5K" to 5f, "10K" to 10f, "Half" to 21.0975f, "Marathon" to 42.195f)
    var raceIdx by remember { mutableStateOf(0) }
    var raceTime by remember { mutableStateOf("") }

    val estimate: Float? = if (useRace) {
        RunMath.parseDurationToSec(raceTime)?.let { RunMath.ftPaceFromRaceTime(raceOptions[raceIdx].second, it) }
    } else {
        RunMath.parsePaceToKmh(paceText)?.let { RunMath.roundTenth(it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set FTPace") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !useRace, onClick = { useRace = false }, label = { Text("Threshold pace") })
                    FilterChip(selected = useRace, onClick = { useRace = true }, label = { Text("Race time") })
                }
                if (!useRace) {
                    OutlinedTextField(
                        value = paceText,
                        onValueChange = { paceText = it },
                        label = { Text("Pace per km (m:ss)") },
                        singleLine = true
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        raceOptions.forEachIndexed { i, (label, _) ->
                            FilterChip(selected = raceIdx == i, onClick = { raceIdx = i }, label = { Text(label, fontSize = 12.sp) })
                        }
                    }
                    OutlinedTextField(
                        value = raceTime,
                        onValueChange = { raceTime = it },
                        label = { Text("Finish time (mm:ss or h:mm:ss)") },
                        singleLine = true
                    )
                }
                Text(
                    estimate?.let { "FTPace: ${RunMath.formatPace(it)} • ${RunMath.formatSpeed(it)}" } ?: "Enter a valid value",
                    fontWeight = FontWeight.Bold,
                    color = if (estimate != null) Color(0xFF16A34A) else Color.Gray
                )
                if (useRace) Text("Estimated with Riegel's model as the pace you could hold for ~60 min.", fontSize = 11.sp, color = Color.Gray)
            }
        },
        confirmButton = {
            Button(
                enabled = estimate != null,
                onClick = { estimate?.let { onSave(it, if (useRace) "${raceOptions[raceIdx].first} race estimate" else "Manual") } }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun RunWorkoutBuilderDialog(
    initial: RunWorkout,
    ftPaceKmh: Float,
    maxSpeedKmh: Float,
    onDismiss: () -> Unit,
    onSave: (RunWorkout) -> Unit
) {
    var title by remember { mutableStateOf(initial.title) }
    val blocks = remember { mutableStateListOf<RunBlock>().apply { addAll(initial.blocks) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Run Builder") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                RunProfileChart(
                    blocks = blocks.toList(),
                    ftPaceKmh = ftPaceKmh,
                    maxSpeedKmh = maxSpeedKmh,
                    modifier = Modifier.fillMaxWidth().height(60.dp)
                )
                val totalMin = blocks.sumOf { it.estimatedDurationSec(ftPaceKmh) } / 60
                Text("~$totalMin min • ${blocks.size} blocks", fontSize = 12.sp, color = Color.Gray)
                blocks.forEachIndexed { idx, b ->
                    BlockEditor(
                        index = idx,
                        block = b,
                        ftPaceKmh = ftPaceKmh,
                        maxSpeedKmh = maxSpeedKmh,
                        onChange = { blocks[idx] = it },
                        onDelete = if (blocks.size > 1) ({ blocks.removeAt(idx) }) else null
                    )
                }
                TextButton(onClick = {
                    blocks.add(RunBlock(label = "Block ${blocks.size + 1}", durationSec = 300, startPct = PaceZone.Z2.representativePct))
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Add block")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = blocks.isNotEmpty() && title.isNotBlank(),
                onClick = {
                    onSave(initial.copy(title = title.trim(), blocks = blocks.toList(), category = "Custom", isCustom = true))
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun BlockEditor(
    index: Int,
    block: RunBlock,
    ftPaceKmh: Float,
    maxSpeedKmh: Float,
    onChange: (RunBlock) -> Unit,
    onDelete: (() -> Unit)?
) {
    val zone = PaceZone.forPercent(block.startPct)
    Surface(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, zone.color),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = block.label,
                    onValueChange = { onChange(block.copy(label = it)) },
                    label = { Text("Block ${index + 1}") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = "Delete block") }
                }
            }
            // Type
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(RunBlockType.WARMUP, RunBlockType.STEADY, RunBlockType.WORK, RunBlockType.RECOVERY, RunBlockType.COOLDOWN).forEach { t ->
                    FilterChip(
                        selected = block.type == t,
                        onClick = { onChange(block.copy(type = t)) },
                        label = { Text(t.label.take(4), fontSize = 10.sp) }
                    )
                }
            }
            // Duration: time or distance
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = !block.isDistanceBased,
                    onClick = { onChange(block.copy(distanceMeters = 0, durationSec = block.durationSec.coerceAtLeast(60))) },
                    label = { Text("Time") }
                )
                FilterChip(
                    selected = block.isDistanceBased,
                    onClick = { onChange(block.copy(distanceMeters = if (block.isDistanceBased) block.distanceMeters else 1000)) },
                    label = { Text("Distance") }
                )
            }
            if (block.isDistanceBased) {
                Text("Distance: ${block.distanceMeters} m", fontSize = 12.sp)
                Slider(
                    value = block.distanceMeters.toFloat(),
                    onValueChange = { onChange(block.copy(distanceMeters = ((it / 100).roundToInt() * 100).coerceAtLeast(100))) },
                    valueRange = 100f..10_000f
                )
            } else {
                val mins = block.durationSec / 60
                val secs = block.durationSec % 60
                Text("Duration: ${mins}m ${secs}s", fontSize = 12.sp)
                Slider(
                    value = mins.toFloat(),
                    onValueChange = { onChange(block.copy(durationSec = (it.roundToInt() * 60 + secs).coerceAtLeast(10))) },
                    valueRange = 0f..60f
                )
                Slider(
                    value = secs.toFloat(),
                    onValueChange = { onChange(block.copy(durationSec = (mins * 60 + (it / 5).roundToInt() * 5).coerceAtLeast(10))) },
                    valueRange = 0f..55f
                )
            }
            // Target zone
            Text("Target zone", fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                PaceZone.entries.forEach { z ->
                    FilterChip(
                        selected = zone == z,
                        onClick = { onChange(block.copy(startPct = z.representativePct, endPct = z.representativePct)) },
                        label = { Text(z.short, fontSize = 10.sp) }
                    )
                }
            }
            val startKmh = RunMath.clampSpeed(block.baseSpeedAt(0f, ftPaceKmh), maxSpeedKmh)
            val endKmh = RunMath.clampSpeed(block.baseSpeedAt(1f, ftPaceKmh), maxSpeedKmh)
            Text(
                "Start ${block.startPct}% • ${f1(startKmh)} km/h • ${RunMath.formatPace(startKmh)}",
                fontSize = 12.sp
            )
            Slider(
                value = block.startPct.toFloat(),
                onValueChange = {
                    val pct = it.roundToInt()
                    val ramp = block.endPct != block.startPct
                    onChange(block.copy(startPct = pct, endPct = if (ramp) block.endPct else pct))
                },
                valueRange = 50f..135f
            )
            Text("Ramp to ${block.endPct}% • ${f1(endKmh)} km/h", fontSize = 12.sp)
            Slider(
                value = block.endPct.toFloat(),
                onValueChange = { onChange(block.copy(endPct = it.roundToInt())) },
                valueRange = 50f..135f
            )
            // Incline
            Text("Incline: Level ${block.inclineLevel} → ${block.endInclineLevel}", fontSize = 12.sp)
            Slider(
                value = block.inclineLevel.toFloat(),
                onValueChange = {
                    val lvl = it.roundToInt()
                    val ramp = block.endInclineLevel != block.inclineLevel
                    onChange(block.copy(inclineLevel = lvl, endInclineLevel = if (ramp) block.endInclineLevel else lvl))
                },
                valueRange = 0f..Xv9Limits.MAX_INCLINE_LEVEL.toFloat(),
                steps = Xv9Limits.MAX_INCLINE_LEVEL - 1
            )
            Slider(
                value = block.endInclineLevel.toFloat(),
                onValueChange = { onChange(block.copy(endInclineLevel = it.roundToInt())) },
                valueRange = 0f..Xv9Limits.MAX_INCLINE_LEVEL.toFloat(),
                steps = Xv9Limits.MAX_INCLINE_LEVEL - 1
            )
        }
    }
}
