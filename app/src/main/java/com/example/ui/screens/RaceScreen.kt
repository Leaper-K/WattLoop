package com.example.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingFlat
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ble.BleConnectionState
import com.example.ble.BleUiState
import com.example.game.RaceCommentary
import com.example.game.RaceEngine
import com.example.game.RaceMode
import com.example.game.RaceSnapshot
import com.example.game.RaceStanding
import com.example.game.VirtualDrivetrain
import com.example.ui.ManualPedalInput
import com.example.ui.components.CircuitMiniMapPreview
import com.example.ui.components.CircuitRaceCanvas
import com.example.ui.components.ElevationRibbonCanvas
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.SunGold
import com.example.ui.theme.VoltLime
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun RaceScreen(
    snapshot: RaceSnapshot,
    bleState: BleUiState,
    manualInput: ManualPedalInput,
    playerFtpWatts: Int,
    leaderboardExpanded: Boolean,
    isAudioEnabled: Boolean = true,
    soundtrackThemeName: String = "1983 Electro Peloton",
    customPlaylistUrl: String = "",
    isStravaConnected: Boolean = false,
    isStravaUploading: Boolean = false,
    isStravaUploaded: Boolean = false,
    stravaUploadFeedback: String? = null,
    onManualEffortChange: (Int) -> Unit,
    onSprintBurst: () -> Unit,
    onToggleLeaderboard: () -> Unit,
    onTogglePause: () -> Unit,
    onTakeScreenshot: () -> Unit = {},
    onToggleVoiceMute: () -> Unit = {},
    onToggleAudio: () -> Unit = {},
    onCycleSoundtrackTheme: () -> Unit = {},
    onOpenMusicPlayer: () -> Unit = {},
    onOpenCyclingPlaylist: (String) -> Unit = {},
    onShiftGearUp: () -> Unit = {},
    onShiftGearDown: () -> Unit = {},
    onToggleSteering: () -> Unit = {},
    onRecenterSteering: () -> Unit = {},
    onUpdateFtpFromTt: (Int) -> Unit = {},
    onOpenBleSheet: () -> Unit,
    onSharePoster: () -> Unit,
    onUploadToStrava: () -> Unit = {},
    onFinishFreeRide: () -> Unit = {},
    onRestartRace: () -> Unit,
    onExitToPaddock: () -> Unit
) {
    BackHandler {
        if (snapshot.isFinished) {
            onExitToPaddock()
        } else if (!snapshot.isPaused) {
            onTogglePause()
        }
        // While already paused, system Back is ignored so an accidental double-swipe
        // never drops the session; the rider chooses Resume or Back to Paddock explicitly.
    }

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val player = snapshot.player
    val isBleConnected = bleState.connectionState == BleConnectionState.CONNECTED
    val isAuxConnected = bleState.auxConnectionState == BleConnectionState.CONNECTED
    val isPowerSensorConnected = isBleConnected || isAuxConnected
    val isAnySensorConnected = isPowerSensorConnected ||
        bleState.hrmConnectionState == BleConnectionState.CONNECTED ||
        bleState.steeringConnectionState == BleConnectionState.CONNECTED
    var showRaceSettings by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-bleed Micro Machines Cartoon Circuit Canvas (3D Chase or Top-Down)
        CircuitRaceCanvas(
            snapshot = snapshot,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Split Top Cockpit HUD (Left & Right Corner Pods flanking the open road ahead)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // LEFT POD: Rank/Mode, Lap & Distance, Elapsed Time
                Surface(
                    color = InkNavy.copy(alpha = 0.84f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, Color(0x3DFFFFFF)),
                    modifier = Modifier.widthIn(max = if (isPortrait) 168.dp else 224.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("top_rank_pill")
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(VoltLime)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (snapshot.raceMode.isFreeRide) {
                                        "FREE RIDE"
                                    } else {
                                        "${ordinalRank(snapshot.playerRank)}/${snapshot.riders.size}"
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = InkNavy
                                )
                            }

                            if (!snapshot.raceMode.isFreeRide) {
                                val pointsOrGapText = when {
                                    snapshot.raceMode.isPointsRace -> "${player.points} PTS"
                                    snapshot.raceMode.isKomChallenge -> "${player.komPoints} KOM"
                                    snapshot.playerRank == 1 -> "LEAD"
                                    else -> {
                                        val leaderDist = snapshot.standings.firstOrNull()?.rider?.distanceMeters ?: player.distanceMeters
                                        val gap = (leaderDist - player.distanceMeters).coerceAtLeast(0f)
                                        "+${gap.roundToInt()}m"
                                    }
                                }
                                val pointsColor = when {
                                    snapshot.raceMode.isPointsRace -> MintSprint
                                    snapshot.raceMode.isKomChallenge -> CoralClimb
                                    snapshot.playerRank == 1 -> VoltLime
                                    else -> Color(0xFFBAC5DB)
                                }
                                Text(
                                    text = pointsOrGapText,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = pointsColor,
                                    maxLines = 1
                                )
                            }
                        }

                        // Line 2: Compact Lap & Distance
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.testTag("rhs_lap_pill")
                        ) {
                            if (snapshot.raceMode.isFreeRide) {
                                Text(
                                    text = "L${snapshot.currentLap} • %.2f KM".format(player.distanceMeters / 1000f),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = MintSprint,
                                    maxLines = 1
                                )
                            } else if (snapshot.totalLaps > 1) {
                                Text(
                                    text = "L${snapshot.currentLap}/${snapshot.totalLaps} • %.2f/%.0fK".format(
                                        player.distanceMeters / 1000f,
                                        snapshot.targetDistanceMeters / 1000f
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            } else {
                                Text(
                                    text = "%.2f / %.1f KM".format(
                                        player.distanceMeters / 1000f,
                                        snapshot.targetDistanceMeters / 1000f
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }

                        // Line 3: Elapsed Timer
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.testTag("race_timer_text")
                        ) {
                            Text(
                                text = "TIME",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF8E9BAF)
                            )
                            Text(
                                text = RaceEngine.formatRaceTime(snapshot.elapsedMs),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color(0xFF7BE8FF)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                // RIGHT POD: Compact Controls Pill + Optional Standings (hidden in Free Ride, collapsed in Portrait)
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        color = InkNavy.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.2.dp, Color(0x3DFFFFFF))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HudControlButton(
                                onClick = onTakeScreenshot,
                                icon = Icons.Rounded.PhotoCamera,
                                contentDescription = "Take screenshot",
                                active = false,
                                activeColor = VoltLime,
                                testTag = "race_screenshot_button"
                            )
                            HudControlButton(
                                onClick = onToggleVoiceMute,
                                icon = if (snapshot.isVoiceMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = if (snapshot.isVoiceMuted) "Unmute voice chat" else "Mute voice chat",
                                active = !snapshot.isVoiceMuted,
                                activeColor = if (snapshot.isVoiceSpeaking) VoltLime else MintSprint,
                                pulsing = snapshot.isVoiceSpeaking,
                                testTag = "voice_mic_toggle"
                            )
                            HudControlButton(
                                onClick = { showRaceSettings = true },
                                icon = Icons.Rounded.Settings,
                                contentDescription = "Race settings (steering, Bluetooth, audio)",
                                active = showRaceSettings || snapshot.isSteeringEnabled || isAnySensorConnected,
                                activeColor = SkyCyan,
                                testTag = "race_settings_button"
                            )
                            HudControlButton(
                                onClick = onTogglePause,
                                icon = if (snapshot.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = "Pause race",
                                active = snapshot.isPaused,
                                activeColor = CoralClimb,
                                testTag = "race_pause_button"
                            )
                        }
                    }

                    if (!snapshot.raceMode.isFreeRide) {
                        LeaderboardHudPill(
                            standings = snapshot.standings,
                            isPointsRace = snapshot.raceMode.isPointsRace,
                            isKomChallenge = snapshot.raceMode.isKomChallenge,
                            compactPortrait = isPortrait,
                            expanded = leaderboardExpanded,
                            onToggle = onToggleLeaderboard
                        )
                    }
                }
            }

            // Live Sprint Prime / KOM Summit Announcement Banner (drops down temporarily)
            if (snapshot.activeBannerText != null) {
                Surface(
                    color = InkNavy.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.5.dp,
                        if (snapshot.activeBannerText.contains("KOM")) CoralClimb else MintSprint
                    ),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .testTag("prime_notification_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = snapshot.activeBannerText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (snapshot.activeBannerText.contains("KOM")) CoralClimb else VoltLime
                        )
                    }
                }
            }
        }

        // 3. Vertical Side Gear Shifter (+ at top, sequential 1..N gear number, − at bottom)
        val currentGear = VirtualDrivetrain.gearAt(snapshot.virtualGearIndex)
        Surface(
            color = InkNavy.copy(alpha = 0.88f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.2.dp, Color(0x44FFFFFF)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp, bottom = if (isPortrait) 36.dp else 18.dp)
                .width(52.dp)
                .testTag("virtual_gear_pill")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                OutlinedButton(
                    onClick = onShiftGearUp,
                    enabled = snapshot.virtualGearIndex < VirtualDrivetrain.GEARS.lastIndex,
                    border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .testTag("gear_up_button")
                ) {
                    Text("+", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "GEAR",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Text(
                        text = snapshot.trainerGearLabel ?: "${currentGear.index}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = VoltLime
                    )
                }

                OutlinedButton(
                    onClick = onShiftGearDown,
                    enabled = snapshot.virtualGearIndex > 0,
                    border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .testTag("gear_down_button")
                ) {
                    Text("−", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                }
            }
        }

        // 4. Bottom Integrated Dashboard: Gradient Graph + Radar Combined with Power/Speed/Elevation Stats
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isPowerSensorConnected) {
                ManualPedalStrip(
                    manualInput = manualInput,
                    onManualEffortChange = onManualEffortChange,
                    onSprintBurst = onSprintBurst
                )
            }

            MinimalistPowerHud(
                snapshot = snapshot,
                bleState = bleState,
                isBleConnected = isBleConnected,
                isPortrait = isPortrait
            )
        }

        // 5. Pause Overlay
        if (snapshot.isPaused && !snapshot.isFinished) {
            PauseOverlay(
                raceModeLabel = snapshot.raceMode.shortLabel,
                isFreeRide = snapshot.raceMode.isFreeRide,
                onResume = onTogglePause,
                onFinishFreeRide = onFinishFreeRide,
                onRestart = onRestartRace,
                onExit = onExitToPaddock
            )
        }

        // 6. Post-Race Podium Overlay
        if (snapshot.isFinished) {
            FinishPodiumOverlay(
                snapshot = snapshot,
                playerFtpWatts = playerFtpWatts,
                isStravaConnected = isStravaConnected,
                isStravaUploading = isStravaUploading,
                isStravaUploaded = isStravaUploaded,
                stravaUploadFeedback = stravaUploadFeedback,
                onUpdateFtpFromTt = onUpdateFtpFromTt,
                onUploadToStrava = onUploadToStrava,
                onSharePoster = onSharePoster,
                onRestart = onRestartRace,
                onExit = onExitToPaddock
            )
        }

        // 7. In-Race Settings Modal (Handlebar Steering + Center, Bluetooth, Music & Playlist)
        if (showRaceSettings) {
            RaceSettingsDialog(
                snapshot = snapshot,
                isAnySensorConnected = isAnySensorConnected,
                isBleConnected = isBleConnected,
                isAuxConnected = isAuxConnected,
                isHrmConnected = bleState.hrmConnectionState == BleConnectionState.CONNECTED,
                isAudioEnabled = isAudioEnabled,
                soundtrackThemeName = soundtrackThemeName,
                customPlaylistUrl = customPlaylistUrl,
                onToggleSteering = onToggleSteering,
                onRecenterSteering = onRecenterSteering,
                onOpenBleSheet = {
                    showRaceSettings = false
                    onOpenBleSheet()
                },
                onToggleAudio = onToggleAudio,
                onCycleSoundtrackTheme = onCycleSoundtrackTheme,
                onOpenMusicPlayer = {
                    showRaceSettings = false
                    onOpenMusicPlayer()
                },
                onOpenCyclingPlaylist = { url ->
                    showRaceSettings = false
                    onOpenCyclingPlaylist(url)
                },
                onDismiss = { showRaceSettings = false }
            )
        }
    }
}

