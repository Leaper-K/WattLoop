package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.ble.ScannedTrainerDevice
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.InkNavy
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSprint
import com.example.ui.theme.VoltLime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BleScannerSheet(
    bleState: BleUiState,
    onDismiss: () -> Unit,
    onRequestScan: () -> Unit,
    onStopScan: () -> Unit,
    onSelectTrainer: (ScannedTrainerDevice) -> Unit,
    onSelectHrm: (ScannedTrainerDevice) -> Unit,
    onSelectAuxSensor: (ScannedTrainerDevice) -> Unit = {},
    onSelectShifter: (ScannedTrainerDevice) -> Unit = {},
    onSelectSteering: (ScannedTrainerDevice) -> Unit = {},
    onDisconnectTrainer: () -> Unit,
    onDisconnectHrm: () -> Unit,
    onDisconnectAuxSensor: () -> Unit = {},
    onDisconnectShifter: () -> Unit = {},
    onDisconnectSteering: () -> Unit = {}
) {
    val trainerConnected = bleState.connectionState == BleConnectionState.CONNECTED
    val hrmConnected = bleState.hrmConnectionState == BleConnectionState.CONNECTED
    val auxConnected = bleState.auxConnectionState == BleConnectionState.CONNECTED
    val shifterConnected = bleState.shifterConnectionState == BleConnectionState.CONNECTED
    val steeringConnected = bleState.steeringConnectionState == BleConnectionState.CONNECTED

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = CobaltBlue.copy(alpha = 0.14f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                trainerConnected || hrmConnected || auxConnected || shifterConnected || steeringConnected -> Icons.Rounded.BluetoothConnected
                                bleState.isScanning -> Icons.Rounded.BluetoothSearching
                                else -> Icons.Rounded.Bluetooth
                            },
                            contentDescription = "Bluetooth sensors status",
                            tint = CobaltBlue
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bluetooth Sensors (5 Slots)",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = bleState.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Done")
                }
            }

            if (trainerConnected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE7FFF4)),
                    border = BorderStroke(1.5.dp, MintSprint),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF0A8F5A)
                                )
                                Text(
                                    text = bleState.connectedDeviceName ?: "Connected Trainer",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkNavy
                                )
                            }
                            OutlinedButton(
                                onClick = onDisconnectTrainer,
                                modifier = Modifier.testTag("ble_disconnect_button")
                            ) {
                                Text("Disconnect")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TelemetryMiniChip("POWER", "${bleState.telemetry.powerWatts} W")
                            TelemetryMiniChip("CADENCE", "${bleState.telemetry.cadenceRpm} RPM")
                            TelemetryMiniChip(
                                "GRADE SYNC",
                                "%+.1f%%".format(bleState.telemetry.lastSentGradePercent)
                            )
                        }
                        Text(
                            text = "RES: ${bleState.telemetry.resistanceLevel}  •  ${bleState.telemetry.trainerDiagHex}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (hrmConnected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEFEA)),
                    border = BorderStroke(1.5.dp, CoralClimb),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = "Connected Heart Rate Monitor",
                                tint = CoralClimb
                            )
                            Column {
                                Text(
                                    text = bleState.connectedHrmName ?: "Heart Rate Monitor",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkNavy
                                )
                                Text(
                                    text = if (bleState.telemetry.heartRateBpm > 0) {
                                        "${bleState.telemetry.heartRateBpm} BPM live"
                                    } else {
                                        "Waiting for pulse..."
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = CoralClimb
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onDisconnectHrm,
                            modifier = Modifier.testTag("ble_disconnect_hrm_button")
                        ) {
                            Text("Disconnect")
                        }
                    }
                }
            }

            if (auxConnected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF5EA)),
                    border = BorderStroke(1.5.dp, Color(0xFFFF8C24)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Connected Power or Cadence Sensor",
                                tint = Color(0xFFD96B08)
                            )
                            Column {
                                Text(
                                    text = bleState.connectedAuxName ?: "Power / Cadence Sensor",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkNavy
                                )
                                Text(
                                    text = "${bleState.telemetry.powerWatts} W • ${bleState.telemetry.cadenceRpm} RPM (Slot 3)",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = Color(0xFFD96B08)
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onDisconnectAuxSensor,
                            modifier = Modifier.testTag("ble_disconnect_aux_button")
                        ) {
                            Text("Disconnect")
                        }
                    }
                }
            }

            if (shifterConnected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF7FF)),
                    border = BorderStroke(1.5.dp, CobaltBlue),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Connected BLE Shifter",
                                tint = CobaltBlue
                            )
                            Column {
                                Text(
                                    text = bleState.connectedShifterName ?: "BLE Shifter",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkNavy
                                )
                                Text(
                                    text = "Virtual Gears Active (Slot 4)",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = CobaltBlue
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onDisconnectShifter,
                            modifier = Modifier.testTag("ble_disconnect_shifter_button")
                        ) {
                            Text("Disconnect")
                        }
                    }
                }
            }

            if (steeringConnected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE6FAFF)),
                    border = BorderStroke(1.5.dp, Color(0xFF0891B2)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Connected BLE Steering Block",
                                tint = Color(0xFF0891B2)
                            )
                            Column {
                                Text(
                                    text = bleState.connectedSteeringName ?: "BLE Steering Block",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkNavy
                                )
                                Text(
                                    text = "Angle %+.1f° • Steering Active (Slot 5)".format(bleState.telemetry.steeringAngleDeg),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = Color(0xFF0891B2)
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onDisconnectSteering,
                            modifier = Modifier.testTag("ble_disconnect_steering_button")
                        ) {
                            Text("Disconnect")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (bleState.isScanning) {
                            onStopScan()
                        } else {
                            onRequestScan()
                        }
                    },
                    enabled = bleState.bluetoothAvailable,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CobaltBlue,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ble_scan_button")
                ) {
                    if (bleState.isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Stop Scan")
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scan Sensors")
                    }
                }
            }

            if (bleState.discoveredDevices.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (bleState.isScanning) {
                            "Listening for nearby FTMS trainers (0x1826), Speed/Cadence (0x1816), Power (0x1818), and Heart Rate Monitors (0x180D)..."
                        } else {
                            "Wake your smart trainer, power/cadence sensor, or BLE HRM, then tap Scan. Connect up to 3 sensors simultaneously."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(bleState.discoveredDevices, key = { it.address }) { dev ->
                        val isHrmOnly = dev.supportsHrm && !dev.supportsFtms && !dev.supportsCsc && !dev.supportsCps
                        val isSteeringOnly = dev.supportsSteering && !dev.supportsFtms && !dev.supportsCsc && !dev.supportsCps
                        val isShifterOnly = dev.supportsShifter && !dev.supportsFtms && !dev.supportsCsc && !dev.supportsCps
                        val isAuxOnly = (dev.supportsCps || dev.supportsCsc) && !dev.supportsFtms
                        Card(
                            onClick = {
                                when {
                                    isSteeringOnly -> onSelectSteering(dev)
                                    isShifterOnly -> onSelectShifter(dev)
                                    isHrmOnly -> onSelectHrm(dev)
                                    trainerConnected && isAuxOnly -> onSelectAuxSensor(dev)
                                    else -> onSelectTrainer(dev)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.name,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        if (dev.supportsFtms) ServiceBadge("FTMS AUTO-RESIST", VoltLime, InkNavy)
                                        if (dev.supportsCsc) ServiceBadge("CADENCE/SPD", CobaltBlue, Color.White)
                                        if (dev.supportsCps) ServiceBadge("POWER", Color(0xFFFF8C24), InkNavy)
                                        if (dev.supportsHrm) ServiceBadge("HRM", CoralClimb, Color.White)
                                        if (dev.supportsShifter) ServiceBadge("SHIFTER", Color(0xFF7C3AED), Color.White)
                                        if (dev.supportsSteering) ServiceBadge("STEERING", Color(0xFF0891B2), Color.White)
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (trainerConnected && (dev.supportsCps || dev.supportsCsc) && !isHrmOnly) {
                                        OutlinedButton(onClick = { onSelectAuxSensor(dev) }) {
                                            Text("Slot 3", fontSize = 11.sp)
                                        }
                                    }
                                    if (dev.supportsHrm && !isHrmOnly) {
                                        OutlinedButton(onClick = { onSelectHrm(dev) }) {
                                            Text("Use HRM", fontSize = 11.sp)
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SignalCellularAlt,
                                            contentDescription = "Signal strength",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "${dev.rssi} dBm",
                                            style = MaterialTheme.typography.labelSmall,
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
}

@Composable
private fun TelemetryMiniChip(label: String, value: String) {
    Column(
        modifier = Modifier
            .background(Color.White, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF5A6478),
            fontSize = 10.sp
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = InkNavy
        )
    }
}

@Composable
private fun ServiceBadge(text: String, bg: Color, fg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
