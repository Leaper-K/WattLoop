package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ble.BleConnectionState
import com.example.ble.BleUiState
import com.example.data.RaceRecordEntity
import com.example.data.RiderProfile
import com.example.game.CircuitBiome
import com.example.game.CircuitTrack
import com.example.game.RaceEngine
import com.example.game.RaceMode
import com.example.game.StandardLap
import com.example.strava.StravaConnectionState
import com.example.update.AvailableAppUpdate
import com.example.ui.components.CartoonAvatarCanvas
import com.example.ui.components.CircuitMiniMapPreview
import com.example.ui.components.ElevationRibbonCanvas
import com.example.ui.theme.BubblegumViolet
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.SunGold
import com.example.ui.theme.Tangerine
import com.example.ui.theme.VoltLime
import kotlin.math.roundToInt

data class OverallFinishRecord(
    val riderName: String,
    val courseLabel: String,
    val raceMode: String,
    val distanceKm: Int,
    val finishTimeMs: Long,
    val avgWatts: Int,
    val isCurrentUser: Boolean = false
)

@Composable
fun PaddockScreen(
    bleState: BleUiState,
    riderProfile: RiderProfile,
    riderUniqueIdLabel: String = "",
    selectedLap: StandardLap,
    selectedBiome: CircuitBiome,
    selectedRaceMode: RaceMode,
    isHandicapEnabled: Boolean = false,
    isSteeringEnabled: Boolean = false,
    isSteeringSensorAvailable: Boolean = true,
    stravaState: StravaConnectionState = StravaConnectionState(),
    pendingStravaCount: Int = 0,
    availableUpdate: AvailableAppUpdate? = null,
    trackSeed: Long,
    previewCircuit: CircuitTrack,
    topRecords: List<RaceRecordEntity>,
    overallRecords: List<OverallFinishRecord> = emptyList(),
    userEmail: String?,
    onOpenBleSheet: () -> Unit,
    onOpenProfileSheet: () -> Unit,
    onSelectLap: (StandardLap) -> Unit,
    onSelectBiome: (CircuitBiome) -> Unit,
    onSelectRaceMode: (RaceMode) -> Unit,
    onToggleHandicap: () -> Unit = {},
    onToggleSteering: () -> Unit = {},
    onConnectStrava: () -> Unit = {},
    onDisconnectStrava: () -> Unit = {},
    onRetryPendingStrava: () -> Unit = {},
    onDownloadUpdate: (String) -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    onRandomizeSeed: () -> Unit,
    onStartRace: () -> Unit,
    onStartRampTest: () -> Unit,
    onClearRecords: () -> Unit,
    onSignOut: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (availableUpdate != null) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.5.dp, VoltLime),
                        colors = CardDefaults.cardColors(containerColor = InkNavy),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .testTag("app_update_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "NEW UPDATE: WATTLOOP v${availableUpdate.latestVersion}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = VoltLime
                                )
                                Text(
                                    text = "Later",
                                    fontSize = 12.sp,
                                    color = Color(0xFF94A3B8),
                                    modifier = Modifier
                                        .clickable(onClick = onDismissUpdate)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (availableUpdate.releaseNotes.isNotBlank()) {
                                Text(
                                    text = availableUpdate.releaseNotes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 12.sp,
                                    color = Color(0xFFE2E8F0),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onDownloadUpdate(availableUpdate.downloadUrl) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VoltLime,
                                    contentColor = InkNavy
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("download_update_button")
                            ) {
                                Text(
                                    text = "Download v${availableUpdate.latestVersion} APK",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (pendingStravaCount > 0) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, Color(0xFFFC4C02)),
                        colors = CardDefaults.cardColors(containerColor = InkNavy),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .testTag("strava_queue_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = Color(0xFFFC4C02))
                                Text(
                                    text = "$pendingStravaCount queued Strava upload${if (pendingStravaCount > 1) "s" else ""} waiting to sync",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = onRetryPendingStrava,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFC4C02),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Sync Now", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    HeroBannerCard(
                        bleState = bleState,
                        userEmail = userEmail,
                        onOpenBleSheet = onOpenBleSheet,
                        onSignOut = onSignOut
                    )
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    RiderAndTrainingCard(
                        riderProfile = riderProfile,
                        riderUniqueIdLabel = riderUniqueIdLabel,
                        stravaState = stravaState,
                        onEditProfile = onOpenProfileSheet,
                        onStartRampTest = onStartRampTest,
                        onConnectStrava = onConnectStrava,
                        onDisconnectStrava = onDisconnectStrava
                    )
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    RaceModeSelectorCard(
                        selectedRaceMode = selectedRaceMode,
                        playerFtpWatts = riderProfile.ftpWatts,
                        onSelectRaceMode = onSelectRaceMode
                    )
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    HandicapToggleCard(
                        isHandicapEnabled = isHandicapEnabled,
                        playerFtpWatts = riderProfile.ftpWatts,
                        onToggleHandicap = onToggleHandicap
                    )
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    SteeringToggleCard(
                        isSteeringEnabled = isSteeringEnabled,
                        isSensorAvailable = isSteeringSensorAvailable,
                        onToggleSteering = onToggleSteering
                    )
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    CircuitBuilderCard(
                        selectedLap = selectedLap,
                        selectedBiome = selectedBiome,
                        trackSeed = trackSeed,
                        previewCircuit = previewCircuit,
                        onSelectLap = onSelectLap,
                        onSelectBiome = onSelectBiome,
                        onRandomizeSeed = onRandomizeSeed
                    )
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    OpponentsGridCard(
                        selectedRaceMode = selectedRaceMode,
                        playerFtpWatts = riderProfile.ftpWatts
                    )
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    SavedRecordsCard(
                        riderNickname = riderProfile.nickname,
                        records = topRecords,
                        overallRecords = overallRecords,
                        onClearRecords = onClearRecords
                    )
                }
            }

            item {
                Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    SupportAndFeedbackCard()
                }
            }
        }

        // Floating translucent HUD-pod Launch CTA (transparent backdrop, matching in-race HUD boxes)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Button(
                onClick = onStartRace,
                colors = ButtonDefaults.buttonColors(
                    containerColor = InkNavy.copy(alpha = 0.84f),
                    contentColor = VoltLime
                ),
                border = BorderStroke(1.8.dp, VoltLime),
                shape = RoundedCornerShape(18.dp),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp
                ),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("start_race_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(VoltLime),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = InkNavy,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = when (selectedRaceMode) {
                        RaceMode.TIME_TRIAL_20KM -> "START 20KM TIME TRIAL"
                        RaceMode.POINTS_RACE_5LAPS -> "START 25KM POINTS RACE"
                        RaceMode.KOM_CHALLENGE -> "START KOM CHALLENGE"
                        RaceMode.FREE_RIDE -> "START FREE RIDE"
                        RaceMode.CIRCUIT_5KM -> "START 5KM RACE"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = VoltLime,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun HeroBannerCard(
    bleState: BleUiState,
    userEmail: String?,
    onOpenBleSheet: () -> Unit,
    onSignOut: () -> Unit
) {
    val isConnected = bleState.connectionState == BleConnectionState.CONNECTED
    val auxConnected = bleState.auxConnectionState == BleConnectionState.CONNECTED
    val hrmConnected = bleState.hrmConnectionState == BleConnectionState.CONNECTED
    val anyPrimaryOrAuxConnected = isConnected || auxConnected
    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(2.dp, InkNavy),
        colors = CardDefaults.cardColors(containerColor = InkNavy),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(215.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_race_banner),
                contentDescription = "Miniature cyclists racing around a 5km circuit",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC141821),
                                Color(0x44141821),
                                Color(0xEE141821)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = VoltLime,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, InkNavy)
                    ) {
                        Text(
                            text = "CLOUD & LEAGUE v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkNavy,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onSignOut,
                            color = Color(0xCC1C2434),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sign_out_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Sign out ${userEmail ?: ""}",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Sign Out",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                        if (hrmConnected) {
                            Surface(
                                onClick = onOpenBleSheet,
                                color = CoralClimb,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.5.dp, InkNavy),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = "Heart Rate Monitor connected",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (bleState.telemetry.heartRateBpm > 0) {
                                            "${bleState.telemetry.heartRateBpm}"
                                        } else {
                                            "HRM"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onOpenBleSheet,
                            color = if (anyPrimaryOrAuxConnected) MintSprint else Color(0xE6FFFFFF),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, InkNavy),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_ble_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (anyPrimaryOrAuxConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                                    contentDescription = "Smart trainer, power/cadence, and HRM connection",
                                    tint = InkNavy,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = when {
                                        isConnected && auxConnected -> "2+ Sensors"
                                        isConnected -> bleState.connectedDeviceName ?: "Trainer Ready"
                                        auxConnected -> bleState.connectedAuxName ?: "Sensor Ready"
                                        else -> "Sensors"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InkNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White
                    )
                    Text(
                        text = when {
                            isConnected && hrmConnected -> "BLE Trainer + HRM synced • Auto incline & ERG active"
                            isConnected -> "BLE Trainer synced • Tap Sensors to add an HRM"
                            hrmConnected -> "HRM connected • Race with on-screen pedals or add a trainer"
                            else -> "FTMS trainer & HRM ready • Or race with on-screen pedals"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFE0E8FA)
                    )
                }
            }
        }
    }
}

