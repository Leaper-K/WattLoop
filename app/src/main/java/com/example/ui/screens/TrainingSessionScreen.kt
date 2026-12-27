package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ble.BleConnectionState
import com.example.ble.BleUiState
import com.example.training.TrainingSessionState
import com.example.training.TrainingZones
import com.example.ui.ManualPedalInput
import com.example.ui.components.WorkoutProfileChart
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.VoltLime
import kotlin.math.roundToInt

@Composable
fun TrainingSessionScreen(
    state: TrainingSessionState,
    bleState: BleUiState,
    manualInput: ManualPedalInput,
    isStravaConnected: Boolean,
    isStravaUploading: Boolean,
    isStravaUploaded: Boolean,
    stravaUploadFeedback: String?,
    onManualEffortChange: (Int) -> Unit,
    onAdjustBias: (Int) -> Unit,
    onAdjustManualResistance: (Float) -> Unit = {},
    onToggleErg: () -> Unit,
    onSkipBlock: () -> Unit,
    onTogglePause: () -> Unit,
    onFinishEarly: () -> Unit,
    onOpenBleSheet: () -> Unit,
    onOpenMusicPlayer: () -> Unit = {},
    onUploadToStrava: () -> Unit,
    onExit: () -> Unit
) {
    BackHandler {
        if (state.isFinished) {
            onExit()
        } else if (!state.isPaused) {
            onTogglePause()
        }
    }

    val isPowerSensorConnected = bleState.connectionState == BleConnectionState.CONNECTED ||
        bleState.auxConnectionState == BleConnectionState.CONNECTED
    val isAnySensorConnected = isPowerSensorConnected || bleState.hrmConnectionState == BleConnectionState.CONNECTED
    val zoneColor = TrainingZones.zoneColor(state.targetPercentFtp)
    val zoneLabel = TrainingZones.zoneName(state.targetPercentFtp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E131F))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = {
                            if (state.isFinished) onExit() else if (!state.isPaused) onTogglePause()
                        },
                        modifier = Modifier.testTag("training_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Pause or exit workout", tint = Color.White)
                    }
                    Column {
                        Text(
                            text = state.workout.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Elapsed ${TrainingZones.formatDuration(state.elapsedSeconds)} • Left ${TrainingZones.formatDuration(state.totalRemainingSeconds)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenMusicPlayer) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = "Open music player",
                            tint = SkyCyan
                        )
                    }
                    IconButton(onClick = onOpenBleSheet) {
                        Icon(
                            imageVector = if (isAnySensorConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                            contentDescription = "Manage BLE sensors",
                            tint = if (isAnySensorConnected) MintSprint else Color(0xFF94A3B8)
                        )
                    }
                }
            }

            // Full Workout Profile Chart with Live Cursor
            WorkoutProfileChart(
                blocks = state.workout.blocks,
                progressFraction = state.overallProgress,
                activeBlockIndex = state.currentBlockIndex,
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .height(68.dp)
            )

            // Current Block & Target Power Hero Card
            Surface(
                color = InkNavy,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(2.dp, zoneColor),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(color = zoneColor, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = zoneLabel.uppercase(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = InkNavy,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "BLOCK ${state.currentBlockIndex + 1}/${state.workout.blocks.size}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }

                    Text(
                        text = state.currentBlock?.label ?: "Workout Complete",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )

                    // Block Countdown
                    Text(
                        text = TrainingZones.formatDuration(state.blockRemainingSeconds),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 38.sp,
                        color = zoneColor,
                        modifier = Modifier.testTag("training_block_countdown")
                    )

                    // Target vs Live Power Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (state.isErgEnabled) {
                                    "ERG TARGET (${state.ergBiasPercent}%)"
                                } else {
                                    "MANUAL RESIST (LVL ${state.manualResistanceLevel.roundToInt()})"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF94A3B8)
                            )
                            Text(
                                text = "${state.targetWatts} W",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 28.sp,
                                color = VoltLime
                            )
                            if (bleState.connectionState == BleConnectionState.CONNECTED) {
                                Text(
                                    text = when {
                                        state.isErgEnabled && bleState.telemetry.ergLocked -> "FTMS ERG LOCKED"
                                        state.isErgEnabled -> "FTMS ERG SYNCING"
                                        else -> "MANUAL LEVEL ${state.manualResistanceLevel.roundToInt()}/20"
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (state.isErgEnabled) MintSprint else SkyCyan
                                )
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "ACTUAL POWER",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF94A3B8)
                            )
                            Text(
                                text = "${state.liveWatts} W",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 28.sp,
                                color = Color.White
                            )
                        }
                    }

                    // Cadence, Avg Speed, HR, Distance Row
                    Row(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val cadHint = state.currentBlock?.targetCadenceRpm?.let { "/$it" }.orEmpty()
                        TrainingStatPill(
                            label = "CADENCE",
                            value = "${state.liveCadenceRpm}$cadHint",
                            unit = "RPM",
                            accent = SkyCyan,
                            modifier = Modifier.weight(1f)
                        )
                        TrainingStatPill(
                            label = "AVG SPD",
                            value = "%.1f".format(state.avgSpeedKmh),
                            unit = "km/h",
                            accent = VoltLime,
                            modifier = Modifier.weight(1f)
                        )
                        TrainingStatPill(
                            label = "HR",
                            value = if (state.liveHrBpm > 0) "${state.liveHrBpm}" else "--",
                            unit = "BPM",
                            accent = CoralClimb,
                            modifier = Modifier.weight(1f)
                        )
                        TrainingStatPill(
                            label = "DIST",
                            value = "%.2f".format(state.distanceMeters / 1000f),
                            unit = "km",
                            accent = MintSprint,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    state.nextBlock?.let { next ->
                        val nextW = next.targetWattsAt(0, state.ftpWatts, state.ergBiasPercent)
                        Surface(
                            color = Color(0xFF1C2434),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "UP NEXT: ${next.label} • ${TrainingZones.formatDuration(next.durationSec)} @ ${nextW}W (${next.startPercentFtp}% FTP)",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // ERG Controls Card
            if (!state.isFinished) {
                Surface(
                    color = InkNavy,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (state.isErgEnabled) onAdjustBias(-5) else onAdjustManualResistance(-1f)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569), contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(42.dp)
                            ) {
                                Text(
                                    text = if (state.isErgEnabled) "-5% Bias" else "− Resist",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = onToggleErg,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (state.isErgEnabled) VoltLime else Color(0xFF475569),
                                    contentColor = if (state.isErgEnabled) InkNavy else Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1.2f).height(42.dp)
                            ) {
                                Text(
                                    text = if (state.isErgEnabled) "ERG: ON" else "ERG: OFF (L${state.manualResistanceLevel.roundToInt()})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = {
                                    if (state.isErgEnabled) onAdjustBias(+5) else onAdjustManualResistance(+1f)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569), contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(42.dp)
                            ) {
                                Text(
                                    text = if (state.isErgEnabled) "+5% Bias" else "+ Resist",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onTogglePause,
                                colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(42.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (state.isPaused) "Resume" else "Pause",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = onSkipBlock,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569), contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(42.dp)
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Skip",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = onFinishEarly,
                                colors = ButtonDefaults.buttonColors(containerColor = CoralClimb, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(42.dp)
                            ) {
                                Text(
                                    text = "End & Save",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                if (!isPowerSensorConnected) {
                    Surface(
                        color = InkNavy,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("SIM WATTS", fontSize = 11.sp, color = Color(0xFF94A3B8), fontFamily = JetBrainsMonoFontFamily)
                            Slider(
                                value = manualInput.targetPowerWatts.toFloat(),
                                onValueChange = { onManualEffortChange(it.roundToInt()) },
                                valueRange = 0f..450f,
                                colors = SliderDefaults.colors(thumbColor = VoltLime, activeTrackColor = VoltLime),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${manualInput.targetPowerWatts}W",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = VoltLime,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Finished Summary Card + Strava Upload
            if (state.isFinished) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(2.dp, MintSprint),
                    colors = CardDefaults.cardColors(containerColor = InkNavy),
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .testTag("training_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "WORKOUT COMPLETE!",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MintSprint
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            TrainingStatPill("TIME", TrainingZones.formatDuration(state.elapsedSeconds), Color.White)
                            TrainingStatPill("AVG POWER", "${state.avgWatts} W", VoltLime)
                            TrainingStatPill("AVG SPD", "%.1f km/h".format(state.avgSpeedKmh), MintSprint)
                            TrainingStatPill("AVG HR", if (state.avgHrBpm > 0) "${state.avgHrBpm} BPM" else "--", CoralClimb)
                            TrainingStatPill("DIST", "%.2f km".format(state.distanceMeters / 1000f), SkyCyan)
                        }

                        Button(
                            onClick = onUploadToStrava,
                            enabled = !isStravaUploading && !isStravaUploaded,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isStravaUploaded) Color(0xFF334155) else Color(0xFFFC4C02),
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFF334155),
                                disabledContentColor = if (isStravaUploaded) MintSprint else Color(0xFFCBD5E1)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("training_strava_upload_button")
                        ) {
                            Text(
                                text = when {
                                    isStravaUploading -> "Uploading .TCX to Strava..."
                                    isStravaUploaded -> "Uploaded to Strava ✓"
                                    isStravaConnected -> "Upload Workout to Strava (.TCX)"
                                    else -> "Connect & Upload to Strava"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (!stravaUploadFeedback.isNullOrBlank() && !isStravaUploaded) {
                            Text(text = stravaUploadFeedback, color = CoralClimb, fontSize = 11.sp)
                        }

                        OutlinedButton(
                            onClick = onExit,
                            border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Text("Back to Training Hub", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (state.isPaused && !state.isFinished) {
            TrainingPauseOverlay(
                workoutTitle = state.workout.title,
                elapsedFormatted = TrainingZones.formatDuration(state.elapsedSeconds),
                remainingFormatted = TrainingZones.formatDuration(state.totalRemainingSeconds),
                onResume = onTogglePause,
                onFinishAndSave = onFinishEarly,
                onDiscardAndExit = onExit
            )
        }
    }
}

@Composable
private fun TrainingPauseOverlay(
    workoutTitle: String,
    elapsedFormatted: String,
    remainingFormatted: String,
    onResume: () -> Unit,
    onFinishAndSave: () -> Unit,
    onDiscardAndExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB80A0E17)),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.8.dp, VoltLime),
            colors = CardDefaults.cardColors(containerColor = InkNavy.copy(alpha = 0.96f)),
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .padding(24.dp)
                .testTag("training_pause_overlay")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Workout Paused",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "$workoutTitle • $elapsedFormatted elapsed ($remainingFormatted left)",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
                Button(
                    onClick = onResume,
                    colors = ButtonDefaults.buttonColors(containerColor = VoltLime, contentColor = InkNavy),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("training_resume_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Resume Workout", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onFinishAndSave,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralClimb, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("training_finish_from_pause_button")
                ) {
                    Text("End & Save Workout", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onDiscardAndExit,
                    border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("training_discard_exit_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text("Discard & Exit to Hub", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun TrainingStatPill(
    label: String,
    value: String,
    accent: Color,
    unit: String = "",
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF94A3B8),
            maxLines = 1
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
        if (unit.isNotEmpty()) {
            Text(
                text = unit,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8),
                maxLines = 1
            )
        }
    }
}
