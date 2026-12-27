package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ble.BleConnectionState
import com.example.ble.BleUiState
import com.example.game.RampTestState
import com.example.ui.ManualPedalInput
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SunGold
import com.example.ui.theme.VoltLime
import kotlin.math.roundToInt

@Composable
fun RampTestScreen(
    state: RampTestState,
    bleState: BleUiState,
    manualInput: ManualPedalInput,
    onManualEffortChange: (Int) -> Unit,
    onTogglePause: () -> Unit = {},
    onFinishNow: () -> Unit,
    onSaveFtpAndExit: (Int) -> Unit,
    onDiscardAndExit: () -> Unit
) {
    BackHandler {
        if (state.isFinished) {
            onDiscardAndExit()
        } else if (!state.isPaused) {
            onTogglePause()
        }
    }

    val isBleConnected = bleState.connectionState == BleConnectionState.CONNECTED

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(InkNavy)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (state.isFinished) onDiscardAndExit() else if (!state.isPaused) onTogglePause()
                        },
                        modifier = Modifier.testTag("ramp_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Pause or exit ramp test",
                            tint = Color.White
                        )
                    }
                    Column {
                        Text(
                            text = "FTP Ramp Test",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = if (isBleConnected) "FTMS ERG Mode • +20W / min" else "Manual ERG Preview • +20W / min",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF9AA8C4)
                        )
                    }
                }

                Surface(
                    color = if (isBleConnected) MintSprint.copy(alpha = 0.2f) else VoltLime.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (isBleConnected) "ERG ${state.targetWatts}W" else "STEP ${state.stepNumber}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (isBleConnected) MintSprint else VoltLime,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (state.isFinished) {
                RampResultCard(
                    state = state,
                    onSaveFtp = { onSaveFtpAndExit(state.calculatedFtpWatts) },
                    onDiscard = onDiscardAndExit
                )
            } else {
                // Active Ramp Test Telemetry Card
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(2.dp, VoltLime),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D2331)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "TARGET POWER",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF9AA8C4)
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${state.targetWatts}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 56.sp,
                                    color = VoltLime
                                )
                                Text(
                                    text = "W",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp,
                                    color = Color(0xFF9AA8C4),
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }

                            LinearProgressIndicator(
                                progress = { (60 - state.stepSecondsRemaining) / 60f },
                                color = VoltLime,
                                trackColor = Color(0x33FFFFFF),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                            )

                            Text(
                                text = state.statusNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFDDE6FA)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                RampMetric("LIVE PWR", "${state.liveWatts} W", CobaltBlue)
                                RampMetric("CADENCE", "${state.liveCadenceRpm} RPM", Color.White)
                                RampMetric(
                                    "HEART RATE",
                                    if (state.liveHrBpm > 0) "${state.liveHrBpm} BPM" else "--",
                                    CoralClimb
                                )
                            }
                        }
                    }

                    // Step Ladder Ribbon
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1D2331))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        val visibleSteps = (0..11).map { 100 + it * 20 }
                        visibleSteps.forEach { stepW ->
                            val reached = stepW <= state.targetWatts
                            val isCurrent = stepW == state.targetWatts
                            val heightFrac = ((stepW - 80) / 260f).coerceIn(0.25f, 1f)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((36 * heightFrac).dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        when {
                                            isCurrent -> VoltLime
                                            reached -> CobaltBlue
                                            else -> Color(0x28FFFFFF)
                                        }
                                    )
                            )
                        }
                    }

                    if (!isBleConnected) {
                        Surface(
                            color = Color(0xFF1D2331),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text(
                                    text = "Simulated Pedal Power: ${manualInput.targetPowerWatts} W",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB5C2DC)
                                )
                                Slider(
                                    value = manualInput.targetPowerWatts.toFloat(),
                                    onValueChange = { onManualEffortChange(it.roundToInt()) },
                                    valueRange = 80f..450f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = VoltLime,
                                        activeTrackColor = VoltLime,
                                        inactiveTrackColor = Color(0x33FFFFFF)
                                    )
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onFinishNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralClimb,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("finish_ramp_button")
                ) {
                    Icon(Icons.Rounded.Flag, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Reached Exhaustion — Calculate FTP", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (state.isPaused && !state.isFinished) {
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
                        .testTag("ramp_pause_overlay")
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Ramp Test Paused",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Step ${state.stepNumber} • ${state.targetWatts} W target",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = Color(0xFF9AA8C4)
                        )
                        Button(
                            onClick = onTogglePause,
                            colors = ButtonDefaults.buttonColors(containerColor = VoltLime, contentColor = InkNavy),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ramp_resume_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Resume Ramp Test", fontWeight = FontWeight.Bold)
                        }
                        if (state.elapsedSeconds >= 60) {
                            Button(
                                onClick = onFinishNow,
                                colors = ButtonDefaults.buttonColors(containerColor = CoralClimb, contentColor = Color.White),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("End & Calculate FTP", fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(
                            onClick = onDiscardAndExit,
                            border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ramp_discard_exit_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Discard & Exit to Paddock", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RampMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF9AA8C4)
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = color
        )
    }
}

@Composable
private fun RampResultCard(
    state: RampTestState,
    onSaveFtp: () -> Unit,
    onDiscard: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(2.dp, MintSprint),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D2331)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MintSprint,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "FTP Calculated",
                        tint = InkNavy,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Text(
                text = "Your New FTP",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            Text(
                text = "${state.calculatedFtpWatts} W",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 48.sp,
                color = VoltLime
            )
            Text(
                text = "Calculated at 75% of your ${state.best1MinAvgWatts} W peak 1-minute power. CPU opponents will scale to challenge you at this FTP.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB5C2DC)
            )

            if (state.peakHrBpm > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = CoralClimb,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Peak Heart Rate: ${state.peakHrBpm} BPM",
                        fontFamily = JetBrainsMonoFontFamily,
                        color = Color.White,
                        fontSize = 13.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDiscard,
                    border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Text("Discard", color = Color.White)
                }
                Button(
                    onClick = onSaveFtp,
                    colors = ButtonDefaults.buttonColors(containerColor = VoltLime, contentColor = InkNavy),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_ftp_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save & Scale Rivals", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