@Composable
private fun RiderAndTrainingCard(
    riderProfile: RiderProfile,
    riderUniqueIdLabel: String = "",
    stravaState: StravaConnectionState = StravaConnectionState(),
    onEditProfile: () -> Unit,
    onStartRampTest: () -> Unit,
    onConnectStrava: () -> Unit = {},
    onDisconnectStrava: () -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CartoonAvatarCanvas(
                    profile = riderProfile,
                    modifier = Modifier
                        .size(64.dp)
                        .clickable(onClick = onEditProfile)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = riderProfile.nickname,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = VoltLime,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, InkNavy)
                        ) {
                            Text(
                                text = "FTP ${riderProfile.ftpWatts} W",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = InkNavy,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val idSuffix = if (riderUniqueIdLabel.isNotBlank()) "ID $riderUniqueIdLabel • " else ""
                    Text(
                        text = "${idSuffix}${riderProfile.vibe.label} • ${riderProfile.jerseyColor.label} Kit • Tag ${riderProfile.shortTag}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onEditProfile,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF475569),
                        contentColor = Color(0xFFF8FAFC)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF64748B)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Edit Face", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                }

                Button(
                    onClick = onStartRampTest,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = InkNavy,
                        contentColor = VoltLime
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .height(48.dp)
                        .testTag("start_ramp_test_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("FTP Ramp Test", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
                }
            }

            // Strava Direct Workout Sync row
            if (stravaState.isConfigured) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (stravaState.isConnected) {
                        Surface(
                            color = Color(0x26FC4C02),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFFC4C02)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Strava Connected: ${stravaState.athleteName.ifBlank { "Athlete" }} ✓",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color(0xFFFF8A50),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                        Button(
                            onClick = onDisconnectStrava,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF475569),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text("Disconnect", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = onConnectStrava,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFC4C02),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("connect_strava_button")
                        ) {
                            Text("Connect Strava for Direct Workout Upload", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RaceModeSelectorCard(
    selectedRaceMode: RaceMode,
    playerFtpWatts: Int,
    onSelectRaceMode: (RaceMode) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = CobaltBlue
                )
                Text(
                    text = "Race Format",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            val chunkedModes = RaceMode.entries.chunked(2)
            chunkedModes.forEach { rowModes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowModes.forEach { mode ->
                        val selected = mode == selectedRaceMode
                        val subtitle = when (mode) {
                            RaceMode.CIRCUIT_5KM -> "1 Lap • 5 CPU Rivals"
                            RaceMode.POINTS_RACE_5LAPS -> "25 km • Z2 + 1 km Sprints"
                            RaceMode.KOM_CHALLENGE -> "1 Lap • 3 Mountain Summits"
                            RaceMode.TIME_TRIAL_20KM -> "4 Laps • ${playerFtpWatts}W Ghost"
                            RaceMode.FREE_RIDE -> "Open Loop • Ride Anytime"
                        }
                        Surface(
                            onClick = { onSelectRaceMode(mode) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) CobaltBlue else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) InkNavy else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("mode_${mode.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 11.sp,
                                    color = if (selected) Color(0xFFDDE6FA) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SteeringToggleCard(
    isSteeringEnabled: Boolean,
    isSensorAvailable: Boolean,
    onToggleSteering: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, if (isSteeringEnabled) SkyCyan else MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(
            containerColor = if (isSteeringEnabled) InkNavy else MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("paddock_steering_toggle_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = isSensorAvailable, onClick = onToggleSteering)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    color = if (isSteeringEnabled) SkyCyan.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Explore,
                        contentDescription = null,
                        tint = if (isSteeringEnabled) SkyCyan else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp).size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = "Handlebar Virtual Steering",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSteeringEnabled) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            !isSensorAvailable -> "No gyroscope found — connect a BLE steering block in Bluetooth Sensors."
                            isSteeringEnabled -> "ON • Turn handlebars ±18° to steer, draft & hit lane boost pads."
                            else -> "OFF • Steer with handlebar mount or BLE steering block."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.sp,
                        color = if (isSteeringEnabled) Color(0xFFB5C2DC) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                color = if (isSteeringEnabled) SkyCyan else Color(0xFF475569),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (isSteeringEnabled) "ON" else "OFF",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (isSteeringEnabled) InkNavy else Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun HandicapToggleCard(
    isHandicapEnabled: Boolean,
    playerFtpWatts: Int,
    onToggleHandicap: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, if (isHandicapEnabled) VoltLime else MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(
            containerColor = if (isHandicapEnabled) InkNavy else MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleHandicap)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = if (isHandicapEnabled) VoltLime else CobaltBlue
                    )
                    Text(
                        text = "FTP Handicap Equalizer",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isHandicapEnabled) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    if (isHandicapEnabled) {
                        Surface(
                            color = VoltLime,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "ACTIVE",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = InkNavy,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isHandicapEnabled) {
                        "Normalized to 220W baseline (% of your ${playerFtpWatts}W FTP). 100% effort = 220W effective power across all riders!"
                    } else {
                        "Off • Equalizes riders of different fitness so everyone competes at their relative % FTP effort."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isHandicapEnabled) Color(0xFFC7D3E8) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Switch(
                checked = isHandicapEnabled,
                onCheckedChange = { onToggleHandicap() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = VoltLime,
                    checkedTrackColor = CobaltBlue,
                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.testTag("handicap_toggle")
            )
        }
    }
}

@Composable
private fun CircuitBuilderCard(
    selectedLap: StandardLap,
    selectedBiome: CircuitBiome,
    trackSeed: Long,
    previewCircuit: CircuitTrack,
    onSelectLap: (StandardLap) -> Unit,
    onSelectBiome: (CircuitBiome) -> Unit,
    onRandomizeSeed: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedLap.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${selectedLap.badge} • Peak ${"%.1f".format(previewCircuit.maxGradePercent)}% • Seed #$trackSeed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = onRandomizeSeed,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, CobaltBlue),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("new_seed_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Casino,
                        contentDescription = null,
                        tint = CobaltBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Chaos Seed", color = CobaltBlue)
                }
            }

            // 5 Standard Laps with comical names (+ Mystery Chaos Loop)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StandardLap.entries) { lap ->
                    val selected = lap == selectedLap
                    Surface(
                        onClick = { onSelectLap(lap) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) InkNavy else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) VoltLime else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .widthIn(min = 148.dp, max = 200.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("lap_${lap.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Surface(
                                color = if (selected) VoltLime else CobaltBlue.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = lap.badge,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = if (selected) InkNavy else CobaltBlue,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = lap.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Text(
                text = selectedLap.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CircuitBiome.entries) { biome ->
                    val selected = biome == selectedBiome
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectBiome(biome) },
                        label = { Text(biome.displayName) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(biome.grassPrimary)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CobaltBlue,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("biome_${biome.name.lowercase()}")
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val wide = maxWidth > 500.dp
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TrackMapTile(previewCircuit, Modifier.weight(1f).height(138.dp))
                        ElevationTile(previewCircuit, Modifier.weight(1f).height(138.dp))
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TrackMapTile(previewCircuit, Modifier.weight(1f).height(126.dp))
                        ElevationTile(previewCircuit, Modifier.weight(1.2f).height(126.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackMapTile(circuit: CircuitTrack, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = circuit.biome.grassPrimary.copy(alpha = 0.24f),
        border = BorderStroke(1.dp, circuit.biome.grassPrimary),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            CircuitMiniMapPreview(
                circuit = circuit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
            )
            Text(
                text = "LOOP MAP",
                style = MaterialTheme.typography.labelSmall,
                color = InkNavy,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            )
        }
    }
}

@Composable
private fun ElevationTile(circuit: CircuitTrack, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF141821),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            ElevationRibbonCanvas(
                circuit = circuit,
                riders = emptyList(),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 24.dp, bottom = 6.dp, start = 8.dp, end = 8.dp)
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terrain,
                    contentDescription = null,
                    tint = VoltLime,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "ELEVATION • AUTO GRADE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontSize = 10.sp
                )
            }
        }
    }
}

private data class CpuPreviewSpec(
    val name: String,
    val role: String,
    val color: Color,
    val ftpMultiplier: Float
)

@Composable
private fun OpponentsGridCard(
    selectedRaceMode: RaceMode,
    playerFtpWatts: Int
) {
    val cpuPack = listOf(
        CpuPreviewSpec("Turbo Mia", "Sprinter", CoralClimb, 1.07f),
        CpuPreviewSpec("Climber Leo", "Mountain", CobaltBlue, 1.03f),
        CpuPreviewSpec("Drafting Zoe", "Pacer", Tangerine, 0.98f),
        CpuPreviewSpec("Aero Max", "Descender", MintSprint, 0.94f),
        CpuPreviewSpec("Pocket Kai", "Wildcard", BubblegumViolet, 0.90f)
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedRaceMode == RaceMode.TIME_TRIAL_20KM) {
                Text(
                    text = "20km Time Trial Pacer",
                    style = MaterialTheme.typography.titleMedium
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SkyCyan.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, SkyCyan)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(SkyCyan)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "FTP Ghost Pacer (${playerFtpWatts} W)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "Rides 4 laps (20.00 km) at steady 100% of your FTP without drafting.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "5 CPU Pack Rivals",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Scaled to ${playerFtpWatts}W FTP",
                        style = MaterialTheme.typography.labelSmall,
                        color = CobaltBlue
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(cpuPack) { cpu ->
                        val scaledWatts = (playerFtpWatts * cpu.ftpMultiplier).roundToInt()
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cpu.color.copy(alpha = 0.13f),
                            border = BorderStroke(1.dp, cpu.color.copy(alpha = 0.55f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(cpu.color)
                                )
                                Column {
                                    Text(
                                        text = cpu.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = "${cpu.role} • ${scaledWatts}W",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedRecordsCard(
    riderNickname: String = "",
    records: List<RaceRecordEntity>,
    overallRecords: List<OverallFinishRecord>,
    onClearRecords: () -> Unit
) {
    var showOverall by remember { mutableStateOf(false) }
    var selectedCourse by remember { mutableStateOf<String?>(null) } // null = All Courses
    var courseDropdownExpanded by remember { mutableStateOf(false) }
    var modeFilter by remember { mutableStateOf<String?>(null) }

    val courseOptions = remember {
        listOf<String?>(null) + StandardLap.entries.filter { !it.isCustomSeed }.map { it.displayName }
    }

    val filteredPersonal = remember(records, modeFilter, selectedCourse) {
        records
            .filter { modeFilter == null || it.raceMode == modeFilter }
            .filter { selectedCourse == null || it.biomeName.contains(selectedCourse!!, ignoreCase = true) }
            .sortedBy { it.finishTimeMs }
    }

    val filteredOverall = remember(overallRecords, modeFilter, selectedCourse) {
        overallRecords
            .filter { modeFilter == null || it.raceMode == modeFilter }
            .filter {
                selectedCourse == null ||
                    it.courseLabel.contains(selectedCourse!!, ignoreCase = true) ||
                    it.courseLabel == "All Courses"
            }
            .sortedBy { it.finishTimeMs }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = SunGold
                    )
                    Text(
                        text = "Best Finish Times",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (!showOverall && records.isNotEmpty()) {
                    IconButton(
                        onClick = onClearRecords,
                        modifier = Modifier.testTag("clear_records_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear saved race records"
                        )
                    }
                }
            }

            // Personal vs. Overall Toggle + Course Dropdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !showOverall,
                    onClick = { showOverall = false },
                    label = { Text("Personal", fontSize = 12.sp) },
                    modifier = Modifier.testTag("records_personal_chip")
                )
                FilterChip(
                    selected = showOverall,
                    onClick = { showOverall = true },
                    label = { Text("Overall", fontSize = 12.sp) },
                    modifier = Modifier.testTag("records_overall_chip")
                )

                Spacer(Modifier.weight(1f))

                Box {
                    OutlinedButton(
                        onClick = { courseDropdownExpanded = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("records_course_dropdown")
                    ) {
                        Text(
                            text = selectedCourse ?: "All Courses",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Select course",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = courseDropdownExpanded,
                        onDismissRequest = { courseDropdownExpanded = false }
                    ) {
                        courseOptions.forEach { courseName ->
                            DropdownMenuItem(
                                text = { Text(courseName ?: "All Courses") },
                                onClick = {
                                    selectedCourse = courseName
                                    courseDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Mode filter chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = modeFilter == null,
                        onClick = { modeFilter = null },
                        label = { Text("All") }
                    )
                }
                item {
                    FilterChip(
                        selected = modeFilter == RaceMode.CIRCUIT_5KM.name,
                        onClick = { modeFilter = RaceMode.CIRCUIT_5KM.name },
                        label = { Text("5 KM") }
                    )
                }
                item {
                    FilterChip(
                        selected = modeFilter == RaceMode.TIME_TRIAL_20KM.name,
                        onClick = { modeFilter = RaceMode.TIME_TRIAL_20KM.name },
                        label = { Text("20 KM TT") }
                    )
                }
                item {
                    FilterChip(
                        selected = modeFilter == RaceMode.KOM_CHALLENGE.name,
                        onClick = { modeFilter = RaceMode.KOM_CHALLENGE.name },
                        label = { Text("KOM") }
                    )
                }
                item {
                    FilterChip(
                        selected = modeFilter == RaceMode.POINTS_RACE_5LAPS.name,
                        onClick = { modeFilter = RaceMode.POINTS_RACE_5LAPS.name },
                        label = { Text("Points") }
                    )
                }
            }

            if (!showOverall) {
                if (filteredPersonal.isEmpty()) {
                    Text(
                        text = if (selectedCourse != null) {
                            "No personal finish times logged on $selectedCourse yet."
                        } else {
                            "Complete a 5km circuit, KOM, Points Race, or 20km time trial to log your fastest finish time and unlock your PB Ghost."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    filteredPersonal.take(6).forEachIndexed { idx, rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = if (rec.distanceKm >= 20) SkyCyan else VoltLime,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${rec.distanceKm}KM",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = InkNavy,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                    val displayNickname = riderNickname.trim().takeIf {
                                        it.isNotBlank() && !RiderProfile.isDefaultPlaceholderNickname(it)
                                    } ?: riderNickname.ifBlank { "You" }
                                    Text(
                                        text = "#${idx + 1} • $displayNickname • P${rec.rank}",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val hrSuffix = if (rec.avgHeartRateBpm > 0) " • ${rec.avgHeartRateBpm} bpm" else ""
                                Text(
                                    text = "${rec.biomeName} • ${rec.avgWatts}W avg • ${rec.avgCadenceRpm} rpm$hrSuffix",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = RaceEngine.formatRaceTime(rec.finishTimeMs),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = CobaltBlue
                            )
                        }
                    }
                }
            } else {
                if (filteredOverall.isEmpty()) {
                    Text(
                        text = "Join a League or log a finish time to see Overall standings here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    filteredOverall.take(8).forEachIndexed { idx, rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (rec.isCurrentUser) VoltLime.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                )
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = if (rec.distanceKm >= 20) SkyCyan else VoltLime,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${rec.distanceKm}KM",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = InkNavy,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "#${idx + 1} • ${rec.riderName}${if (rec.isCurrentUser) " (You)" else ""}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (rec.isCurrentUser) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${rec.courseLabel} • ${rec.avgWatts}W avg",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = RaceEngine.formatRaceTime(rec.finishTimeMs),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = CobaltBlue
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportAndFeedbackCard() {
    val uriHandler = LocalUriHandler.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "SUPPORT & FEEDBACK",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Enjoying WattLoop? Support development on Ko-fi or share a review/bug report on GitHub.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { uriHandler.openUri("https://ko-fi.com/leaperk") },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = InkNavy,
                        contentColor = VoltLime
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Support on Ko-fi", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { uriHandler.openUri("https://github.com/Leaper-K/WattLoop/issues") },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Text("Send Feedback", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
