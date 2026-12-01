package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ble.BleUiState
import com.example.running.PaceZone
import com.example.running.RunHistoryEntry
import com.example.running.RunMath
import com.example.running.RunWorkout
import com.example.running.RunWorkoutPresets
import com.example.running.RunnerProfile
import com.example.ui.components.ManualFtPaceDialog
import com.example.ui.components.RampTestSetupDialog
import com.example.ui.components.RunProfileChart
import com.example.ui.components.RunWorkoutBuilderDialog
import com.example.ui.components.ThresholdTestSetupDialog
import com.example.ui.components.newCustomRunWorkout
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.SunGold
import com.example.ui.theme.VoltLime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val Muted = Color(0xFF94A3B8)
private val CardBorder = Color(0x33FFFFFF)

@Composable
fun RunHubScreen(
    profile: RunnerProfile,
    customWorkouts: List<RunWorkout>,
    history: List<RunHistoryEntry>,
    bleState: BleUiState,
    isTreadmillConnected: Boolean,
    onOpenBleSheet: () -> Unit,
    onUpdateProfile: (RunnerProfile) -> Unit,
    onSetFtPace: (Float, String) -> Unit,
    onStartFreeRun: () -> Unit,
    onStartRampTest: (Float) -> Unit,
    onStartThresholdTest: (Float) -> Unit,
    onStartWorkout: (RunWorkout) -> Unit,
    onSaveCustomWorkout: (RunWorkout) -> Unit,
    onDeleteCustomWorkout: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    var showRampDialog by remember { mutableStateOf(false) }
    var showThresholdDialog by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var editingWorkout by remember { mutableStateOf<RunWorkout?>(null) }
    var pendingStart by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var confirmClearHistory by remember { mutableStateOf(false) }

    val usingTreadmill = isTreadmillConnected && !profile.forceSimulator
    // Every launch on a real belt goes through a safety confirmation first
    val guardedStart: (String, () -> Unit) -> Unit = { title, action ->
        if (usingTreadmill) pendingStart = title to action else action()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeaderCard(
                    bleState = bleState,
                    isTreadmillConnected = isTreadmillConnected,
                    forceSimulator = profile.forceSimulator,
                    onOpenBleSheet = onOpenBleSheet,
                    onStartFreeRun = { guardedStart("Free Run", onStartFreeRun) }
                )
            }
            item {
                FtPaceCard(
                    profile = profile,
                    onRampTest = { showRampDialog = true },
                    onThresholdTest = { showThresholdDialog = true },
                    onManual = { showManualDialog = true }
                )
            }
            item { SettingsCard(profile = profile, onUpdateProfile = onUpdateProfile) }

            item {
                SectionTitle(
                    title = "WORKOUT LIBRARY",
                    action = "Build Custom",
                    onAction = { editingWorkout = newCustomRunWorkout() }
                )
            }
            items(customWorkouts, key = { "c_${it.id}" }) { w ->
                RunWorkoutCard(
                    workout = w,
                    ftPaceKmh = profile.ftPaceKmh,
                    maxSpeedKmh = profile.safeMaxSpeedKmh,
                    onStart = { guardedStart(w.title) { onStartWorkout(w) } },
                    onEdit = { editingWorkout = w },
                    onDelete = { onDeleteCustomWorkout(w.id) }
                )
            }
            items(RunWorkoutPresets.ALL, key = { "p_${it.id}" }) { w ->
                RunWorkoutCard(
                    workout = w,
                    ftPaceKmh = profile.ftPaceKmh,
                    maxSpeedKmh = profile.safeMaxSpeedKmh,
                    onStart = { guardedStart(w.title) { onStartWorkout(w) } },
                    onEdit = { editingWorkout = w.copy(id = "custom_${System.currentTimeMillis()}", title = "${w.title} (Copy)", isCustom = true) },
                    onDelete = null
                )
            }

            item {
                SectionTitle(
                    title = "RUN HISTORY",
                    action = if (history.isNotEmpty()) "Clear" else null,
                    onAction = { confirmClearHistory = true }
                )
            }
            if (history.isEmpty()) {
                item {
                    Text(
                        "No runs yet — finish a run of 1+ minute to see your summary here.",
                        color = Muted,
                        fontSize = 12.sp,
                        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
                    )
                }
            }
            items(history, key = { "h_${it.id}" }) { h -> HistoryRow(h, profile.ftPaceKmh) }
        }
    }

    if (showRampDialog) {
        RampTestSetupDialog(
            initialBaselineKmh = profile.rampBaselineKmh,
            multiplier = profile.rampMultiplier,
            maxSpeedKmh = profile.safeMaxSpeedKmh,
            onDismiss = { showRampDialog = false },
            onStart = { baseline ->
                showRampDialog = false
                guardedStart("FTPace Ramp Test") { onStartRampTest(baseline) }
            }
        )
    }
    if (showThresholdDialog) {
        ThresholdTestSetupDialog(
            initialStartKmh = profile.thresholdTestStartKmh,
            maxSpeedKmh = profile.safeMaxSpeedKmh,
            onDismiss = { showThresholdDialog = false },
            onStart = { start ->
                showThresholdDialog = false
                guardedStart("20-Minute Threshold Test") { onStartThresholdTest(start) }
            }
        )
    }
    if (showManualDialog) {
        ManualFtPaceDialog(
            currentFtPaceKmh = profile.ftPaceKmh,
            onDismiss = { showManualDialog = false },
            onSave = { kmh, source ->
                showManualDialog = false
                onSetFtPace(kmh, source)
            }
        )
    }
    editingWorkout?.let { w ->
        RunWorkoutBuilderDialog(
            initial = w,
            ftPaceKmh = profile.ftPaceKmh,
            maxSpeedKmh = profile.safeMaxSpeedKmh,
            onDismiss = { editingWorkout = null },
            onSave = { saved ->
                editingWorkout = null
                onSaveCustomWorkout(saved)
            }
        )
    }
    pendingStart?.let { (title, action) ->
        AlertDialog(
            onDismissRequest = { pendingStart = null },
            title = { Text("Start \"$title\" on the treadmill?") },
            text = {
                Text(
                    "• Clip the safety key to your clothing.\n" +
                        "• Straddle the belt on the side rails.\n" +
                        "• The belt starts after a 3-second countdown and ramps up gently.\n" +
                        "• Pressing console buttons or pulling the key pauses auto-control instantly."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingStart = null
                        action()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VoltLime, contentColor = InkNavy),
                    modifier = Modifier.testTag("run_confirm_start")
                ) { Text("I'm ready — Start", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { pendingStart = null }) { Text("Cancel") } }
        )
    }
    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("Clear run history?") },
            text = { Text("This deletes all saved run summaries on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearHistory = false
                    onClearHistory()
                }) { Text("Clear", color = CoralClimb) }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun DarkCard(border: Color = CardBorder, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, border),
        colors = CardDefaults.cardColors(containerColor = InkNavy),
        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
    ) { content() }
}

