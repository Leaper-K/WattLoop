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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AvatarJerseyColor
import com.example.data.RiderProfile
import com.example.firebase.CloudRaceRoom
import com.example.game.CircuitBiome
import com.example.game.RaceMode
import com.example.game.StandardLap
import com.example.ui.CloudUiState
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.VoltLime

@Composable
fun GroupRaceScreen(
    activeRoomState: CloudUiState<CloudRaceRoom?>,
    currentUserId: String,
    selectedLap: StandardLap,
    selectedBiome: CircuitBiome,
    selectedRaceMode: RaceMode,
    isBusy: Boolean,
    onCreateRoom: () -> Unit,
    onJoinRoom: (String) -> Unit,
    onToggleReady: (CloudRaceRoom) -> Unit,
    onStartGroupRace: (CloudRaceRoom) -> Unit,
    onLeaveRoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    var roomCodeInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        when (activeRoomState) {
            is CloudUiState.Loading -> {
                item {
                    Box(modifier = Modifier.padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            is CloudUiState.Error -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CoralClimb.copy(alpha = 0.14f)),
                        border = BorderStroke(1.dp, CoralClimb),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(activeRoomState.message, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(onClick = onLeaveRoom) {
                                Text("Leave Room")
                            }
                        }
                    }
                }
            }

            is CloudUiState.Success -> {
                val room = activeRoomState.data
                if (room == null) {
                    item {
                        GroupRaceCreateOrJoinCard(
                            selectedLap = selectedLap,
                            selectedBiome = selectedBiome,
                            selectedRaceMode = selectedRaceMode,
                            isBusy = isBusy,
                            roomCodeInput = roomCodeInput,
                            onRoomCodeInputChange = { if (it.length <= 12) roomCodeInput = it.uppercase() },
                            onCreateRoom = onCreateRoom,
                            onJoinRoom = {
                                val clean = roomCodeInput.trim()
                                if (clean.length >= 4) {
                                    onJoinRoom(clean)
                                    roomCodeInput = ""
                                }
                            }
                        )
                    }
                } else {
                    item {
                        GroupRoomLobbyCard(
                            room = room,
                            currentUserId = currentUserId,
                            isBusy = isBusy,
                            onToggleReady = { onToggleReady(room) },
                            onStartGroupRace = { onStartGroupRace(room) },
                            onLeaveRoom = onLeaveRoom
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupRaceCreateOrJoinCard(
    selectedLap: StandardLap,
    selectedBiome: CircuitBiome,
    selectedRaceMode: RaceMode,
    isBusy: Boolean,
    roomCodeInput: String,
    onRoomCodeInputChange: (String) -> Unit,
    onCreateRoom: () -> Unit,
    onJoinRoom: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MintSprint.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = InkNavy,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Online Group Race (Max 5 Riders)",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Host a lobby using your selected lap & format, or enter a friend's room code.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "HOST SETTINGS FROM SOLO TAB",
                        style = MaterialTheme.typography.labelSmall,
                        color = CobaltBlue
                    )
                    Text(
                        text = "${selectedLap.displayName} • ${selectedBiome.displayName} • ${selectedRaceMode.shortLabel}",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            Button(
                onClick = onCreateRoom,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = VoltLime,
                    contentColor = InkNavy
                ),
                border = BorderStroke(2.dp, InkNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("create_group_room_button")
            ) {
                Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("HOST 5-RIDER LOBBY", fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = roomCodeInput,
                    onValueChange = onRoomCodeInputChange,
                    label = { Text("Friend's Room Code") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("join_room_code_input")
                )
                Button(
                    onClick = onJoinRoom,
                    enabled = !isBusy && roomCodeInput.trim().length >= 4,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF475569),
                        contentColor = Color(0xFFF8FAFC),
                        disabledContainerColor = Color(0xFF334155),
                        disabledContentColor = Color(0xFF94A3B8)
                    ),
                    border = BorderStroke(1.dp, Color(0xFF64748B)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("join_group_room_button")
                ) {
                    Text("Join Room", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GroupRoomLobbyCard(
    room: CloudRaceRoom,
    currentUserId: String,
    isBusy: Boolean,
    onToggleReady: () -> Unit,
    onStartGroupRace: () -> Unit,
    onLeaveRoom: () -> Unit
) {
    val isHost = room.hostId == currentUserId
    val lap = room.resolveLap()
    val biome = room.resolveBiome()
    val mode = room.resolveRaceMode()
    val localPlayer = room.players[currentUserId]

    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(2.dp, CobaltBlue),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Surface(
                        color = VoltLime,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, InkNavy)
                    ) {
                        Text(
                            text = "ROOM ${room.roomCode} • ${room.status}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = InkNavy,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${lap.displayName} (${mode.shortLabel})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${biome.displayName} • ${room.playerUids.size}/5 riders in paddock",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onLeaveRoom,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF475569),
                        contentColor = Color(0xFFF8FAFC)
                    ),
                    border = BorderStroke(1.dp, Color(0xFF64748B)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("leave_room_button")
                ) {
                    Icon(Icons.Rounded.ExitToApp, contentDescription = "Leave room", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Leave", fontWeight = FontWeight.Bold)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                room.playerUids.forEach { uid ->
                    val player = room.players[uid] ?: return@forEach
                    val kit = AvatarJerseyColor.entries.firstOrNull { it.name == player.jerseyColor }
                        ?: AvatarJerseyColor.VOLT
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(kit.jersey)
                            )
                            Column {
                                Text(
                                    text = buildString {
                                        append(player.nickname)
                                        if (uid == room.hostId) append(" (Host)")
                                        if (uid == currentUserId) append(" • You")
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "ID ${RiderProfile.formatRiderId(uid)} • Tag ${player.shortTag} • FTP ${player.ftpWatts}W",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (player.ready) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (player.ready) "Ready" else "Waiting",
                                tint = if (player.ready) MintSprint else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (player.ready) "READY" else "WAITING",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (player.ready) MintSprint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onToggleReady,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF475569),
                        contentColor = Color(0xFFF8FAFC)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF64748B)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("toggle_ready_button")
                ) {
                    Text(
                        text = if (localPlayer?.ready == true) "Set Not Ready" else "I'm Ready",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (isHost && room.status == "LOBBY") {
                    Button(
                        onClick = onStartGroupRace,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VoltLime,
                            contentColor = InkNavy
                        ),
                        border = BorderStroke(2.dp, InkNavy),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(50.dp)
                            .testTag("start_group_race_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("START RACE", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
