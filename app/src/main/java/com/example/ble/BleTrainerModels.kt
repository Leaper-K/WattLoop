package com.example.ble

import android.bluetooth.BluetoothDevice

enum class BleConnectionState {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED
}

data class ScannedTrainerDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val supportsFtms: Boolean,
    val supportsCsc: Boolean,
    val supportsCps: Boolean,
    val supportsHrm: Boolean = false,
    val supportsShifter: Boolean = false,
    val supportsSteering: Boolean = false,
    val isTreadmill: Boolean = false,
    val device: BluetoothDevice? = null
)

data class TrainerTelemetry(
    val powerWatts: Int = 0,
    val cadenceRpm: Int = 0,
    val trainerSpeedKmh: Float = 0f,
    val resistanceLevel: Int = 0,
    val heartRateBpm: Int = 0,
    val lastPacketMillis: Long = 0L,
    val lastHrmPacketMillis: Long = 0L,
    val lastSentGradePercent: Float = 0f,
    val lastSentTargetWatts: Int = 0,
    val lastSentResistanceLevel: Float = 0f,
    val lastSentHexCommand: String = "--",
    val trainerDiagHex: String = "--",
    val controlGranted: Boolean = false,
    val ergLocked: Boolean = false,
    val cadenceSourceLabel: String = "--",
    // Treadmill (FTMS Treadmill Data 0x2ACD)
    val treadmillSpeedKmh: Float = 0f,
    val treadmillInclinePercent: Float = 0f,
    val treadmillDistanceMeters: Int = 0,
    val treadmillElevationGainMeters: Float = 0f,
    val lastTreadmillPacketMillis: Long = 0L,
    val lastSentTargetSpeedKmh: Float = 0f,
    val lastSentInclinePercent: Float = 0f,
    // BLE Steering Block (JetBlack Smart Turn / Sterzo)
    val steeringAngleDeg: Float = 0f,
    val steeringNormalized: Float = 0f,
    val lastSteeringPacketMillis: Long = 0L
)

data class BleUiState(
    val bluetoothAvailable: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val hasPermissions: Boolean = false,
    val isScanning: Boolean = false,
    val connectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val connectedDeviceName: String? = null,
    val connectedDeviceAddress: String? = null,
    val hrmConnectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val connectedHrmName: String? = null,
    val connectedHrmAddress: String? = null,
    val auxConnectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val connectedAuxName: String? = null,
    val connectedAuxAddress: String? = null,
    val shifterConnectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val connectedShifterName: String? = null,
    val connectedShifterAddress: String? = null,
    val steeringConnectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val connectedSteeringName: String? = null,
    val connectedSteeringAddress: String? = null,
    val supportsResistanceControl: Boolean = false,
    val isTreadmill: Boolean = false,
    val discoveredDevices: List<ScannedTrainerDevice> = emptyList(),
    val telemetry: TrainerTelemetry = TrainerTelemetry(),
    val statusMessage: String = "No smart trainer connected"
)