@Composable
private fun RaceSettingsDialog(
    snapshot: RaceSnapshot,
    isAnySensorConnected: Boolean,
    isBleConnected: Boolean,
    isAuxConnected: Boolean,
    isHrmConnected: Boolean,
    isAudioEnabled: Boolean,
    soundtrackThemeName: String,
    customPlaylistUrl: String,
    onToggleSteering: () -> Unit,
    onRecenterSteering: () -> Unit,
    onOpenBleSheet: () -> Unit,
    onToggleAudio: () -> Unit,
    onCycleSoundtrackTheme: () -> Unit,
    onOpenMusicPlayer: () -> Unit,
    onOpenCyclingPlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var playlistInput by remember(customPlaylistUrl) { mutableStateOf(customPlaylistUrl) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = InkNavy,
            border = BorderStroke(1.5.dp, Color(0xFF475569)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("race_settings_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = SkyCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Race Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 1. Handlebar Steering Section
                Surface(
                    color = Color(0xFF1C2434),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (snapshot.isSteeringEnabled) SkyCyan else Color(0x33FFFFFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Explore,
                                    contentDescription = null,
                                    tint = SkyCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Handlebar Steering",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (snapshot.isSteeringEnabled) "Active • Turn bars to carve lanes" else "Off • Automatic lane steering",
                                        fontSize = 11.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                            }
                            Button(
                                onClick = onToggleSteering,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (snapshot.isSteeringEnabled) SkyCyan else Color(0xFF475569),
                                    contentColor = if (snapshot.isSteeringEnabled) InkNavy else Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("settings_steering_toggle")
                            ) {
                                Text(
                                    text = if (snapshot.isSteeringEnabled) "ON" else "OFF",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        if (snapshot.isSteeringEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(0x33FFFFFF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .height(10.dp)
                                            .background(Color(0x66FFFFFF))
                                    )
                                    val norm = snapshot.playerSteerNormalized.coerceIn(-1f, 1f)
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        val leftWeight = ((norm + 1f) * 0.5f).coerceIn(0.02f, 0.98f)
                                        val rightWeight = (1f - leftWeight).coerceAtLeast(0.02f)
                                        Spacer(Modifier.weight(leftWeight))
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(SkyCyan)
                                        )
                                        Spacer(Modifier.weight(rightWeight))
                                    }
                                }
                                Button(
                                    onClick = onRecenterSteering,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF475569),
                                        contentColor = Color.White
                                    ),
                                    border = BorderStroke(1.dp, SkyCyan.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(38.dp)
                                        .testTag("steering_recenter_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CenterFocusStrong,
                                        contentDescription = null,
                                        tint = SkyCyan,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Center", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // 2. Bluetooth Trainer & HRM Section
                Surface(
                    color = Color(0xFF1C2434),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (isAnySensorConnected) MintSprint else Color(0x33FFFFFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isAnySensorConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                                contentDescription = null,
                                tint = if (isAnySensorConnected) MintSprint else Color(0xFF94A3B8),
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Bluetooth Sensors",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                val connectedParts = buildList {
                                    if (isBleConnected) add("Trainer")
                                    if (isAuxConnected) add("Power/Cad")
                                    if (isHrmConnected) add("HRM")
                                }
                                val bleSummary = if (connectedParts.isEmpty()) {
                                    "Not connected (Manual mode)"
                                } else {
                                    "${connectedParts.joinToString(" + ")} Connected"
                                }
                                Text(
                                    text = bleSummary,
                                    fontSize = 11.sp,
                                    color = if (isAnySensorConnected) MintSprint else Color(0xFF94A3B8)
                                )
                            }
                        }
                        Button(
                            onClick = onOpenBleSheet,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF475569),
                                contentColor = Color.White
                            ),
                            border = BorderStroke(1.dp, Color(0xFF64748B)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("race_ble_button")
                        ) {
                            Text("Manage", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 3. Music & Crowd Audio Section
                Surface(
                    color = Color(0xFF1C2434),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (isAudioEnabled) SunGold else Color(0x33FFFFFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isAudioEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                    contentDescription = null,
                                    tint = if (isAudioEnabled) SunGold else Color(0xFF94A3B8),
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Music & Crowd FX",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isAudioEnabled) soundtrackThemeName else "Muted",
                                        fontSize = 11.sp,
                                        color = if (isAudioEnabled) SunGold else Color(0xFF94A3B8)
                                    )
                                }
                            }
                            Button(
                                onClick = onToggleAudio,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isAudioEnabled) SunGold else Color(0xFF475569),
                                    contentColor = if (isAudioEnabled) InkNavy else Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("audio_sound_toggle")
                            ) {
                                Text(
                                    text = if (isAudioEnabled) "ON" else "OFF",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        if (isAudioEnabled) {
                            OutlinedButton(
                                onClick = onCycleSoundtrackTheme,
                                border = BorderStroke(1.dp, SunGold.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .testTag("cycle_music_theme_button")
                            ) {
                                Text("Next Tune (Auto-cycles & Sprint Boost) →", fontSize = 11.sp, color = SunGold, fontWeight = FontWeight.Bold)
                            }
                        }

                        // External Music Player & Custom Playlist Launcher
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenMusicPlayer,
                                border = BorderStroke(1.dp, SkyCyan.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("open_music_player_button")
                            ) {
                                Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = SkyCyan, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Music App", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onOpenCyclingPlaylist(playlistInput) },
                                border = BorderStroke(1.dp, MintSprint.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("open_cycling_playlist_button")
                            ) {
                                Text("Open Playlist", fontSize = 11.sp, color = MintSprint, fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedTextField(
                            value = playlistInput,
                            onValueChange = { playlistInput = it },
                            placeholder = { Text("Optional Spotify / YT Music playlist URL", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF475569),
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.dp, Color(0xFF64748B)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HudControlButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    activeColor: Color,
    pulsing: Boolean = false,
    testTag: String
) {
    Surface(
        color = if (pulsing) activeColor.copy(alpha = 0.25f) else InkNavy.copy(alpha = 0.88f),
        shape = CircleShape,
        border = BorderStroke(
            1.2.dp,
            if (pulsing) activeColor else if (active) activeColor.copy(alpha = 0.6f) else Color(0x33FFFFFF)
        )
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(34.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) activeColor else Color(0xFF8E99AF),
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun InclineBadge(gradePercent: Float, bleSynced: Boolean) {
    val color = when {
        gradePercent >= 3.0f -> CoralClimb
        gradePercent <= -2.0f -> MintSprint
        else -> VoltLime
    }
    val icon = when {
        gradePercent >= 1.5f -> Icons.Rounded.TrendingUp
        gradePercent <= -1.5f -> Icons.Rounded.TrendingDown
        else -> Icons.Rounded.TrendingFlat
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Track incline",
            tint = color,
            modifier = Modifier.size(16.dp)
        )
        Column {
            Text(
                text = "%+.1f%%".format(gradePercent),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = color
            )
            if (bleSynced) {
                Text(
                    text = "FTMS SYNC",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = MintSprint
                )
            }
        }
    }
}

@Composable
private fun LeaderboardHudPill(
    standings: List<RaceStanding>,
    isPointsRace: Boolean = false,
    isKomChallenge: Boolean = false,
    compactPortrait: Boolean = false,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        color = InkNavy.copy(alpha = 0.84f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, Color(0x3DFFFFFF)),
        modifier = Modifier
            .widthIn(min = 116.dp, max = if (compactPortrait) 156.dp else 178.dp)
            .clickable(onClick = onToggle)
            .testTag("leaderboard_toggle")
    ) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        isPointsRace -> "POINTS"
                        isKomChallenge -> "KOM"
                        else -> "STANDINGS"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = Color(0xFFB5C2DC)
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Expand standings",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }

            val visibleRows = when {
                expanded -> standings
                compactPortrait -> emptyList()
                else -> standings.take(3)
            }
            visibleRows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "${row.rank}.",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = if (row.rider.isPlayer) VoltLime else Color(0xFF9AA8C4)
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(row.rider.jerseyColor)
                        )
                        Text(
                            text = row.rider.shortCode,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (row.rider.isPlayer) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp,
                            color = if (row.rider.isPlayer) VoltLime else Color.White
                        )
                    }
                    val scoreText = when {
                        isPointsRace -> "${row.rider.points} pts"
                        isKomChallenge -> "${row.rider.komPoints} KOM"
                        row.rank == 1 -> "LEAD"
                        else -> "+${row.gapMetersToLeader.roundToInt()}m"
                    }
                    Text(
                        text = scoreText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = when {
                            isPointsRace && row.rank == 1 -> MintSprint
                            isKomChallenge && row.rank == 1 -> CoralClimb
                            else -> Color(0xFFBAC5DB)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalistPowerHud(
    snapshot: RaceSnapshot,
    bleState: BleUiState,
    isBleConnected: Boolean,
    isPortrait: Boolean = false
) {
    val player = snapshot.player
    val powerWatts = player.powerWatts
    val cadenceRpm = player.cadenceRpm
    val heartRateBpm = snapshot.playerHeartRateBpm
    val speedKmh = player.speedKmh
    val avgSpeedKmh = snapshot.avgPlayerSpeedKmh
    val elevGainMeters = snapshot.playerElevationGainMeters
    val isDrafting = player.isDrafting
    val isHandicapEnabled = snapshot.isHandicapEnabled

    val powerColor = when {
        powerWatts >= 300 -> CoralClimb
        powerWatts >= 200 -> VoltLime
        else -> MintSprint
    }
    val hrColor = when {
        heartRateBpm >= 165 -> CoralClimb
        heartRateBpm >= 135 -> SunGold
        heartRateBpm > 0 -> MintSprint
        else -> Color(0xFF75829D)
    }

    val powerLabel = when {
        isHandicapEnabled && isDrafting -> "PWR•DRF"
        isHandicapEnabled -> "PWR(HCP)"
        isDrafting -> "PWR•DRF"
        else -> "POWER"
    }

    val valueSize = if (isPortrait) 17.sp else 20.sp

    Surface(
        color = InkNavy.copy(alpha = 0.92f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, Color(0x44FFFFFF)),
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            // Upper Tier: Incline + Elevation Climbed + Gradient Ribbon + Mini Track Radar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InclineBadge(
                    gradePercent = snapshot.playerGradePercent,
                    bleSynced = isBleConnected && bleState.supportsResistanceControl
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(SunGold.copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("elevation_climbed_badge")
                ) {
                    Text(
                        text = "▲+${elevGainMeters.roundToInt()}m",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = SunGold
                    )
                }
                ElevationRibbonCanvas(
                    circuit = snapshot.circuit,
                    riders = snapshot.riders,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                )
                CircuitMiniMapPreview(
                    circuit = snapshot.circuit,
                    riders = snapshot.riders,
                    modifier = Modifier.size(32.dp)
                )
            }

            // Subtle divider between elevation profile and live cockpit metrics
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .height(1.dp)
                    .background(Color(0x28FFFFFF))
            )

            // Lower Tier: Real-time Power, Cadence, HR, Speed & Average Speed
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudStatCell(
                    label = powerLabel,
                    value = "$powerWatts",
                    unit = "W",
                    accent = powerColor,
                    valueFontSize = valueSize
                )
                HudDivider()
                HudStatCell(
                    label = "CADENCE",
                    value = "$cadenceRpm",
                    unit = "RPM",
                    accent = Color.White,
                    valueFontSize = valueSize
                )
                HudDivider()
                HudStatCell(
                    label = "HR",
                    value = if (heartRateBpm > 0) "$heartRateBpm" else "--",
                    unit = "BPM",
                    accent = hrColor,
                    showHeartIcon = heartRateBpm > 0,
                    valueFontSize = valueSize
                )
                HudDivider()
                HudStatCell(
                    label = "SPEED",
                    value = "%.1f".format(speedKmh),
                    unit = "KM/H",
                    accent = Color(0xFF7BE8FF),
                    valueFontSize = valueSize
                )
                HudDivider()
                HudStatCell(
                    label = "AVG SPD",
                    value = "%.1f".format(avgSpeedKmh),
                    unit = "KM/H",
                    accent = MintSprint,
                    valueFontSize = valueSize
                )
            }
        }
    }
}

@Composable
private fun HudStatCell(
    label: String,
    value: String,
    unit: String,
    accent: Color,
    showHeartIcon: Boolean = false,
    valueFontSize: androidx.compose.ui.unit.TextUnit = 20.sp
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (showHeartIcon) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = "Heart rate",
                    tint = CoralClimb,
                    modifier = Modifier.size(10.dp)
                )
            }
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF9AA8C4),
                letterSpacing = 0.3.sp
            )
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = valueFontSize,
                color = accent
            )
            Text(
                text = unit,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = Color(0xFF9AA8C4),
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
    }
}

@Composable
private fun HudDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(34.dp)
            .background(Color(0x33FFFFFF))
    )
}

@Composable
private fun ManualPedalStrip(
    manualInput: ManualPedalInput,
    onManualEffortChange: (Int) -> Unit,
    onSprintBurst: () -> Unit
) {
    Surface(
        color = InkNavy.copy(alpha = 0.84f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "PEDAL",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB5C2DC)
            )
            Slider(
                value = manualInput.targetPowerWatts.toFloat(),
                onValueChange = { onManualEffortChange(it.roundToInt()) },
                valueRange = 0f..450f,
                colors = SliderDefaults.colors(
                    thumbColor = VoltLime,
                    activeTrackColor = VoltLime,
                    inactiveTrackColor = Color(0x44FFFFFF)
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_watts_slider")
            )
            Button(
                onClick = onSprintBurst,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoralClimb,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("sprint_burst_button")
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("SPRINT", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PauseOverlay(
    raceModeLabel: String,
    isFreeRide: Boolean = false,
    onResume: () -> Unit,
    onFinishFreeRide: () -> Unit = {},
    onRestart: () -> Unit,
    onExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA0D111A)),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(2.dp, InkNavy),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    if (isFreeRide) "Free Ride Paused" else "Race Paused",
                    style = MaterialTheme.typography.headlineMedium
                )
                Button(
                    onClick = onResume,
                    colors = ButtonDefaults.buttonColors(containerColor = VoltLime, contentColor = InkNavy),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("race_resume_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Resume", fontWeight = FontWeight.Bold)
                }
                if (isFreeRide) {
                    Button(
                        onClick = onFinishFreeRide,
                        colors = ButtonDefaults.buttonColors(containerColor = MintSprint, contentColor = InkNavy),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("finish_free_ride_button")
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("End & Save Ride (Strava)", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onRestart,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Restart $raceModeLabel")
                }
                OutlinedButton(
                    onClick = onExit,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("race_exit_to_paddock_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Back to Paddock")
                }
            }
        }
    }
}

@Composable
private fun FinishPodiumOverlay(
    snapshot: RaceSnapshot,
    playerFtpWatts: Int,
    isStravaConnected: Boolean,
    isStravaUploading: Boolean,
    isStravaUploaded: Boolean,
    stravaUploadFeedback: String?,
    onUpdateFtpFromTt: (Int) -> Unit,
    onUploadToStrava: () -> Unit,
    onSharePoster: () -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit
) {
    val estimatedTtFtp = remember(snapshot.raceMode, snapshot.avgPlayerWatts, snapshot.elapsedMs) {
        if (snapshot.raceMode == RaceMode.TIME_TRIAL_20KM) {
            RaceCommentary.estimateFtpFrom20KmTimeTrial(snapshot.avgPlayerWatts, snapshot.elapsedMs)
        } else {
            0
        }
    }
    var ftpUpdated by remember { mutableStateOf(false) }
    val comment = remember(
        snapshot.isFinished,
        snapshot.playerRank,
        snapshot.avgPlayerWatts,
        snapshot.avgPlayerCadence,
        snapshot.circuit.lap
    ) {
        RaceCommentary.generate(
            snapshot = snapshot,
            playerFtpWatts = playerFtpWatts,
            isOnlineGroupRace = snapshot.isOnlineGroupRace
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBF0E131E)),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(2.dp, VoltLime),
            colors = CardDefaults.cardColors(containerColor = InkNavy),
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SunGold,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = "Finish trophy",
                            tint = InkNavy,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Text(
                    text = "Finished ${ordinalRank(snapshot.playerRank)}!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = "${snapshot.circuit.lap.displayName} • %.2f km in ${
                        RaceEngine.formatRaceTime(snapshot.player.finishTimeMs ?: snapshot.elapsedMs)
                    }".format(snapshot.targetDistanceMeters / 1000f),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = VoltLime,
                    fontSize = 13.sp
                )

                // Witty sarcastic commentary card
                Surface(
                    color = Color(0xFF232A3C),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, CoralClimb),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sarcastic_comment_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = comment.headline.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralClimb,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "\"${comment.quip}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = Color(0xFFEAF0FC)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    PodiumStat("AVG POWER", "${snapshot.avgPlayerWatts} W")
                    PodiumStat("AVG SPEED", "%.1f km/h".format(snapshot.avgPlayerSpeedKmh))
                    PodiumStat("CLIMBED", "+${snapshot.playerElevationGainMeters.roundToInt()} m")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    PodiumStat("AVG CADENCE", "${snapshot.avgPlayerCadence} RPM")
                    PodiumStat("TOP SPEED", "%.1f km/h".format(snapshot.maxPlayerSpeedKmh))
                    if (snapshot.maxPlayerHeartRateBpm > 0) {
                        PodiumStat("AVG HR", "${snapshot.avgPlayerHeartRateBpm} BPM")
                    }
                }

                // 20 km Time Trial FTP Recalculation & Update Option
                if (snapshot.raceMode == RaceMode.TIME_TRIAL_20KM && estimatedTtFtp > 0) {
                    val delta = estimatedTtFtp - playerFtpWatts
                    val deltaText = when {
                        delta > 0 -> "+${delta} W"
                        delta < 0 -> "${delta} W"
                        else -> "No change"
                    }
                    Surface(
                        color = Color(0xFF1A2538),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, VoltLime.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "20 KM TT FTP ESTIMATE",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = VoltLime
                                )
                                Text(
                                    text = "${playerFtpWatts}W → ${estimatedTtFtp}W ($deltaText)",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (delta >= 0) MintSprint else CoralClimb
                                )
                            }
                            Button(
                                onClick = {
                                    ftpUpdated = true
                                    onUpdateFtpFromTt(estimatedTtFtp)
                                },
                                enabled = !ftpUpdated,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (ftpUpdated) Color(0xFF334155) else VoltLime,
                                    contentColor = if (ftpUpdated) Color(0xFF94A3B8) else InkNavy,
                                    disabledContainerColor = Color(0xFF334155),
                                    disabledContentColor = MintSprint
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("update_tt_ftp_button")
                            ) {
                                Text(
                                    text = if (ftpUpdated) "Rider FTP Updated to ${estimatedTtFtp}W ✓" else "Update My FTP to ${estimatedTtFtp}W",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1C2230))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    snapshot.standings.forEach { s ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${s.rank}. ${s.rider.name}",
                                color = if (s.rider.isPlayer) VoltLime else Color.White,
                                fontWeight = if (s.rider.isPlayer) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp
                            )
                            val finishScoreText = when {
                                snapshot.raceMode.isPointsRace -> "${s.rider.points} pts"
                                snapshot.raceMode.isKomChallenge -> "${s.rider.komPoints} KOM"
                                s.rank == 1 -> "WINNER"
                                else -> "+${abs(s.gapMetersToLeader).roundToInt()}m"
                            }
                            Text(
                                text = finishScoreText,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = Color(0xFFB5C2DC),
                                fontSize = 12.sp
                            )
                        }
                    }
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
                        .testTag("upload_strava_button")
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
                    Text(
                        text = stravaUploadFeedback,
                        color = CoralClimb,
                        fontSize = 11.sp
                    )
                }

                Button(
                    onClick = onSharePoster,
                    colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_race_poster_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share Course Card (PNG)", fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExit,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Paddock", color = Color.White)
                    }
                    if (!snapshot.isOnlineGroupRace) {
                        Button(
                            onClick = onRestart,
                            colors = ButtonDefaults.buttonColors(containerColor = VoltLime, contentColor = InkNavy),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Race Again", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodiumStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontSize = 10.sp, color = Color(0xFF9AA8C4))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color.White
        )
    }
}

private fun ordinalRank(rank: Int): String = when (rank) {
    1 -> "1ST"
    2 -> "2ND"
    3 -> "3RD"
    else -> "${rank}TH"
}
