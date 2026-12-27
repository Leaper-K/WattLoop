package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ble.BleUiState
import com.example.running.PaceZone
import com.example.running.RunMath
import com.example.running.RunPauseReason
import com.example.running.RunSessionKind
import com.example.running.RunSessionState
import com.example.running.Xv9Limits
import com.example.ui.components.RunProfileChart
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.SunGold
import com.example.ui.theme.VoltLime
import java.util.Locale
import kotlin.math.roundToInt

private val SessionMuted = Color(0xFF94A3B8)
private val ButtonGrey = Color(0xFF475569)

@Composable
fun RunSessionScreen(
    state: RunSessionState,
    bleState: BleUiState,
    isSimulating: Boolean,
    isTreadmillConnected: Boolean,
    testResultSaved: Boolean,
    isStravaConnected: Boolean,
    isStravaUploading: Boolean,
    isStravaUploaded: Boolean,
    stravaUploadFeedback: String?,
    onTogglePause: () -> Unit,
    onResumeAutoControl: () -> Unit,
    onNudgeSpeed: (Float) -> Unit,
    onAdjustBias: (Int) -> Unit,
    onSetIncline: (Int) -> Unit,
    onNudgeIncline: (Int) -> Unit,
    onToggleGapLock: () -> Unit,
    onToggleOutdoorBaseline: () -> Unit,
    onSkipBlock: () -> Unit,
    onRestartBlock: () -> Unit,
    onEndTestEffort: () -> Unit,
    onFinishNow: () -> Unit,
    onSaveTestResult: () -> Unit,
    onUploadToStrava: () -> Unit,
    onOpenBleSheet: () -> Unit,
    onOpenMusicPlayer: () -> Unit,
    onExit: () -> Unit
) {
    var showExitPauseMenu by remember { mutableStateOf(false) }

    BackHandler {
        if (state.isFinished) {
            onExit()
        } else {
            if (!state.isPaused) onTogglePause()
            showExitPauseMenu = true
        }
    }

    // Keep the display awake for the whole run
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val zone = state.targetZone
    val zoneColor = zone.color

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E131F))) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (state.isFinished) {
                            onExit()
                        } else {
                            if (!state.isPaused) onTogglePause()
                            showExitPauseMenu = true
                        }
                    },
                    modifier = Modifier.testTag("run_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Pause or exit run", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(state.workout.title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                    val left = if (state.isOpenEnded) "" else " • Left ${RunMath.formatDuration(state.totalRemainingSec)}"
                    Text(
                        "Elapsed ${RunMath.formatDuration(state.elapsedSec)}$left",
                        fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = SessionMuted
                    )
                }
                Surface(
                    color = if (isSimulating) SunGold else MintSprint,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        if (isSimulating) "SIMULATOR" else "TREADMILL",
                        fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = InkNavy,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                IconButton(onClick = onOpenMusicPlayer) {
                    Icon(Icons.Rounded.LibraryMusic, contentDescription = "Music", tint = SkyCyan)
                }
                IconButton(onClick = onOpenBleSheet) {
                    Icon(
                        if (isTreadmillConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                        contentDescription = "Sensors",
                        tint = if (isTreadmillConnected) MintSprint else SessionMuted
                    )
                }
            }

            // Profile chart
            if (!state.isOpenEnded) {
                RunProfileChart(
                    blocks = state.workout.blocks,
                    ftPaceKmh = state.ftPaceKmh,
                    maxSpeedKmh = state.maxSpeedKmh,
                    progressFraction = state.overallProgress,
                    activeBlockIndex = state.blockIndex,
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().height(88.dp)
                )
            }

            // Start / resume countdown & pause / override banners
            when {
                state.startCountdown > 0 -> Banner(
                    text = if (isSimulating) "Starting in ${state.startCountdown}…" else "Belt starts in ${state.startCountdown}… stand on the side rails",
                    color = VoltLime
                )
                state.isPaused && state.resumeCountdown > 0 -> Banner("Resuming in ${state.resumeCountdown}…", VoltLime)
                state.isPaused -> Banner(
                    text = buildString {
                        append(state.pauseReason.message.ifBlank { "Paused" })
                        if (state.pauseReason == RunPauseReason.SAFETY_KEY) append(" — reinsert the key, then tap Resume")
                        state.overrideMessage?.let { append("\n$it") }
                    },
                    color = if (state.pauseReason == RunPauseReason.SAFETY_KEY) CoralClimb else SunGold
                )
                state.autoControlSuspended -> {
                    Surface(
                        color = Color(0xFF3B2A12),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, SunGold),
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().testTag("run_override_banner")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(state.overrideMessage ?: "Auto-control paused", color = SunGold, fontWeight = FontWeight.Bold)
                            Text("The workout clock keeps running; the app won't touch speed or incline until you hand control back.", color = Color(0xFFE2E8F0), fontSize = 12.sp)
                            Button(
                                onClick = onResumeAutoControl,
                                colors = ButtonDefaults.buttonColors(containerColor = SunGold, contentColor = InkNavy),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Resume Auto-Control", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
                state.cue != null -> {
                    val cue = state.cue
                    Surface(
                        color = cue.nextZone.color,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().testTag("run_cue_banner")
                    ) {
                        Text(
                            "${cue.message}  in ${cue.secondsLeft}…",
                            color = InkNavy, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Hero card
            Surface(
                color = InkNavy,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(2.dp, zoneColor),
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = zoneColor, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                zone.label.uppercase(), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold,
                                fontSize = 11.sp, color = InkNavy, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (!state.isOpenEnded) {
                            Text(
                                "BLOCK ${state.blockIndex + 1}/${state.workout.blocks.size}",
                                fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = SessionMuted
                            )
                        }
                    }
                    Text(
                        state.currentBlock?.label ?: "Run Complete",
                        style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold
                    )
                    if (!state.isOpenEnded) {
                        val remaining = state.blockRemainingMeters?.let { "$it m" } ?: RunMath.formatDuration(state.blockRemainingSec)
                        Text(
                            remaining, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 42.sp,
                            color = zoneColor, modifier = Modifier.testTag("run_block_countdown")
                        )
                    } else {
                        Text(
                            "%.2f km".format(Locale.US, state.distanceM / 1000f),
                            fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 42.sp, color = zoneColor
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        BigStat(
                            label = if (state.biasPercent != 0) "TARGET (${signed(state.biasPercent)}%)" else "TARGET",
                            main = RunMath.formatSpeed(state.targetSpeedKmh),
                            sub = RunMath.formatPace(state.targetSpeedKmh),
                            color = VoltLime
                        )
                        BigStat(
                            label = "BELT",
                            main = RunMath.formatSpeed(state.liveSpeedKmh),
                            sub = RunMath.formatPace(state.liveSpeedKmh),
                            color = Color.White
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        SmallStat("INCLINE", "L${state.targetInclineLevel} / ${"%.1f".format(Locale.US, state.liveInclinePercent)}%", SunGold)
                        SmallStat("GAP", RunMath.formatPace(state.liveGapKmh, false), state.liveZone.color)
                        SmallStat("HR", if (state.liveHrBpm > 0) "${state.liveHrBpm}" else "--", CoralClimb)
                        SmallStat("▲ GAIN", "${state.elevationGainM.roundToInt()} m", MintSprint)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        SmallStat("DIST", "%.2f km".format(Locale.US, state.distanceM / 1000f), SkyCyan)
                        SmallStat("AVG PACE", RunMath.formatPace(state.avgSpeedKmh, false), Color.White)
                        SmallStat("AVG GAP", RunMath.formatPace(state.avgGapKmh, false), Color.White)
                    }
                    if (state.kind == RunSessionKind.RAMP_TEST && state.rampBestCompletedKmh > 0f && !state.isFinished) {
                        Text(
                            "Best completed minute: ${RunMath.formatSpeed(state.rampBestCompletedKmh)}",
                            color = SkyCyan, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    if (state.isInThresholdEffort && state.thresholdSamples > 0) {
                        val avg = (state.thresholdSpeedSum / state.thresholdSamples).toFloat()
                        Text(
                            "Effort avg ${RunMath.formatSpeed(avg)} → FTPace ≈ ${RunMath.formatPace(avg * 0.95f)}",
                            color = SkyCyan, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }

            if (!state.isFinished) {
                ControlsCard(
                    state = state,
                    onTogglePause = onTogglePause,
                    onNudgeSpeed = onNudgeSpeed,
                    onAdjustBias = onAdjustBias,
                    onSetIncline = onSetIncline,
                    onNudgeIncline = onNudgeIncline,
                    onToggleGapLock = onToggleGapLock,
                    onToggleOutdoorBaseline = onToggleOutdoorBaseline,
                    onSkipBlock = onSkipBlock,
                    onRestartBlock = onRestartBlock,
                    onEndTestEffort = onEndTestEffort,
                    onFinishNow = onFinishNow
                )
                if (!isSimulating && bleState.telemetry.lastSentHexCommand != "--") {
                    Text(
                        "FTMS → ${bleState.telemetry.lastSentHexCommand}${if (bleState.telemetry.controlGranted) " • control ✓" else ""}",
                        color = SessionMuted, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily
                    )
                }
            } else {
                SummaryCard(
                    state = state,
                    testResultSaved = testResultSaved,
                    isStravaConnected = isStravaConnected,
                    isStravaUploading = isStravaUploading,
                    isStravaUploaded = isStravaUploaded,
                    stravaUploadFeedback = stravaUploadFeedback,
                    onSaveTestResult = onSaveTestResult,
                    onUploadToStrava = onUploadToStrava,
                    onExit = onExit
                )
            }
        }

        if (showExitPauseMenu && !state.isFinished) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB80A0E17)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.8.dp, VoltLime),
                    color = InkNavy.copy(alpha = 0.96f),
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .fillMaxWidth()
                        .padding(24.dp)
                        .testTag("run_pause_overlay")
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Run Paused",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "${state.workout.title} • ${RunMath.formatDuration(state.elapsedSec)} elapsed",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = SessionMuted,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                showExitPauseMenu = false
                                if (state.isPaused && state.resumeCountdown == 0) {
                                    onTogglePause()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VoltLime, contentColor = InkNavy),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("run_resume_from_overlay_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Resume Run", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                showExitPauseMenu = false
                                onFinishNow()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CoralClimb, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("End & Save Run", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                showExitPauseMenu = false
                                onExit()
                            },
                            border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("run_discard_exit_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Discard & Exit to Run Hub", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

private fun signed(v: Int) = if (v > 0) "+$v" else "$v"

@Composable
private fun Banner(text: String, color: Color) {
    Surface(color = color, shape = RoundedCornerShape(14.dp), modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
        Text(
            text, color = InkNavy, fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun BigStat(label: String, main: String, sub: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SessionMuted)
        Text(main, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = color)
        Text(sub, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = color.copy(alpha = 0.8f))
    }
}

@Composable
private fun SmallStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SessionMuted)
        Text(value, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = color)
    }
}

@Composable
private fun RowScope.CtlButton(
    text: String,
    onClick: () -> Unit,
    container: Color = ButtonGrey,
    content: Color = Color.White,
    weight: Float = 1f,
    enabled: Boolean = true,
    tag: String? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        modifier = Modifier.weight(weight).height(46.dp).let { if (tag != null) it.testTag(tag) else it }
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) }
}

@Composable
private fun ControlsCard(
    state: RunSessionState,
    onTogglePause: () -> Unit,
    onNudgeSpeed: (Float) -> Unit,
    onAdjustBias: (Int) -> Unit,
    onSetIncline: (Int) -> Unit,
    onNudgeIncline: (Int) -> Unit,
    onToggleGapLock: () -> Unit,
    onToggleOutdoorBaseline: () -> Unit,
    onSkipBlock: () -> Unit,
    onRestartBlock: () -> Unit,
    onEndTestEffort: () -> Unit,
    onFinishNow: () -> Unit
) {
    Surface(
        color = InkNavy,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Big STOP for tests
            if (state.isInRampSteps || state.isInThresholdEffort) {
                Button(
                    onClick = onEndTestEffort,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralClimb, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(56.dp).testTag("run_end_test_effort")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (state.isInRampSteps) "STOP — I'm done (score & cool down)" else "End effort now (score & cool down)",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Speed / intensity
            if (state.canNudgeSpeed) {
                Text("SPEED", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SessionMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CtlButton("−0.5", { onNudgeSpeed(-0.5f) })
                    CtlButton("−0.1", { onNudgeSpeed(-0.1f) }, tag = "run_speed_down")
                    CtlButton("+0.1", { onNudgeSpeed(0.1f) }, container = VoltLime, content = InkNavy, tag = "run_speed_up")
                    CtlButton("+0.5", { onNudgeSpeed(0.5f) }, container = VoltLime, content = InkNavy)
                }
            } else if (!state.isOpenEnded && state.kind == RunSessionKind.WORKOUT) {
                Text("INTENSITY BIAS ${signed(state.biasPercent)}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SessionMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CtlButton("−2%", { onAdjustBias(-2) }, enabled = state.biasPercent > -10, tag = "run_bias_down")
                    CtlButton("Reset", { onAdjustBias(-state.biasPercent) }, enabled = state.biasPercent != 0)
                    CtlButton("+2%", { onAdjustBias(2) }, container = VoltLime, content = InkNavy, enabled = state.biasPercent < 10, tag = "run_bias_up")
                }
            }

            // Incline
            Text("INCLINE  L${state.targetInclineLevel}${if (state.manualInclineOverride != null) " (manual)" else ""}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SessionMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CtlButton("−1", { onNudgeIncline(-1) }, enabled = state.targetInclineLevel > Xv9Limits.MIN_INCLINE_LEVEL, tag = "run_incline_down")
                CtlButton("+1", { onNudgeIncline(1) }, container = SunGold, content = InkNavy, enabled = state.targetInclineLevel < Xv9Limits.MAX_INCLINE_LEVEL, tag = "run_incline_up")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Xv9Limits.INCLINE_PRESETS.forEach { lvl ->
                    CtlButton(
                        "L$lvl", { onSetIncline(lvl) },
                        container = if (state.targetInclineLevel == lvl) SunGold else Color(0xFF334155),
                        content = if (state.targetInclineLevel == lvl) InkNavy else Color.White
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CtlButton(
                    if (state.gapLock) "GAP Lock: ON" else "GAP Lock: OFF", onToggleGapLock,
                    container = if (state.gapLock) MintSprint else ButtonGrey,
                    content = if (state.gapLock) InkNavy else Color.White,
                    tag = "run_gap_lock"
                )
                CtlButton(
                    if (state.outdoorBaseline) "Outdoor L1: ON" else "Outdoor L1: OFF", onToggleOutdoorBaseline,
                    container = if (state.outdoorBaseline) SkyCyan else ButtonGrey,
                    content = if (state.outdoorBaseline) InkNavy else Color.White
                )
            }

            // Transport
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onTogglePause,
                    colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1.3f).height(50.dp).testTag("run_pause_button")
                ) {
                    Icon(if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when {
                            state.isPaused && state.resumeCountdown > 0 -> "Cancel"
                            state.isPaused -> "Resume"
                            else -> "Pause"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (!state.isOpenEnded) {
                    Button(
                        onClick = onRestartBlock,
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonGrey, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(4.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) { Icon(Icons.Rounded.Replay, contentDescription = "Restart block") }
                    Button(
                        onClick = onSkipBlock,
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonGrey, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(4.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) { Icon(Icons.Rounded.SkipNext, contentDescription = "Skip block") }
                }
                Button(
                    onClick = onFinishNow,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralClimb, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(4.dp),
                    modifier = Modifier.weight(1.2f).height(50.dp).testTag("run_finish_button")
                ) { Text("End & Save", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false) }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    state: RunSessionState,
    testResultSaved: Boolean,
    isStravaConnected: Boolean,
    isStravaUploading: Boolean,
    isStravaUploaded: Boolean,
    stravaUploadFeedback: String?,
    onSaveTestResult: () -> Unit,
    onUploadToStrava: () -> Unit,
    onExit: () -> Unit
) {
    Surface(
        color = InkNavy,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(2.dp, MintSprint),
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().testTag("run_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("RUN COMPLETE!", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MintSprint)

            state.testResult?.let { r ->
                Surface(color = Color(0xFF13263A), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.5.dp, SkyCyan), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("NEW FTPACE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SkyCyan)
                        Text(RunMath.formatPace(r.ftPaceKmh), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Color.White)
                        Text("${RunMath.formatSpeed(r.ftPaceKmh)} • ${r.description}", fontSize = 11.sp, color = SessionMuted, textAlign = TextAlign.Center)
                        val delta = r.ftPaceKmh - state.ftPaceKmh
                        Text(
                            "Previous ${RunMath.formatPace(state.ftPaceKmh)} (${if (delta >= 0) "+" else ""}${"%.1f".format(Locale.US, delta)} km/h)",
                            fontSize = 11.sp, color = if (delta >= 0) MintSprint else CoralClimb
                        )
                        Button(
                            onClick = onSaveTestResult,
                            enabled = !testResultSaved,
                            colors = ButtonDefaults.buttonColors(containerColor = SkyCyan, contentColor = InkNavy),
                            modifier = Modifier.fillMaxWidth().testTag("run_save_ftpace")
                        ) { Text(if (testResultSaved) "Saved to profile ✓" else "Save FTPace & update zones", fontWeight = FontWeight.Bold) }
                    }
                }
            } ?: run {
                if (state.kind == RunSessionKind.RAMP_TEST || state.kind == RunSessionKind.THRESHOLD_TEST) {
                    Text("Not enough test data to calculate FTPace — try again when you're fresh.", color = SunGold, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SmallStat("TIME", RunMath.formatDuration(state.elapsedSec), Color.White)
                SmallStat("DIST", "%.2f km".format(Locale.US, state.distanceM / 1000f), SkyCyan)
                SmallStat("▲ GAIN", "${state.elevationGainM.roundToInt()} m", MintSprint)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SmallStat("AVG PACE", RunMath.formatPace(state.avgSpeedKmh, false), Color.White)
                SmallStat("AVG GAP", RunMath.formatPace(state.avgGapKmh, false), VoltLime)
                SmallStat("AVG HR", if (state.avgHrBpm > 0) "${state.avgHrBpm}" else "--", CoralClimb)
            }

            // Time in zone
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("TIME IN ZONE (GAP)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SessionMuted)
                ZoneDistributionBar(state.zoneSeconds, Modifier.fillMaxWidth().height(10.dp))
                val total = state.zoneSeconds.sum().coerceAtLeast(1)
                PaceZone.entries.forEachIndexed { i, z ->
                    val sec = state.zoneSeconds.getOrElse(i) { 0 }
                    if (sec > 0) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(z.label, color = z.color, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            Text(
                                "${RunMath.formatDuration(sec)}  ${(sec * 100f / total).roundToInt()}%",
                                color = Color.White, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onUploadToStrava,
                enabled = !isStravaUploading && !isStravaUploaded && state.elapsedSec >= 60,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFC4C02), contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_strava_upload")
            ) {
                Text(
                    when {
                        isStravaUploading -> "Uploading run to Strava..."
                        isStravaUploaded -> "Uploaded to Strava ✓"
                        isStravaConnected -> "Upload Run to Strava (.TCX)"
                        else -> "Connect & Upload to Strava"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
            if (!stravaUploadFeedback.isNullOrBlank() && !isStravaUploaded) {
                Text(stravaUploadFeedback, color = CoralClimb, fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = onExit,
                border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) { Text("Back to Run Hub", color = Color.White, fontWeight = FontWeight.Bold) }
        }
    }
}