@Composable
private fun HeaderCard(
    bleState: BleUiState,
    isTreadmillConnected: Boolean,
    forceSimulator: Boolean,
    onOpenBleSheet: () -> Unit,
    onStartFreeRun: () -> Unit
) {
    DarkCard(border = MintSprint) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("TREADMILL RUN MODE", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MintSprint)
                    Text("Run & Pace Training", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onOpenBleSheet) {
                    Icon(
                        if (isTreadmillConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                        contentDescription = "Connect treadmill",
                        tint = if (isTreadmillConnected) MintSprint else Muted
                    )
                }
            }
            val (statusText, statusColor) = when {
                isTreadmillConnected && forceSimulator -> "Treadmill connected — Simulator forced ON (belt won't move)" to SunGold
                isTreadmillConnected -> "${bleState.connectedDeviceName ?: "Treadmill"} ready • FTMS speed & incline control" to MintSprint
                else -> "No treadmill connected — sessions run in Simulator Mode" to SunGold
            }
            Surface(color = Color(0xFF1C2434), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(statusText, color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(10.dp))
            }
            if (!isTreadmillConnected) {
                Text(
                    "Tap the Bluetooth icon and pick your XV9 bridge (FTMS 0x1826). It connects in the trainer slot.",
                    color = Muted, fontSize = 11.sp
                )
            }
            Button(
                onClick = onStartFreeRun,
                colors = ButtonDefaults.buttonColors(containerColor = VoltLime, contentColor = InkNavy),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_free_run_button")
            ) {
                Icon(Icons.Rounded.DirectionsRun, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Start Free Run", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FtPaceCard(
    profile: RunnerProfile,
    onRampTest: () -> Unit,
    onThresholdTest: () -> Unit,
    onManual: () -> Unit
) {
    DarkCard(border = SkyCyan.copy(alpha = 0.7f)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("FUNCTIONAL THRESHOLD PACE", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = SkyCyan)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(RunMath.formatPace(profile.ftPaceKmh), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Color.White)
                Text(RunMath.formatSpeed(profile.ftPaceKmh), fontFamily = JetBrainsMonoFontFamily, fontSize = 15.sp, color = SkyCyan, modifier = Modifier.padding(bottom = 4.dp))
            }
            val updated = if (profile.ftPaceUpdatedAtMs > 0) {
                " • " + SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(profile.ftPaceUpdatedAtMs))
            } else ""
            Text("Source: ${profile.ftPaceSource}$updated", color = Muted, fontSize = 11.sp)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SmallActionButton("Ramp Test", Icons.Rounded.Speed, VoltLime, InkNavy, Modifier.weight(1f).testTag("run_ramp_test_button"), onRampTest)
                SmallActionButton("20-Min Test", Icons.Rounded.Timer, Color(0xFF475569), Color.White, Modifier.weight(1f).testTag("run_threshold_test_button"), onThresholdTest)
                SmallActionButton("Manual", Icons.Rounded.Edit, Color(0xFF475569), Color.White, Modifier.weight(1f).testTag("run_manual_ftpace_button"), onManual)
            }

            // Zones table
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("ZONE", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.6f))
                    Text("% FTP", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f))
                    Text("PACE /km", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.3f))
                    Text("km/h", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
                }
                RunMath.zonesFor(profile.ftPaceKmh, profile.safeMaxSpeedKmh).forEach { r ->
                    val pctText = when {
                        r.zone.lowPct <= 0 -> "<${r.zone.highPct}%"
                        r.zone.highPct >= 999 -> ">${r.zone.lowPct}%"
                        else -> "${r.zone.lowPct}–${r.zone.highPct}%"
                    }
                    val paceText = when {
                        r.lowKmh == null -> "> ${RunMath.formatPace(r.highKmh!!, false)}"
                        r.highKmh == null -> "< ${RunMath.formatPace(r.lowKmh, false)}"
                        else -> "${RunMath.formatPace(r.highKmh, false)}–${RunMath.formatPace(r.lowKmh, false)}"
                    }
                    val speedText = when {
                        r.lowKmh == null -> "< %.1f".format(Locale.US, r.highKmh!!)
                        r.highKmh == null -> "> %.1f".format(Locale.US, r.lowKmh)
                        else -> "%.1f–%.1f".format(Locale.US, r.lowKmh, r.highKmh)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(modifier = Modifier.weight(1.6f), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(r.zone.color))
                            Spacer(Modifier.width(6.dp))
                            Text(r.zone.label, color = Color.White, fontSize = 11.sp, maxLines = 1)
                        }
                        Text(pctText, color = Muted, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily, modifier = Modifier.weight(0.9f))
                        Text(paceText, color = Color.White, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily, modifier = Modifier.weight(1.3f))
                        Text(speedText, color = r.zone.color, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily, modifier = Modifier.weight(1.1f))
                    }
                }
                Text("Speeds are clamped to the XV9's 1.0–${"%.1f".format(Locale.US, profile.safeMaxSpeedKmh)} km/h range.", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun SmallActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    container: Color,
    content: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        modifier = modifier.height(42.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun SettingsCard(profile: RunnerProfile, onUpdateProfile: (RunnerProfile) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    DarkCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = SunGold)
                Spacer(Modifier.width(8.dp))
                Text("Run Settings", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide" else "Show", color = SkyCyan) }
            }
            if (expanded) {
                SettingSwitch("Outdoor baseline (Level 1 on flat blocks)", profile.outdoorBaselineEnabled) {
                    onUpdateProfile(profile.copy(outdoorBaselineEnabled = it))
                }
                SettingSwitch("Lock Effort (GAP) by default", profile.gapEffortLockDefault) {
                    onUpdateProfile(profile.copy(gapEffortLockDefault = it))
                }
                SettingSwitch("Simulator Mode (don't drive the belt)", profile.forceSimulator) {
                    onUpdateProfile(profile.copy(forceSimulator = it))
                }
                SettingSwitch("Audio beeps for changes", profile.cueSoundEnabled) {
                    onUpdateProfile(profile.copy(cueSoundEnabled = it))
                }
                SettingSwitch("Vibrate for changes", profile.cueVibrationEnabled) {
                    onUpdateProfile(profile.copy(cueVibrationEnabled = it))
                }
                var maxSpeed by remember(profile.maxSpeedKmh) { mutableStateOf(profile.maxSpeedKmh) }
                Text("Max belt speed cap: ${"%.1f".format(Locale.US, maxSpeed)} km/h", color = Color.White, fontSize = 12.sp)
                Slider(
                    value = maxSpeed,
                    onValueChange = { maxSpeed = (it * 2).roundToInt() / 2f },
                    onValueChangeFinished = { onUpdateProfile(profile.copy(maxSpeedKmh = maxSpeed)) },
                    valueRange = 6f..16f,
                    colors = SliderDefaults.colors(thumbColor = CoralClimb, activeTrackColor = CoralClimb)
                )
                var mult by remember(profile.rampMultiplier) { mutableStateOf(profile.rampMultiplier) }
                Text("Ramp Test multiplier: ${(mult * 100).roundToInt()}% of best minute", color = Color.White, fontSize = 12.sp)
                Slider(
                    value = mult,
                    onValueChange = { mult = (it * 100).roundToInt() / 100f },
                    onValueChangeFinished = { onUpdateProfile(profile.copy(rampMultiplier = mult)) },
                    valueRange = 0.70f..0.85f,
                    colors = SliderDefaults.colors(thumbColor = SkyCyan, activeTrackColor = SkyCyan)
                )
            }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MintSprint, checkedThumbColor = InkNavy)
        )
    }
}

