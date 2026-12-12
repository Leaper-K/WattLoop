package com.example.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.sensor.SteeringSensorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.ArrayDeque
import kotlin.math.roundToInt

class BleTrainerManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val tag = "BleTrainerManager"

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _uiState = MutableStateFlow(BleUiState())
    val uiState: StateFlow<BleUiState> = _uiState.asStateFlow()

    private val _shiftEvents = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    val shiftEvents: SharedFlow<Int> = _shiftEvents.asSharedFlow()

    /** Emits resistance-level changes reported directly by the trainer (e.g. ThinkRider XXPro virtual cog remote). */
    private val _trainerResistanceEvents = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    val trainerResistanceEvents: SharedFlow<Int> = _trainerResistanceEvents.asSharedFlow()

    /** Emits 0-based absolute virtual gear index reported by ThinkRider XXPro (0xFD09). */
    private val _absoluteGearEvents = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    val absoluteGearEvents: SharedFlow<Int> = _absoluteGearEvents.asSharedFlow()

    /** FTMS Fitness Machine Status events (safety key, console stop/start, target changes, control lost). */
    private val _machineStatusEvents = MutableSharedFlow<FitnessMachineStatus>(extraBufferCapacity = 16)
    val machineStatusEvents: SharedFlow<FitnessMachineStatus> = _machineStatusEvents.asSharedFlow()

    private var scanner: BluetoothLeScanner? = null
    private var scanTimeoutJob: Job? = null
    private var gatt: BluetoothGatt? = null
    private var hrmGatt: BluetoothGatt? = null
    private var auxSensorGatt: BluetoothGatt? = null
    private var shifterGatt: BluetoothGatt? = null
    private var steeringGatt: BluetoothGatt? = null
    private var lastShifterEventMs = 0L
    private var controlPointChar: BluetoothGattCharacteristic? = null
    private var wahooControlChar: BluetoothGattCharacteristic? = null
    private val steeringOpQueue = ArrayDeque<GattOp>()
    private var steeringOpInFlight = false
    private var steeringControlChar: BluetoothGattCharacteristic? = null
    private var steeringZeroAngleDeg = 0f
    private var lastRawSteeringAngleDeg = 0f
    private var sterzoChallengeTable: ByteArray? = null

    private sealed class GattOp {
        data class EnableNotification(
            val characteristic: BluetoothGattCharacteristic,
            val indicate: Boolean,
            val retriesLeft: Int = 2
        ) : GattOp()

        data class WriteCharacteristic(
            val characteristic: BluetoothGattCharacteristic,
            val payload: ByteArray,
            val awaitCpIndication: Boolean = false,
            val retriesLeft: Int = 2
        ) : GattOp()
    }

    private val opQueue = ArrayDeque<GattOp>()
    private var opInFlight = false
    private var awaitingCpIndication = false
    private var cpIndicationTimeoutJob: Job? = null
    private var resistanceOpcodeUnsupported = false
    private var lastDesiredErgWatts: Int? = null
    private var lastDesiredResistanceLevel: Float? = null

    private val crankTracker = CrankCadenceTracker()
    private val auxPendingNotifyChars = ArrayDeque<BluetoothGattCharacteristic>()
    private var lastWheelRevs: Long? = null
    private var lastWheelTime: Int? = null
    private var lastGradeSentTimeMs = 0L
    private var lastSentGrade = Float.NaN

    init {
        refreshEnvironmentState()
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasBlePermissions(): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun refreshEnvironmentState() {
        val adapter = bluetoothAdapter
        val available = adapter != null &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val enabled = adapter?.isEnabled == true
        val perms = hasBlePermissions()
        _uiState.update {
            it.copy(
                bluetoothAvailable = available,
                bluetoothEnabled = enabled,
                hasPermissions = perms,
                statusMessage = when {
                    !available -> "BLE hardware unavailable on this device — use On-Screen Pedals"
                    !perms -> "Grant Bluetooth permission to scan smart trainers"
                    !enabled -> "Enable Bluetooth to connect an e-bike / smart trainer"
                    it.connectionState == BleConnectionState.CONNECTED ->
                        "Connected to ${it.connectedDeviceName ?: "Trainer"}"
                    else -> "Ready to scan FTMS / CSC trainers"
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        refreshEnvironmentState()
        val adapter = bluetoothAdapter ?: return
        if (!hasBlePermissions() || !adapter.isEnabled) return

        stopScan()
        scanner = adapter.bluetoothLeScanner
        if (scanner == null) return

        _uiState.update {
            it.copy(
                isScanning = true,
                connectionState = if (it.connectionState == BleConnectionState.CONNECTED) {
                    BleConnectionState.CONNECTED
                } else {
                    BleConnectionState.SCANNING
                },
                discoveredDevices = emptyList(),
                statusMessage = "Scanning for FTMS trainers & Heart Rate Monitors..."
            )
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        // Scan unfiltered in the foreground and filter in scanCallback so 128-bit UUID devices
        // (such as JetBlack Smart Turn / Sterzo steering blocks) are always discovered even when
        // their service UUID is only in the scan response or omitted from legacy ADV packets.
        scanner?.startScan(emptyList(), settings, scanCallback)
        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch(Dispatchers.Main) {
            delay(12_000L)
            if (_uiState.value.isScanning) {
                stopScan()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanTimeoutJob?.cancel()
        if (hasBlePermissions()) {
            try {
                scanner?.stopScan(scanCallback)
            } catch (e: Exception) {
                Log.w(tag, "stopScan error: ${e.message}")
            }
        }
        _uiState.update {
            if (it.isScanning || it.connectionState == BleConnectionState.SCANNING) {
                it.copy(
                    isScanning = false,
                    connectionState = if (it.connectionState == BleConnectionState.SCANNING) {
                        BleConnectionState.DISCONNECTED
                    } else {
                        it.connectionState
                    },
                    statusMessage = if (it.discoveredDevices.isEmpty()) {
                        "No BLE trainers or HRMs found nearby"
                    } else {
                        "Select a trainer or HRM to connect"
                    }
                )
            } else {
                it
            }
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val record = result.scanRecord
            val uuids = record?.serviceUuids.orEmpty()
            val hasFtms = uuids.contains(ParcelUuid(FtmsUuids.FTMS_SERVICE))
            val hasCsc = uuids.contains(ParcelUuid(FtmsUuids.CSC_SERVICE))
            val hasCps = uuids.contains(ParcelUuid(FtmsUuids.CPS_SERVICE))
            val hasHrm = uuids.contains(ParcelUuid(FtmsUuids.HEART_RATE_SERVICE))
            val devName = (record?.deviceName ?: device.name).orEmpty().trim()
            val lowerName = devName.lowercase()
            val hasShifter = uuids.contains(ParcelUuid(FtmsUuids.ZWIFT_CLICK_SERVICE)) ||
                (uuids.contains(ParcelUuid(FtmsUuids.BLE_HID_SERVICE)) &&
                    (lowerName.contains("click") || lowerName.contains("play") || lowerName.contains("shift") || lowerName.contains("zwift") || lowerName.contains("remote") || lowerName.contains("gamepad"))) ||
                lowerName.contains("zwift click") || lowerName.contains("zwift play")
            val hasSteering = isSteeringBlockCandidate(
                hasSteeringUuid = uuids.contains(ParcelUuid(FtmsUuids.STEERING_SERVICE)),
                devName = devName,
                hasFtms = hasFtms,
                hasCsc = hasCsc,
                hasCps = hasCps
            )
            val isTreadmill = hasFtms && (
                FtmsProtocol.isTreadmillServiceData(record?.getServiceData(ParcelUuid(FtmsUuids.FTMS_SERVICE))) ||
                    lowerName.contains("treadmill") || lowerName.contains("xv9") || lowerName.contains("everlast")
                )

            // Strictly show only cycling/treadmill devices, HRMs, BLE shifters, and BLE steering blocks
            if (!hasFtms && !hasCsc && !hasCps && !hasHrm && !hasShifter && !hasSteering) return

            val entry = ScannedTrainerDevice(
                name = devName.ifBlank {
                    when {
                        hasSteering -> "BLE Steering Block"
                        hasShifter -> "BLE Shifter"
                        hasHrm -> "BLE Heart Rate Monitor"
                        else -> "BLE Cycling Sensor"
                    }
                },
                address = device.address,
                rssi = result.rssi,
                supportsFtms = hasFtms,
                supportsCsc = hasCsc,
                supportsCps = hasCps,
                supportsHrm = hasHrm,
                supportsShifter = hasShifter,
                supportsSteering = hasSteering,
                isTreadmill = isTreadmill,
                device = device
            )

            _uiState.update { state ->
                val updated = state.discoveredDevices
                    .filterNot { it.address == entry.address }
                    .plus(entry)
                    .sortedWith(
                        compareByDescending<ScannedTrainerDevice> {
                            it.supportsFtms || it.supportsCsc || it.supportsCps || it.supportsHrm
                        }.thenByDescending { it.rssi }
                    )
                state.copy(discoveredDevices = updated)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _uiState.update {
                it.copy(
                    isScanning = false,
                    connectionState = if (it.connectionState == BleConnectionState.SCANNING) {
                        BleConnectionState.DISCONNECTED
                    } else {
                        it.connectionState
                    },
                    statusMessage = "BLE scan failed (code $errorCode)"
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(scanned: ScannedTrainerDevice) {
        if (!hasBlePermissions()) return
        stopScan()

        // If user taps a BLE steering block (JetBlack Smart Turn / Elite Sterzo), connect on Slot 5
        if (scanned.supportsSteering && !scanned.supportsFtms && !scanned.supportsCsc && !scanned.supportsCps) {
            connectSteering(scanned)
            return
        }

        // If user taps a BLE shifter (Zwift Click / Play / BLE remote), connect it on the dedicated Shifter GATT slot
        if (scanned.supportsShifter && !scanned.supportsFtms && !scanned.supportsCsc && !scanned.supportsCps) {
            connectShifter(scanned)
            return
        }

        // If user taps an HRM-only peripheral, connect it on the dedicated HRM GATT slot
        if (scanned.supportsHrm && !scanned.supportsFtms && !scanned.supportsCsc && !scanned.supportsCps) {
            connectHrm(scanned)
            return
        }

        // If a primary trainer is already connected and user taps a standalone power/cadence sensor,
        // connect it into the 3rd auxiliary BLE slot without dropping the trainer!
        if (_uiState.value.connectionState == BleConnectionState.CONNECTED &&
            !scanned.supportsFtms &&
            (scanned.supportsCps || scanned.supportsCsc)
        ) {
            connectAuxSensor(scanned)
            return
        }

        disconnectTrainerOnly()

        val device: BluetoothDevice = scanned.device
            ?: bluetoothAdapter?.getRemoteDevice(scanned.address)
            ?: return

        _uiState.update {
            it.copy(
                connectionState = BleConnectionState.CONNECTING,
                connectedDeviceName = scanned.name,
                connectedDeviceAddress = scanned.address,
                statusMessage = "Connecting to ${scanned.name}..."
            )
        }

        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    fun connectHrm(scanned: ScannedTrainerDevice) {
        if (!hasBlePermissions()) return
        stopScan()
        disconnectHrm()

        val device: BluetoothDevice = scanned.device
            ?: bluetoothAdapter?.getRemoteDevice(scanned.address)
            ?: return

        _uiState.update {
            it.copy(
                hrmConnectionState = BleConnectionState.CONNECTING,
                connectedHrmName = scanned.name,
                connectedHrmAddress = scanned.address,
                statusMessage = "Connecting HRM ${scanned.name}..."
            )
        }

        hrmGatt = device.connectGatt(context, false, hrmGattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    /**
     * Connects a 3rd simultaneous BLE sensor (standalone Power Meter or Cadence/Speed sensor)
     * alongside an active Smart Trainer and Heart Rate Monitor.
     */
    @SuppressLint("MissingPermission")
    fun connectAuxSensor(scanned: ScannedTrainerDevice) {
        if (!hasBlePermissions()) return
        stopScan()
        disconnectAuxSensor()

        val device: BluetoothDevice = scanned.device
            ?: bluetoothAdapter?.getRemoteDevice(scanned.address)
            ?: return

        _uiState.update {
            it.copy(
                auxConnectionState = BleConnectionState.CONNECTING,
                connectedAuxName = scanned.name,
                connectedAuxAddress = scanned.address,
                statusMessage = "Connecting sensor ${scanned.name}..."
            )
        }

        auxSensorGatt = device.connectGatt(context, false, auxGattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    /**
     * Connects a dedicated BLE Shifter (Zwift Click / Play or BLE HID remote) on Slot 4
     * to shift virtual gears up/down without interfering with Trainer, HRM, or Aux Power.
     */
    @SuppressLint("MissingPermission")
    fun connectShifter(scanned: ScannedTrainerDevice) {
        if (!hasBlePermissions()) return
        stopScan()
        disconnectShifter()

        val device: BluetoothDevice = scanned.device
            ?: bluetoothAdapter?.getRemoteDevice(scanned.address)
            ?: return

        _uiState.update {
            it.copy(
                shifterConnectionState = BleConnectionState.CONNECTING,
                connectedShifterName = scanned.name,
                connectedShifterAddress = scanned.address,
                statusMessage = "Connecting shifter ${scanned.name}..."
            )
        }

        shifterGatt = device.connectGatt(context, false, shifterGattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    /**
     * Connects a BLE Steering Block (JetBlack Smart Turn Block / Elite Sterzo Smart) on Slot 5.
     */
    @SuppressLint("MissingPermission")
    fun connectSteering(scanned: ScannedTrainerDevice) {
        if (!hasBlePermissions()) return
        stopScan()
        disconnectSteering()

        val device: BluetoothDevice = scanned.device
            ?: bluetoothAdapter?.getRemoteDevice(scanned.address)
            ?: return

        _uiState.update {
            it.copy(
                steeringConnectionState = BleConnectionState.CONNECTING,
                connectedSteeringName = scanned.name,
                connectedSteeringAddress = scanned.address,
                statusMessage = "Connecting steering block ${scanned.name}..."
            )
        }

        steeringGatt = device.connectGatt(context, false, steeringGattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun recenterBleSteering() {
        steeringZeroAngleDeg = lastRawSteeringAngleDeg
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    steeringAngleDeg = 0f,
                    steeringNormalized = 0f
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        disconnectTrainerOnly()
        disconnectHrm()
        disconnectAuxSensor()
        disconnectShifter()
        disconnectSteering()
    }

    @SuppressLint("MissingPermission")
    fun disconnectTrainerOnly() {
        cpIndicationTimeoutJob?.cancel()
        awaitingCpIndication = false
        opQueue.clear()
        opInFlight = false
        controlPointChar = null
        wahooControlChar = null
        resistanceOpcodeUnsupported = false
        lastDesiredErgWatts = null
        lastDesiredResistanceLevel = null
        crankTracker.clearSource("PRIMARY_CSC")
        crankTracker.clearSource("PRIMARY_CPS")
        lastWheelRevs = null
        lastWheelTime = null
        lastSentGrade = Float.NaN

        gatt?.let { active ->
            if (hasBlePermissions()) {
                try {
                    active.disconnect()
                    active.close()
                } catch (e: Exception) {
                    Log.w(tag, "disconnect error: ${e.message}")
                }
            }
        }
        gatt = null

        _uiState.update {
            it.copy(
                connectionState = BleConnectionState.DISCONNECTED,
                connectedDeviceName = null,
                connectedDeviceAddress = null,
                supportsResistanceControl = false,
                isTreadmill = false,
                telemetry = it.telemetry.copy(
                    powerWatts = 0,
                    cadenceRpm = 0,
                    trainerSpeedKmh = 0f,
                    resistanceLevel = 0,
                    lastPacketMillis = 0L,
                    lastSentGradePercent = 0f,
                    lastSentHexCommand = "--",
                    controlGranted = false,
                    treadmillSpeedKmh = 0f,
                    treadmillInclinePercent = 0f,
                    treadmillDistanceMeters = 0,
                    treadmillElevationGainMeters = 0f,
                    lastTreadmillPacketMillis = 0L,
                    lastSentTargetSpeedKmh = 0f,
                    lastSentInclinePercent = 0f
                ),
                statusMessage = if (it.hrmConnectionState == BleConnectionState.CONNECTED) {
                    "HRM connected (${it.connectedHrmName})"
                } else {
                    "Disconnected from trainer"
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectHrm() {
        hrmGatt?.let { active ->
            if (hasBlePermissions()) {
                try {
                    active.disconnect()
                    active.close()
                } catch (e: Exception) {
                    Log.w(tag, "disconnectHrm error: ${e.message}")
                }
            }
        }
        hrmGatt = null

        _uiState.update {
            it.copy(
                hrmConnectionState = BleConnectionState.DISCONNECTED,
                connectedHrmName = null,
                connectedHrmAddress = null,
                telemetry = it.telemetry.copy(
                    heartRateBpm = 0,
                    lastHrmPacketMillis = 0L
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectAuxSensor() {
        auxPendingNotifyChars.clear()
        crankTracker.clearSource("AUX_CSC")
        crankTracker.clearSource("AUX_CPS")
        auxSensorGatt?.let { active ->
            if (hasBlePermissions()) {
                try {
                    active.disconnect()
                    active.close()
                } catch (e: Exception) {
                    Log.w(tag, "disconnectAuxSensor error: ${e.message}")
                }
            }
        }
        auxSensorGatt = null

        _uiState.update {
            it.copy(
                auxConnectionState = BleConnectionState.DISCONNECTED,
                connectedAuxName = null,
                connectedAuxAddress = null
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectShifter() {
        shifterGatt?.let { active ->
            if (hasBlePermissions()) {
                try {
                    active.disconnect()
                    active.close()
                } catch (e: Exception) {
                    Log.w(tag, "disconnectShifter error: ${e.message}")
                }
            }
        }
        shifterGatt = null

        _uiState.update {
            it.copy(
                shifterConnectionState = BleConnectionState.DISCONNECTED,
                connectedShifterName = null,
                connectedShifterAddress = null
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectSteering() {
        steeringOpQueue.clear()
        steeringOpInFlight = false
        steeringControlChar = null
        steeringZeroAngleDeg = 0f
        lastRawSteeringAngleDeg = 0f
        steeringGatt?.let { active ->
            if (hasBlePermissions()) {
                try {
                    active.disconnect()
                    active.close()
                } catch (e: Exception) {
                    Log.w(tag, "disconnectSteering error: ${e.message}")
                }
            }
        }
        steeringGatt = null

        _uiState.update {
            it.copy(
                steeringConnectionState = BleConnectionState.DISCONNECTED,
                connectedSteeringName = null,
                connectedSteeringAddress = null,
                telemetry = it.telemetry.copy(
                    steeringAngleDeg = 0f,
                    steeringNormalized = 0f,
                    lastSteeringPacketMillis = 0L
                )
            )
        }
    }

    private val shifterGattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                _uiState.update {
                    it.copy(
                        shifterConnectionState = BleConnectionState.CONNECTED,
                        statusMessage = "BLE Shifter connected (${it.connectedShifterName ?: "Shifter"})"
                    )
                }
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                disconnectShifter()
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return

            // 1. Zwift Click / Play custom GATT service
            val zwiftSvc = g.getService(FtmsUuids.ZWIFT_CLICK_SERVICE)
            if (zwiftSvc != null) {
                val notifyChar = zwiftSvc.getCharacteristic(FtmsUuids.ZWIFT_CLICK_NOTIFY_CHAR)
                if (notifyChar != null) {
                    g.setCharacteristicNotification(notifyChar, true)
                    notifyChar.getDescriptor(FtmsUuids.CCC_DESCRIPTOR)?.let { desc ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            g.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                        } else {
                            @Suppress("DEPRECATION")
                            desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            g.writeDescriptor(desc)
                        }
                    }
                }
                // Send Zwift Click "RideOn" handshake to wake button notifications
                val writeChar = zwiftSvc.getCharacteristic(FtmsUuids.ZWIFT_CLICK_WRITE_CHAR)
                if (writeChar != null) {
                    val handshake = "RideOn".toByteArray(Charsets.US_ASCII)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        g.writeCharacteristic(writeChar, handshake, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
                    } else {
                        @Suppress("DEPRECATION")
                        writeChar.value = handshake
                        @Suppress("DEPRECATION")
                        g.writeCharacteristic(writeChar)
                    }
                }
                return
            }

            // 2. Fallback: BLE HID Report characteristics
            val hidSvc = g.getService(FtmsUuids.BLE_HID_SERVICE)
            hidSvc?.characteristics
                ?.filter { it.uuid == FtmsUuids.BLE_HID_REPORT_CHAR }
                ?.forEach { reportChar ->
                    g.setCharacteristicNotification(reportChar, true)
                    reportChar.getDescriptor(FtmsUuids.CCC_DESCRIPTOR)?.let { desc ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            g.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                        } else {
                            @Suppress("DEPRECATION")
                            desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            g.writeDescriptor(desc)
                        }
                    }
                }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            val data = characteristic.value ?: return
            handleShifterBytes(data)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleShifterBytes(value)
        }
    }

    internal fun handleShifterBytes(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastShifterEventMs < 160L) return // debounce

        val delta = decodeShifterDelta(bytes)
        if (delta != 0) {
            lastShifterEventMs = now
            _shiftEvents.tryEmit(delta)
        }
    }

    private fun loadSterzoChallengeTable(): ByteArray? {
        sterzoChallengeTable?.let { return it }
        return runCatching {
            context.assets.open("sterzo-challenge-codes.dat").use { it.readBytes() }
        }.onSuccess {
            sterzoChallengeTable = it
        }.onFailure {
            Log.w(tag, "Failed to load sterzo-challenge-codes.dat: ${it.message}")
        }.getOrNull()
    }

    private fun enqueueSteeringOp(op: GattOp) {
        steeringOpQueue.addLast(op)
        if (!steeringOpInFlight) processNextSteeringOp()
    }

    @SuppressLint("MissingPermission")
    private fun processNextSteeringOp() {
        if (steeringOpInFlight) return
        val activeGatt = steeringGatt ?: run {
            steeringOpQueue.clear()
            steeringOpInFlight = false
            return
        }
        if (steeringOpQueue.isEmpty() || !hasBlePermissions()) {
            steeringOpInFlight = false
            return
        }
        val next = steeringOpQueue.removeFirst()
        steeringOpInFlight = true
        when (next) {
            is GattOp.EnableNotification -> {
                activeGatt.setCharacteristicNotification(next.characteristic, true)
                val ccc = next.characteristic.getDescriptor(FtmsUuids.CCC_DESCRIPTOR)
                val value = if (next.indicate) {
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                } else {
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                }
                if (ccc == null || !writeDescriptorCompat(activeGatt, ccc, value)) {
                    steeringOpInFlight = false
                    processNextSteeringOp()
                }
            }
            is GattOp.WriteCharacteristic -> {
                if (!writeCharacteristicCompat(activeGatt, next.characteristic, next.payload)) {
                    steeringOpInFlight = false
                    processNextSteeringOp()
                }
            }
        }
    }

    private val steeringGattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _uiState.update {
                    it.copy(
                        steeringConnectionState = BleConnectionState.CONNECTED,
                        statusMessage = "Steering block connected (${it.connectedSteeringName ?: "Steering"})"
                    )
                }
                if (hasBlePermissions()) g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                scope.launch(Dispatchers.Main) {
                    disconnectSteering()
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val steerSvc = g.getService(FtmsUuids.STEERING_SERVICE)
            if (steerSvc == null) {
                Log.w(tag, "Steering service 347b0001 not found on ${g.device.address}; services=${g.services.map { it.uuid }}")
                return
            }
            val angleChar = steerSvc.getCharacteristic(FtmsUuids.STEERING_ANGLE_CHAR)
            val cpChar = steerSvc.getCharacteristic(FtmsUuids.STEERING_CONTROL_POINT_CHAR)
            val challengeChar = steerSvc.getCharacteristic(FtmsUuids.STEERING_CHALLENGE_CHAR)
            steeringControlChar = cpChar

            scope.launch(Dispatchers.Main) {
                steeringOpQueue.clear()
                steeringOpInFlight = false
                if (challengeChar != null) enqueueSteeringOp(GattOp.EnableNotification(challengeChar, indicate = true))
                if (angleChar != null) enqueueSteeringOp(GattOp.EnableNotification(angleChar, indicate = false))
                if (cpChar != null && challengeChar != null) {
                    enqueueSteeringOp(GattOp.WriteCharacteristic(cpChar, FtmsProtocol.steeringChallengeRequestPacket()))
                }
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            scope.launch(Dispatchers.Main) {
                steeringOpInFlight = false
                processNextSteeringOp()
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            scope.launch(Dispatchers.Main) {
                steeringOpInFlight = false
                processNextSteeringOp()
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            val data = characteristic.value ?: return
            handleSteeringBytes(characteristic.uuid, data)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleSteeringBytes(characteristic.uuid, value)
        }
    }

    internal fun handleSteeringBytes(uuid: java.util.UUID, bytes: ByteArray) {
        when (uuid) {
            FtmsUuids.STEERING_CHALLENGE_CHAR -> {
                val challengeCode = FtmsProtocol.parseSteeringChallengeCode(bytes) ?: return
                val table = loadSterzoChallengeTable() ?: return
                val resp = FtmsProtocol.buildSteeringChallengeResponsePacket(challengeCode, table) ?: return
                val cp = steeringControlChar ?: return
                scope.launch(Dispatchers.Main) {
                    enqueueSteeringOp(GattOp.WriteCharacteristic(cp, resp))
                    enqueueSteeringOp(GattOp.WriteCharacteristic(cp, FtmsProtocol.steeringActivatePacket()))
                }
            }
            FtmsUuids.STEERING_ANGLE_CHAR -> {
                val rawDeg = FtmsProtocol.parseSteeringAngleDegrees(bytes) ?: return
                lastRawSteeringAngleDeg = rawDeg
                val deltaDeg = rawDeg - steeringZeroAngleDeg
                val normalized = SteeringSensorManager.computeNormalizedSteer(deltaDeg)
                val now = System.currentTimeMillis()
                _uiState.update { state ->
                    state.copy(
                        telemetry = state.telemetry.copy(
                            steeringAngleDeg = deltaDeg,
                            steeringNormalized = normalized,
                            lastSteeringPacketMillis = now
                        )
                    )
                }
            }
        }
    }

    companion object {
        fun isSteeringBlockCandidate(
            hasSteeringUuid: Boolean,
            devName: String,
            hasFtms: Boolean,
            hasCsc: Boolean,
            hasCps: Boolean
        ): Boolean {
            if (hasSteeringUuid) return true
            val lower = devName.lowercase()
            if (lower.contains("sterzo") || lower.contains("smart turn") || lower.contains("turn block") || lower.contains("steer")) {
                return true
            }
            return lower.contains("jetblack") && !hasFtms && !hasCsc && !hasCps
        }
        /**
         * Decodes Zwift Click (opcode 0x37 protobuf button state: field 1 = plus, field 2 = minus)
         * and generic 1-2 byte BLE HID shifter packets into +1 (shift up), -1 (shift down), or 0.
         */
        fun decodeShifterDelta(bytes: ByteArray): Int {
            if (bytes.isEmpty()) return 0
            // Zwift Click button state notification starts with 0x37
            if (bytes[0] == 0x37.toByte() && bytes.size >= 5) {
                val plusState = bytes[2].toInt() and 0xFF
                val minusState = bytes[4].toInt() and 0xFF
                // Zwift Click uses 0x00 for pressed, 0x01 for released
                if (plusState == 0 && minusState != 0) return +1
                if (minusState == 0 && plusState != 0) return -1
                return 0
            }
            // Generic BLE HID / 2-button shifter report
            val b0 = bytes[0].toInt() and 0xFF
            return when (b0) {
                0x01, 0x2E, 0x52, 0xE9 -> +1 // Up / Plus / Vol+
                0x02, 0x2D, 0x51, 0xEA -> -1 // Down / Minus / Vol-
                else -> 0
            }
        }
    }

    /**
     * Isolates cumulative crank revolution state per BLE GATT source and enforces strict
     * cadence source priority: Dedicated Aux Crank > Primary Crank > Trainer FTMS estimate.
     */
    class CrankCadenceTracker {
        private data class SourceState(
            var lastRevs: Int? = null,
            var lastTime1024: Int? = null,
            var lastCadenceRpm: Int = 0,
            var lastActiveCrankMs: Long = 0L,
            val recentWindow: ArrayDeque<Int> = ArrayDeque()
        )

        private val sources = mutableMapOf<String, SourceState>()

        @Synchronized
        fun clearSource(sourceKey: String) {
            sources.remove(sourceKey)
        }

        @Synchronized
        fun onCrankSample(
            sourceKey: String,
            crankRevs: Int,
            crankTime1024: Int,
            nowMs: Long
        ): Int? {
            val st = sources.getOrPut(sourceKey) { SourceState() }
            val prevRevs = st.lastRevs
            val prevTime = st.lastTime1024

            if (prevRevs == null || prevTime == null) {
                st.lastRevs = crankRevs
                st.lastTime1024 = crankTime1024
                st.lastActiveCrankMs = nowMs
                return null
            }

            val deltaRevs = (crankRevs - prevRevs) and 0xFFFF
            val deltaTime = (crankTime1024 - prevTime) and 0xFFFF

            if (deltaRevs == 0) {
                // Coasting or duplicate notification between pedal strokes:
                // do NOT overwrite lastTime1024 unless revolutions actually advanced!
                return if (st.lastActiveCrankMs > 0L && nowMs - st.lastActiveCrankMs > 2_800L) {
                    st.lastCadenceRpm = 0
                    st.recentWindow.clear()
                    0
                } else {
                    null
                }
            }

            st.lastRevs = crankRevs
            st.lastTime1024 = crankTime1024

            if (deltaTime <= 0) return null
            val seconds = deltaTime / 1024f
            // Guard against implausible multi-minute wraparound bursts
            if (seconds < 0.18f || seconds > 8.0f) return null

            val rawRpm = ((deltaRevs / seconds) * 60f).roundToInt().coerceIn(0, 220)
            st.lastActiveCrankMs = nowMs
            st.recentWindow.addLast(rawRpm)
            while (st.recentWindow.size > 3) {
                st.recentWindow.removeFirst()
            }
            val smoothed = if (st.recentWindow.size == 3) {
                val sorted = st.recentWindow.sorted()
                ((sorted[1] * 2 + rawRpm) / 3.0f).roundToInt()
            } else {
                st.recentWindow.average().roundToInt()
            }
            st.lastCadenceRpm = smoothed
            return smoothed
        }

        @Synchronized
        fun resolvePreferredCadence(
            nowMs: Long,
            trainerFtmsCadenceRpm: Int? = null,
            fallbackCurrentRpm: Int = 0
        ): Pair<Int, String> {
            val freshWindowMs = 4_800L
            val auxCsc = sources["AUX_CSC"]?.takeIf { nowMs - it.lastActiveCrankMs <= freshWindowMs }
            val auxCps = sources["AUX_CPS"]?.takeIf { nowMs - it.lastActiveCrankMs <= freshWindowMs }
            val auxActive = listOfNotNull(auxCsc, auxCps).maxByOrNull { it.lastActiveCrankMs }
            if (auxActive != null) {
                return auxActive.lastCadenceRpm to "Aux Crank"
            }

            val priCsc = sources["PRIMARY_CSC"]?.takeIf { nowMs - it.lastActiveCrankMs <= freshWindowMs }
            val priCps = sources["PRIMARY_CPS"]?.takeIf { nowMs - it.lastActiveCrankMs <= freshWindowMs }
            val priActive = listOfNotNull(priCsc, priCps).maxByOrNull { it.lastActiveCrankMs }
            if (priActive != null) {
                return priActive.lastCadenceRpm to "Crank Sensor"
            }

            if (trainerFtmsCadenceRpm != null) {
                return trainerFtmsCadenceRpm.coerceIn(0, 220) to "Trainer FTMS"
            }
            return fallbackCurrentRpm to "--"
        }
    }

    private fun ensureControlQueued(cp: BluetoothGattCharacteristic) {
        if (_uiState.value.telemetry.controlGranted) return
        val alreadyQueued = opQueue.any {
            it is GattOp.WriteCharacteristic &&
                it.characteristic.uuid == FtmsUuids.FTMS_CONTROL_POINT &&
                it.payload.isNotEmpty() &&
                it.payload[0] == 0x00.toByte()
        }
        if (!alreadyQueued) {
            opQueue.addLast(
                GattOp.WriteCharacteristic(
                    characteristic = cp,
                    payload = FtmsProtocol.requestControlPacket(),
                    awaitCpIndication = true
                )
            )
            // SAFETY: never auto-send Start/Resume (0x07) to a treadmill — that would start the belt.
            // The Run mode starts the belt explicitly via startTreadmillBelt().
            if (!_uiState.value.isTreadmill) {
                opQueue.addLast(
                    GattOp.WriteCharacteristic(
                        characteristic = cp,
                        payload = FtmsProtocol.startOrResumePacket(),
                        awaitCpIndication = true
                    )
                )
            }
        }
    }

    private fun removePendingCpOpcode(opcode: Byte) {
        val iter = opQueue.iterator()
        while (iter.hasNext()) {
            val item = iter.next()
            if (item is GattOp.WriteCharacteristic &&
                item.characteristic.uuid == FtmsUuids.FTMS_CONTROL_POINT &&
                item.payload.isNotEmpty() &&
                item.payload[0] == opcode
            ) {
                iter.remove()
            }
        }
    }

    /**
     * Automatically varies trainer resistance based on simulated virtual track incline.
     * Throttled to avoid saturating the BLE GATT queue.
     */
    fun updateSimulatedIncline(gradePercent: Float, forceSend: Boolean = false) {
        val state = _uiState.value
        if (state.connectionState != BleConnectionState.CONNECTED) return
        if (state.isTreadmill) return // bike simulation opcode is not meaningful for a treadmill
        val cp = controlPointChar
        val wahooCp = wahooControlChar
        if (cp == null && wahooCp == null) return

        val now = System.currentTimeMillis()
        val gradeDelta = if (lastSentGrade.isNaN()) 999f else kotlin.math.abs(gradePercent - lastSentGrade)
        if (!forceSend && (now - lastGradeSentTimeMs < 600L || gradeDelta < 0.25f)) {
            return
        }

        lastDesiredErgWatts = null
        lastDesiredResistanceLevel = null
        lastGradeSentTimeMs = now
        lastSentGrade = gradePercent
        val packet = if (cp != null) {
            val pkt = FtmsProtocol.buildSimulationParametersPacket(gradePercent)
            ensureControlQueued(cp)
            removePendingCpOpcode(0x11.toByte())
            enqueueOp(GattOp.WriteCharacteristic(cp, pkt, awaitCpIndication = true))
            pkt
        } else {
            val pkt = FtmsProtocol.wahooSetGradePacket(gradePercent)
            enqueueOp(GattOp.WriteCharacteristic(wahooCp!!, pkt, awaitCpIndication = false))
            pkt
        }
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    ergLocked = false,
                    lastSentGradePercent = gradePercent,
                    lastSentHexCommand = FtmsProtocol.toHexString(packet)
                )
            )
        }
    }

    /**
     * Sets target wattage in ERG mode (FTMS Opcode 0x05) for structured workouts and Ramp Tests.
     */
    fun setTargetPowerWatts(targetWatts: Int) {
        val state = _uiState.value
        if (state.connectionState != BleConnectionState.CONNECTED) return
        if (state.isTreadmill) return
        val cp = controlPointChar
        val wahooCp = wahooControlChar
        if (cp == null && wahooCp == null) return

        val clamped = targetWatts.coerceIn(0, 1500)
        lastDesiredErgWatts = clamped
        lastDesiredResistanceLevel = null
        lastSentGrade = Float.NaN
        val packet = if (cp != null) {
            val pkt = FtmsProtocol.buildTargetPowerPacket(clamped)
            ensureControlQueued(cp)
            removePendingCpOpcode(0x05.toByte())
            enqueueOp(GattOp.WriteCharacteristic(cp, pkt, awaitCpIndication = true))
            pkt
        } else {
            val pkt = FtmsProtocol.wahooSetTargetPowerPacket(clamped)
            enqueueOp(GattOp.WriteCharacteristic(wahooCp!!, pkt, awaitCpIndication = false))
            pkt
        }
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    lastSentTargetWatts = clamped,
                    lastSentHexCommand = FtmsProtocol.toHexString(packet)
                )
            )
        }
    }

    /**
     * Sets manual resistance level (1.0..20.0) when ERG mode is turned OFF during workouts.
     * Uses FTMS Opcode 0x04, automatically falling back to simulated slope if 0x04 is unsupported.
     */
    fun setTargetResistanceLevel(level: Float) {
        val state = _uiState.value
        if (state.connectionState != BleConnectionState.CONNECTED) return
        if (state.isTreadmill) return
        val cp = controlPointChar
        val wahooCp = wahooControlChar
        if (cp == null && wahooCp == null) return

        val clamped = level.coerceIn(1f, 20f)
        lastDesiredErgWatts = null
        lastDesiredResistanceLevel = clamped
        lastSentGrade = Float.NaN

        val packet = if (cp != null) {
            val pkt = if (resistanceOpcodeUnsupported) {
                val equivGrade = ((clamped - 4f) * 0.9f).coerceIn(-4f, 15f)
                FtmsProtocol.buildSimulationParametersPacket(equivGrade)
            } else {
                FtmsProtocol.buildTargetResistancePacket(clamped)
            }
            ensureControlQueued(cp)
            removePendingCpOpcode(pkt[0])
            enqueueOp(GattOp.WriteCharacteristic(cp, pkt, awaitCpIndication = true))
            pkt
        } else {
            val pkt = FtmsProtocol.wahooSetResistancePacket(clamped)
            enqueueOp(GattOp.WriteCharacteristic(wahooCp!!, pkt, awaitCpIndication = false))
            pkt
        }
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    ergLocked = false,
                    lastSentResistanceLevel = clamped,
                    lastSentHexCommand = FtmsProtocol.toHexString(packet)
                )
            )
        }
    }

    // ---------------------------------------------------------------------------------------
    // Treadmill control (FTMS 0x02 Target Speed, 0x03 Target Inclination, 0x07 Start, 0x08 Stop)
    // ---------------------------------------------------------------------------------------

    private fun treadmillControlPoint(): BluetoothGattCharacteristic? {
        val state = _uiState.value
        if (state.connectionState != BleConnectionState.CONNECTED || !state.isTreadmill) return null
        return controlPointChar
    }

    /** Sets closed-loop belt speed (km/h). Caller is responsible for clamping to the machine range. */
    fun setTreadmillTargetSpeed(speedKmh: Float) {
        val cp = treadmillControlPoint() ?: return
        val packet = FtmsProtocol.buildTargetSpeedPacket(speedKmh)
        ensureControlQueued(cp)
        removePendingCpOpcode(0x02.toByte())
        enqueueOp(GattOp.WriteCharacteristic(cp, packet, awaitCpIndication = true))
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    lastSentTargetSpeedKmh = speedKmh,
                    lastSentHexCommand = FtmsProtocol.toHexString(packet)
                )
            )
        }
    }

    /** Sets target inclination in percent (FTMS 0.1 % units). */
    fun setTreadmillTargetIncline(inclinePercent: Float) {
        val cp = treadmillControlPoint() ?: return
        val packet = FtmsProtocol.buildTargetInclinationPacket(inclinePercent)
        ensureControlQueued(cp)
        removePendingCpOpcode(0x03.toByte())
        enqueueOp(GattOp.WriteCharacteristic(cp, packet, awaitCpIndication = true))
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    lastSentInclinePercent = inclinePercent,
                    lastSentHexCommand = FtmsProtocol.toHexString(packet)
                )
            )
        }
    }

    /** Explicitly starts / resumes the belt (FTMS 0x07). Only ever called from a user action. */
    fun startTreadmillBelt() {
        val cp = treadmillControlPoint() ?: return
        ensureControlQueued(cp)
        removePendingCpOpcode(0x07.toByte())
        removePendingCpOpcode(0x08.toByte())
        enqueueOp(GattOp.WriteCharacteristic(cp, FtmsProtocol.startOrResumePacket(), awaitCpIndication = true))
    }

    /** Stops (or pauses) the belt (FTMS 0x08). Drops any queued speed/incline changes first. */
    fun stopTreadmillBelt(pause: Boolean) {
        val cp = treadmillControlPoint() ?: return
        removePendingCpOpcode(0x02.toByte())
        removePendingCpOpcode(0x03.toByte())
        removePendingCpOpcode(0x07.toByte())
        removePendingCpOpcode(0x08.toByte())
        ensureControlQueued(cp)
        val packet = FtmsProtocol.stopOrPausePacket(pause)
        enqueueOp(GattOp.WriteCharacteristic(cp, packet, awaitCpIndication = true))
        _uiState.update {
            it.copy(telemetry = it.telemetry.copy(lastSentHexCommand = FtmsProtocol.toHexString(packet)))
        }
    }

    private fun enqueueOp(op: GattOp) {
        opQueue.addLast(op)
        if (!opInFlight && !awaitingCpIndication) {
            processNextOp()
        }
    }

    @SuppressLint("MissingPermission")
    private fun processNextOp() {
        if (opInFlight || awaitingCpIndication) return
        val activeGatt = gatt ?: run {
            opQueue.clear()
            opInFlight = false
            awaitingCpIndication = false
            return
        }
        if (opQueue.isEmpty()) {
            opInFlight = false
            return
        }
        if (!hasBlePermissions()) {
            opQueue.clear()
            opInFlight = false
            awaitingCpIndication = false
            return
        }

        val next = opQueue.removeFirst()
        opInFlight = true
        when (next) {
            is GattOp.EnableNotification -> {
                activeGatt.setCharacteristicNotification(next.characteristic, true)
                val ccc = next.characteristic.getDescriptor(FtmsUuids.CCC_DESCRIPTOR)
                if (ccc != null) {
                    val value = if (next.indicate) {
                        BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                    } else {
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    }
                    val ok = writeDescriptorCompat(activeGatt, ccc, value)
                    if (!ok) {
                        opInFlight = false
                        if (next.retriesLeft > 0) {
                            opQueue.addFirst(next.copy(retriesLeft = next.retriesLeft - 1))
                            scope.launch(Dispatchers.Main) {
                                delay(90L)
                                processNextOp()
                            }
                        } else {
                            processNextOp()
                        }
                    }
                } else {
                    opInFlight = false
                    processNextOp()
                }
            }

            is GattOp.WriteCharacteristic -> {
                awaitingCpIndication = next.awaitCpIndication
                val ok = writeCharacteristicCompat(activeGatt, next.characteristic, next.payload)
                if (!ok) {
                    opInFlight = false
                    awaitingCpIndication = false
                    if (next.retriesLeft > 0) {
                        opQueue.addFirst(next.copy(retriesLeft = next.retriesLeft - 1))
                        scope.launch(Dispatchers.Main) {
                            delay(90L)
                            processNextOp()
                        }
                    } else {
                        processNextOp()
                    }
                } else if (next.awaitCpIndication) {
                    cpIndicationTimeoutJob?.cancel()
                    cpIndicationTimeoutJob = scope.launch(Dispatchers.Main) {
                        delay(750L)
                        if (awaitingCpIndication) {
                            awaitingCpIndication = false
                            processNextOp()
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun writeDescriptorCompat(
        activeGatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeGatt.writeDescriptor(descriptor, value) == BluetoothGatt.GATT_SUCCESS
        } else {
            descriptor.value = value
            activeGatt.writeDescriptor(descriptor)
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun writeCharacteristicCompat(
        activeGatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        payload: ByteArray
    ): Boolean {
        val props = characteristic.properties
        val writeType = if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeGatt.writeCharacteristic(
                characteristic,
                payload,
                writeType
            ) == BluetoothGatt.GATT_SUCCESS
        } else {
            characteristic.writeType = writeType
            characteristic.value = payload
            activeGatt.writeCharacteristic(characteristic)
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(activeGatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _uiState.update {
                    it.copy(
                        connectionState = BleConnectionState.CONNECTED,
                        statusMessage = "Discovering trainer services..."
                    )
                }
                if (hasBlePermissions()) {
                    activeGatt.discoverServices()
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                scope.launch(Dispatchers.Main) {
                    disconnectTrainerOnly()
                }
            }
        }

        override fun onServicesDiscovered(activeGatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return

            val ftmsService = activeGatt.getService(FtmsUuids.FTMS_SERVICE)
            val indoorBikeChar = ftmsService?.getCharacteristic(FtmsUuids.INDOOR_BIKE_DATA)
            val cpChar = ftmsService?.getCharacteristic(FtmsUuids.FTMS_CONTROL_POINT)
            val ftmsStatusChar = ftmsService?.getCharacteristic(FtmsUuids.FTMS_STATUS)
            val treadmillChar = ftmsService?.getCharacteristic(FtmsUuids.TREADMILL_DATA)
            val isTreadmill = treadmillChar != null &&
                indoorBikeChar == null

            val cscChar = activeGatt.getService(FtmsUuids.CSC_SERVICE)
                ?.getCharacteristic(FtmsUuids.CSC_MEASUREMENT)
            val cpsService = activeGatt.getService(FtmsUuids.CPS_SERVICE)
            val cpsChar = cpsService?.getCharacteristic(FtmsUuids.CPS_MEASUREMENT)
            val wahooChar = cpsService?.getCharacteristic(FtmsUuids.WAHOO_CONTROL_POINT)
            val hrmChar = activeGatt.getService(FtmsUuids.HEART_RATE_SERVICE)
                ?.getCharacteristic(FtmsUuids.HEART_RATE_MEASUREMENT)

            controlPointChar = cpChar
            wahooControlChar = wahooChar

            scope.launch(Dispatchers.Main) {
                cpIndicationTimeoutJob?.cancel()
                awaitingCpIndication = false
                opQueue.clear()
                opInFlight = false
                // Flag the machine type BEFORE queuing control so ensureControlQueued never auto-starts a belt
                _uiState.update { it.copy(isTreadmill = isTreadmill) }
                if (indoorBikeChar != null) enqueueOp(GattOp.EnableNotification(indoorBikeChar, false))
                if (treadmillChar != null) enqueueOp(GattOp.EnableNotification(treadmillChar, false))
                if (ftmsStatusChar != null) enqueueOp(GattOp.EnableNotification(ftmsStatusChar, false))
                if (cscChar != null) enqueueOp(GattOp.EnableNotification(cscChar, false))
                if (cpsChar != null) enqueueOp(GattOp.EnableNotification(cpsChar, false))
                if (hrmChar != null) enqueueOp(GattOp.EnableNotification(hrmChar, false))

                // Subscribe to any vendor-specific notify/indicate characteristics on smart trainers (e.g. ThinkRider XXPro)
                if (!isTreadmill) {
                    val stdServices = setOf(
                        "00001800", "00001801", "0000180a", "0000180f",
                        "00001826", "00001816", "00001818", "0000180d", "00001812"
                    )
                    val vendorChars = mutableListOf<String>()
                    for (svc in activeGatt.services) {
                        val prefix = svc.uuid.toString().lowercase().take(8)
                        if (prefix in stdServices) continue
                        for (ch in svc.characteristics) {
                            val props = ch.properties
                            val canNotify = (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                            val canIndicate = (props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                            if (canNotify || canIndicate) {
                                enqueueOp(GattOp.EnableNotification(ch, canIndicate && !canNotify))
                                vendorChars += ch.uuid.toString().take(8)
                            }
                        }
                    }
                    if (vendorChars.isNotEmpty()) {
                        Log.d(tag, "Subscribed vendor chars: $vendorChars")
                        _uiState.update { s ->
                            s.copy(telemetry = s.telemetry.copy(
                                trainerDiagHex = "Vendor: ${vendorChars.joinToString(",")}"
                            ))
                        }
                    }
                }

                if (cpChar != null) {
                    enqueueOp(GattOp.EnableNotification(cpChar, true))
                    enqueueOp(GattOp.WriteCharacteristic(cpChar, FtmsProtocol.requestControlPacket(), awaitCpIndication = true))
                    // SAFETY: treadmills only start when the runner explicitly presses Start in the Run mode
                    if (!isTreadmill) {
                        enqueueOp(GattOp.WriteCharacteristic(cpChar, FtmsProtocol.startOrResumePacket(), awaitCpIndication = true))
                    }
                } else if (wahooChar != null && !isTreadmill) {
                    val props = wahooChar.properties
                    val canInd = (props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                    val canNot = (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                    if (canInd || canNot) {
                        enqueueOp(GattOp.EnableNotification(wahooChar, canInd))
                    }
                    enqueueOp(GattOp.WriteCharacteristic(wahooChar, FtmsProtocol.wahooUnlockPacket(), awaitCpIndication = false))
                    enqueueOp(GattOp.WriteCharacteristic(wahooChar, FtmsProtocol.wahooSimModeInitPacket(), awaitCpIndication = false))
                }

                val hasResistance = cpChar != null || (wahooChar != null && !isTreadmill)
                _uiState.update {
                    it.copy(
                        supportsResistanceControl = hasResistance && !isTreadmill,
                        statusMessage = when {
                            isTreadmill && hasResistance -> "FTMS Treadmill active (Speed & Incline control ready)"
                            isTreadmill -> "FTMS Treadmill connected (read-only)"
                            cpChar != null -> "FTMS Smart Trainer active (ERG & Incline Ready)"
                            wahooChar != null -> "Wahoo CPS Trainer active (ERG & Incline Ready)"
                            else -> "BLE Cycling Sensor active"
                        }
                    )
                }
            }
        }

        override fun onDescriptorWrite(
            activeGatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            scope.launch(Dispatchers.Main) {
                opInFlight = false
                processNextOp()
            }
        }

        override fun onCharacteristicWrite(
            activeGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            scope.launch(Dispatchers.Main) {
                opInFlight = false
                if (status != BluetoothGatt.GATT_SUCCESS && awaitingCpIndication) {
                    cpIndicationTimeoutJob?.cancel()
                    awaitingCpIndication = false
                }
                if (!awaitingCpIndication) {
                    processNextOp()
                }
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            activeGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleCharacteristicBytes(characteristic.uuid, bytes, isAuxSensor = false)
        }

        override fun onCharacteristicChanged(
            activeGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristicBytes(characteristic.uuid, value, isAuxSensor = false)
        }
    }

    private fun handleCharacteristicBytes(
        uuid: java.util.UUID,
        bytes: ByteArray,
        isAuxSensor: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val prefix = if (isAuxSensor) "AUX" else "PRIMARY"
        when (uuid) {
            FtmsUuids.INDOOR_BIKE_DATA -> {
                val parsed = FtmsProtocol.parseIndoorBikeData(bytes) ?: return
                val prevRes = _uiState.value.telemetry.resistanceLevel
                val newRes = parsed.resistanceLevel
                if (newRes != null && newRes != prevRes && newRes > 0) {
                    _trainerResistanceEvents.tryEmit(newRes)
                }
                _uiState.update { state ->
                    val current = state.telemetry
                    val (resolvedCadence, sourceLabel) = crankTracker.resolvePreferredCadence(
                        nowMs = now,
                        trainerFtmsCadenceRpm = parsed.cadenceRpm,
                        fallbackCurrentRpm = current.cadenceRpm
                    )
                    state.copy(
                        telemetry = current.copy(
                            powerWatts = if (state.auxConnectionState == BleConnectionState.CONNECTED && current.powerWatts > 0) {
                                current.powerWatts
                            } else {
                                parsed.powerWatts ?: current.powerWatts
                            },
                            cadenceRpm = resolvedCadence,
                            cadenceSourceLabel = if (sourceLabel != "--") sourceLabel else current.cadenceSourceLabel,
                            trainerSpeedKmh = parsed.speedKmh ?: current.trainerSpeedKmh,
                            resistanceLevel = parsed.resistanceLevel ?: current.resistanceLevel,
                            lastPacketMillis = now
                        )
                    )
                }
            }

            FtmsUuids.TREADMILL_DATA -> {
                val parsed = FtmsProtocol.parseTreadmillData(bytes) ?: return
                _uiState.update { state ->
                    val current = state.telemetry
                    val useTreadmillHr = parsed.heartRateBpm != null &&
                        (state.hrmConnectionState != BleConnectionState.CONNECTED ||
                            now - current.lastHrmPacketMillis > 6_000L)
                    state.copy(
                        telemetry = current.copy(
                            treadmillSpeedKmh = parsed.speedKmh ?: current.treadmillSpeedKmh,
                            treadmillInclinePercent = parsed.inclinePercent ?: current.treadmillInclinePercent,
                            treadmillDistanceMeters = parsed.totalDistanceMeters ?: current.treadmillDistanceMeters,
                            treadmillElevationGainMeters = parsed.positiveElevationGainMeters
                                ?: current.treadmillElevationGainMeters,
                            trainerSpeedKmh = parsed.speedKmh ?: current.trainerSpeedKmh,
                            heartRateBpm = if (useTreadmillHr) parsed.heartRateBpm!! else current.heartRateBpm,
                            lastHrmPacketMillis = if (useTreadmillHr) now else current.lastHrmPacketMillis,
                            lastTreadmillPacketMillis = now,
                            lastPacketMillis = now
                        )
                    )
                }
            }

            FtmsUuids.FTMS_STATUS -> {
                val hex = bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
                _uiState.update { it.copy(telemetry = it.telemetry.copy(trainerDiagHex = "2ADA: [$hex]")) }
                val status = FtmsProtocol.parseFitnessMachineStatus(bytes) ?: return
                if (status is FitnessMachineStatus.ControlPermissionLost) {
                    _uiState.update {
                        it.copy(telemetry = it.telemetry.copy(controlGranted = false, ergLocked = false))
                    }
                }
                _machineStatusEvents.tryEmit(status)
            }

            FtmsUuids.CSC_MEASUREMENT -> {
                val parsed = FtmsProtocol.parseCscMeasurement(bytes) ?: return
                var newSpeed: Float? = null

                if (parsed.crankRevs != null && parsed.crankEventTime1024 != null) {
                    crankTracker.onCrankSample(
                        sourceKey = "${prefix}_CSC",
                        crankRevs = parsed.crankRevs,
                        crankTime1024 = parsed.crankEventTime1024,
                        nowMs = now
                    )
                }

                if (parsed.wheelRevs != null && parsed.wheelEventTime1024 != null) {
                    val prevRevs = lastWheelRevs
                    val prevTime = lastWheelTime
                    if (prevRevs != null && prevTime != null) {
                        val deltaRevs = parsed.wheelRevs - prevRevs
                        val deltaTime = (parsed.wheelEventTime1024 - prevTime) and 0xFFFF
                        if (deltaTime > 0 && deltaRevs > 0) {
                            val seconds = deltaTime / 1024f
                            val meters = deltaRevs * 2.105f
                            newSpeed = (meters / seconds) * 3.6f
                        }
                    }
                    lastWheelRevs = parsed.wheelRevs
                    lastWheelTime = parsed.wheelEventTime1024
                }

                _uiState.update { state ->
                    val current = state.telemetry
                    val (resolvedCadence, sourceLabel) = crankTracker.resolvePreferredCadence(
                        nowMs = now,
                        trainerFtmsCadenceRpm = null,
                        fallbackCurrentRpm = current.cadenceRpm
                    )
                    state.copy(
                        telemetry = current.copy(
                            cadenceRpm = resolvedCadence,
                            cadenceSourceLabel = if (sourceLabel != "--") sourceLabel else current.cadenceSourceLabel,
                            trainerSpeedKmh = newSpeed ?: current.trainerSpeedKmh,
                            lastPacketMillis = now
                        )
                    )
                }
            }

            FtmsUuids.CPS_MEASUREMENT -> {
                val parsed = FtmsProtocol.parseCpsMeasurement(bytes) ?: return
                if (parsed.crankRevs != null && parsed.crankEventTime1024 != null) {
                    crankTracker.onCrankSample(
                        sourceKey = "${prefix}_CPS",
                        crankRevs = parsed.crankRevs,
                        crankTime1024 = parsed.crankEventTime1024,
                        nowMs = now
                    )
                }

                _uiState.update { state ->
                    val current = state.telemetry
                    val (resolvedCadence, sourceLabel) = crankTracker.resolvePreferredCadence(
                        nowMs = now,
                        trainerFtmsCadenceRpm = null,
                        fallbackCurrentRpm = current.cadenceRpm
                    )
                    state.copy(
                        telemetry = current.copy(
                            powerWatts = parsed.powerWatts,
                            cadenceRpm = resolvedCadence,
                            cadenceSourceLabel = if (sourceLabel != "--") sourceLabel else current.cadenceSourceLabel,
                            lastPacketMillis = now
                        )
                    )
                }
            }

            FtmsUuids.FTMS_CONTROL_POINT -> {
                val resp = FtmsProtocol.parseControlPointResponse(bytes)
                scope.launch(Dispatchers.Main) {
                    cpIndicationTimeoutJob?.cancel()
                    val wasWaiting = awaitingCpIndication
                    awaitingCpIndication = false

                    if (resp != null) {
                        when {
                            resp.requestOpcode == 0x00 && resp.isSuccess -> {
                                _uiState.update {
                                    it.copy(telemetry = it.telemetry.copy(controlGranted = true))
                                }
                            }
                            resp.requestOpcode == 0x05 && resp.isSuccess -> {
                                _uiState.update {
                                    it.copy(telemetry = it.telemetry.copy(controlGranted = true, ergLocked = true))
                                }
                            }
                            resp.requestOpcode in listOf(0x02, 0x03, 0x07, 0x08) && resp.isSuccess -> {
                                _uiState.update {
                                    it.copy(telemetry = it.telemetry.copy(controlGranted = true))
                                }
                            }
                            resp.requestOpcode == 0x04 && resp.isNotSupported -> {
                                resistanceOpcodeUnsupported = true
                                lastDesiredResistanceLevel?.let { lvl ->
                                    setTargetResistanceLevel(lvl)
                                }
                            }
                            resp.isControlNotPermitted -> {
                                _uiState.update {
                                    it.copy(telemetry = it.telemetry.copy(controlGranted = false, ergLocked = false))
                                }
                                if (_uiState.value.isTreadmill) {
                                    // Console / another client owns the treadmill: let Run mode back off instead of fighting
                                    _machineStatusEvents.tryEmit(FitnessMachineStatus.ControlPermissionLost)
                                }
                                // Re-acquire control and replay the active ERG or resistance target
                                lastDesiredErgWatts?.let { w -> setTargetPowerWatts(w) }
                                lastDesiredResistanceLevel?.let { lvl -> setTargetResistanceLevel(lvl) }
                            }
                        }
                    }

                    if (wasWaiting && !opInFlight) {
                        processNextOp()
                    }
                }
            }

            FtmsUuids.HEART_RATE_MEASUREMENT -> {
                val bpm = FtmsProtocol.parseHeartRateMeasurement(bytes) ?: return
                _uiState.update { state ->
                    state.copy(
                        telemetry = state.telemetry.copy(
                            heartRateBpm = bpm,
                            lastHrmPacketMillis = now
                        )
                    )
                }
            }

            FtmsUuids.THINKRIDER_GEAR_CHAR -> {
                val hex = bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
                val gearVal = FtmsProtocol.parseThinkRiderVirtualGear(bytes)
                Log.d(tag, "ThinkRider 0xFD09 [$hex] -> gear=$gearVal")
                if (gearVal != null) {
                    _absoluteGearEvents.tryEmit(gearVal)
                    val label = if (gearVal > 0) "+$gearVal" else "$gearVal"
                    _uiState.update { state ->
                        state.copy(
                            telemetry = state.telemetry.copy(
                                trainerDiagHex = "XXPro Gear $label"
                            )
                        )
                    }
                }
            }

            else -> {
                val shortId = uuid.toString().take(8)
                val hex = bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
                Log.d(tag, "Vendor packet [$shortId]: $hex")
                _uiState.update { state ->
                    state.copy(
                        telemetry = state.telemetry.copy(
                            trainerDiagHex = "$shortId: [$hex]"
                        )
                    )
                }
            }
        }
    }

    private val hrmGattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(activeGatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _uiState.update {
                    it.copy(
                        hrmConnectionState = BleConnectionState.CONNECTED,
                        statusMessage = "Heart Rate Monitor connected"
                    )
                }
                if (hasBlePermissions()) {
                    activeGatt.discoverServices()
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                scope.launch(Dispatchers.Main) {
                    disconnectHrm()
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(activeGatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS || !hasBlePermissions()) return
            val hrChar = activeGatt.getService(FtmsUuids.HEART_RATE_SERVICE)
                ?.getCharacteristic(FtmsUuids.HEART_RATE_MEASUREMENT)
                ?: return

            activeGatt.setCharacteristicNotification(hrChar, true)
            val ccc = hrChar.getDescriptor(FtmsUuids.CCC_DESCRIPTOR) ?: return
            writeDescriptorCompat(activeGatt, ccc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            activeGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleCharacteristicBytes(characteristic.uuid, bytes)
        }

        override fun onCharacteristicChanged(
            activeGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristicBytes(characteristic.uuid, value)
        }
    }

    private val auxGattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(activeGatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _uiState.update {
                    it.copy(
                        auxConnectionState = BleConnectionState.CONNECTED,
                        statusMessage = "Power/Cadence sensor connected"
                    )
                }
                if (hasBlePermissions()) {
                    activeGatt.discoverServices()
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                scope.launch(Dispatchers.Main) {
                    disconnectAuxSensor()
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(activeGatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS || !hasBlePermissions()) return
            val cpsChar = activeGatt.getService(FtmsUuids.CPS_SERVICE)
                ?.getCharacteristic(FtmsUuids.CPS_MEASUREMENT)
            val cscChar = activeGatt.getService(FtmsUuids.CSC_SERVICE)
                ?.getCharacteristic(FtmsUuids.CSC_MEASUREMENT)

            auxPendingNotifyChars.clear()
            if (cpsChar != null) auxPendingNotifyChars.addLast(cpsChar)
            if (cscChar != null) auxPendingNotifyChars.addLast(cscChar)
            enableNextAuxNotification(activeGatt)
        }

        @SuppressLint("MissingPermission")
        private fun enableNextAuxNotification(activeGatt: BluetoothGatt) {
            if (!hasBlePermissions()) return
            while (auxPendingNotifyChars.isNotEmpty()) {
                val ch = auxPendingNotifyChars.removeFirst()
                activeGatt.setCharacteristicNotification(ch, true)
                val ccc = ch.getDescriptor(FtmsUuids.CCC_DESCRIPTOR)
                if (ccc != null) {
                    val ok = writeDescriptorCompat(activeGatt, ccc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    if (ok) return // wait for onDescriptorWrite before enabling next characteristic
                }
            }
        }

        override fun onDescriptorWrite(
            activeGatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            enableNextAuxNotification(activeGatt)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            activeGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleCharacteristicBytes(characteristic.uuid, bytes, isAuxSensor = true)
        }

        override fun onCharacteristicChanged(
            activeGatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristicBytes(characteristic.uuid, value, isAuxSensor = true)
        }
    }
}