@Composable
private fun SectionTitle(title: String, action: String?, onAction: () -> Unit) {
    Row(
        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Muted, modifier = Modifier.weight(1f))
        if (action != null) {
            TextButton(onClick = onAction) {
                if (action.startsWith("Build")) Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(action, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RunWorkoutCard(
    workout: RunWorkout,
    ftPaceKmh: Float,
    maxSpeedKmh: Float,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: (() -> Unit)?
) {
    DarkCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(workout.title, color = Color.White, fontWeight = FontWeight.Bold)
                    val mins = (workout.estimatedDurationSec(ftPaceKmh) / 60f).roundToInt()
                    val km = workout.estimatedDistanceMeters(ftPaceKmh) / 1000f
                    val climb = workout.estimatedClimbMeters(ftPaceKmh).roundToInt()
                    Text(
                        "${workout.category.uppercase()} • ~$mins min • ~${"%.1f".format(Locale.US, km)} km • ▲${climb}m",
                        color = Muted, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = if (workout.isCustom) "Edit" else "Copy & edit", tint = Muted)
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = CoralClimb) }
                }
            }
            if (workout.description.isNotBlank()) Text(workout.description, color = Color(0xFFCBD5E1), fontSize = 12.sp)
            RunProfileChart(
                blocks = workout.blocks,
                ftPaceKmh = ftPaceKmh,
                maxSpeedKmh = maxSpeedKmh,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            )
            Button(
                onClick = onStart,
                colors = ButtonDefaults.buttonColors(containerColor = MintSprint, contentColor = InkNavy),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(42.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Start Run", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HistoryRow(h: RunHistoryEntry, ftPaceKmh: Float) {
    DarkCard {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(h.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(
                        SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault()).format(Date(h.timestampMs)),
                        color = Muted, fontSize = 10.sp
                    )
                }
                h.testFtPaceKmh?.let {
                    Surface(color = SkyCyan, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            "FTPace ${RunMath.formatPace(it, false)}",
                            color = InkNavy, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                "${RunMath.formatDuration(h.durationSec)} • ${"%.2f".format(Locale.US, h.distanceM / 1000f)} km • " +
                    "${RunMath.formatPace(h.avgSpeedKmh)} • GAP ${RunMath.formatPace(h.avgGapKmh, false)} • ▲${h.elevationGainM.roundToInt()}m" +
                    if (h.avgHrBpm > 0) " • ${h.avgHrBpm} bpm" else "",
                color = Color(0xFFCBD5E1), fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily
            )
            ZoneDistributionBar(h.zoneSeconds, Modifier.fillMaxWidth().height(8.dp))
        }
    }
}

@Composable
fun ZoneDistributionBar(zoneSeconds: List<Int>, modifier: Modifier = Modifier) {
    val total = zoneSeconds.sum()
    Row(modifier = modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF1C2434))) {
        if (total > 0) {
            zoneSeconds.forEachIndexed { i, sec ->
                if (sec > 0) {
                    Box(
                        Modifier
                            .weight(sec.toFloat())
                            .fillMaxSize()
                            .background(PaceZone.entries[i].color)
                    )
                }
            }
        }
    }
}
