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

    private var scanner: BluetoothLeScanner? = null
    private var scanTimeoutJob: Job? = null
    private var gatt: BluetoothGatt? = null
    private var hrmGatt: BluetoothGatt? = null
    private var auxSensorGatt: BluetoothGatt? = null
    private var shifterGatt: BluetoothGatt? = null
    private var lastShifterEventMs = 0L
    private var controlPointChar: BluetoothGattCharacteristic? = null

    private sealed class GattOp {
        data class EnableNotification(
            val characteristic: BluetoothGattCharacteristic,
            val indicate: Boolean
        ) : GattOp()

        data class WriteCharacteristic(
            val characteristic: BluetoothGattCharacteristic,
            val payload: ByteArray
        ) : GattOp()
    }

    private val opQueue = ArrayDeque<GattOp>()
    private var opInFlight = false

    private var lastCrankRevs: Int? = null
    private var lastCrankTime: Int? = null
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

        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(ParcelUuid(FtmsUuids.FTMS_SERVICE)).build(),
            ScanFilter.Builder().setServiceUuid(ParcelUuid(FtmsUuids.CSC_SERVICE)).build(),
            ScanFilter.Builder().setServiceUuid(ParcelUuid(FtmsUuids.CPS_SERVICE)).build(),
            ScanFilter.Builder().setServiceUuid(ParcelUuid(FtmsUuids.HEART_RATE_SERVICE)).build(),
            ScanFilter.Builder().setServiceUuid(ParcelUuid(FtmsUuids.ZWIFT_CLICK_SERVICE)).build(),
            ScanFilter.Builder().setServiceUuid(ParcelUuid(FtmsUuids.BLE_HID_SERVICE)).build()
        )
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanner?.startScan(filters, settings, scanCallback)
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

            // Strictly show only cycling trainers/power/cadence sensors, HRMs, and BLE shifters
            if (!hasFtms && !hasCsc && !hasCps && !hasHrm && !hasShifter) return

            val entry = ScannedTrainerDevice(
                name = devName.ifBlank {
                    when {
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

    @SuppressLint("MissingPermission")
    fun disconnect() {
        disconnectTrainerOnly()
        disconnectHrm()
        disconnectAuxSensor()
        disconnectShifter()
    }

    @SuppressLint("MissingPermission")
    fun disconnectTrainerOnly() {
        opQueue.clear()
        opInFlight = false
        controlPointChar = null
        lastCrankRevs = null
        lastCrankTime = null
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
                telemetry = it.telemetry.copy(
                    powerWatts = 0,
                    cadenceRpm = 0,
                    trainerSpeedKmh = 0f,
                    resistanceLevel = 0,
                    lastPacketMillis = 0L,
                    lastSentGradePercent = 0f,
                    lastSentHexCommand = "--",
                    controlGranted = false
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

    companion object {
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
     * Automatically varies trainer resistance based on simulated virtual track incline.
     * Throttled to avoid saturating the BLE GATT queue.
     */
    fun updateSimulatedIncline(gradePercent: Float, forceSend: Boolean = false) {
        val state = _uiState.value
        if (state.connectionState != BleConnectionState.CONNECTED) return
        val cp = controlPointChar ?: return

        val now = System.currentTimeMillis()
        val gradeDelta = if (lastSentGrade.isNaN()) 999f else kotlin.math.abs(gradePercent - lastSentGrade)
        if (!forceSend && (now - lastGradeSentTimeMs < 600L || gradeDelta < 0.25f)) {
            return
        }

        lastGradeSentTimeMs = now
        lastSentGrade = gradePercent
        val packet = FtmsProtocol.buildSimulationParametersPacket(gradePercent)
        enqueueOp(GattOp.WriteCharacteristic(cp, packet))
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    lastSentGradePercent = gradePercent,
                    lastSentHexCommand = FtmsProtocol.toHexString(packet)
                )
            )
        }
    }

    /**
     * Sets target wattage in ERG mode (FTMS Opcode 0x05) for the FTP Ramp Test.
     */
    fun setTargetPowerWatts(targetWatts: Int) {
        val state = _uiState.value
        if (state.connectionState != BleConnectionState.CONNECTED) return
        val cp = controlPointChar ?: return

        val clamped = targetWatts.coerceIn(0, 1500)
        val packet = FtmsProtocol.buildTargetPowerPacket(clamped)
        enqueueOp(GattOp.WriteCharacteristic(cp, packet))
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    lastSentTargetWatts = clamped,
                    lastSentHexCommand = FtmsProtocol.toHexString(packet)
                )
            )
        }
    }

    private fun enqueueOp(op: GattOp) {
        opQueue.addLast(op)
        if (!opInFlight) {
            processNextOp()
        }
    }

    @SuppressLint("MissingPermission")
    private fun processNextOp() {
        val activeGatt = gatt ?: run {
            opQueue.clear()
            opInFlight = false
            return
        }
        if (opQueue.isEmpty()) {
            opInFlight = false
            return
        }
        if (!hasBlePermissions()) {
            opQueue.clear()
            opInFlight = false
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
                        processNextOp()
                    }
                } else {
                    opInFlight = false
                    processNextOp()
                }
            }

            is GattOp.WriteCharacteristic -> {
                val ok = writeCharacteristicCompat(activeGatt, next.characteristic, next.payload)
                if (!ok) {
                    opInFlight = false
                    processNextOp()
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
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeGatt.writeCharacteristic(
                characteristic,
                payload,
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            ) == BluetoothGatt.GATT_SUCCESS
        } else {
            characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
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

            val cscChar = activeGatt.getService(FtmsUuids.CSC_SERVICE)
                ?.getCharacteristic(FtmsUuids.CSC_MEASUREMENT)
            val cpsChar = activeGatt.getService(FtmsUuids.CPS_SERVICE)
                ?.getCharacteristic(FtmsUuids.CPS_MEASUREMENT)
            val hrmChar = activeGatt.getService(FtmsUuids.HEART_RATE_SERVICE)
                ?.getCharacteristic(FtmsUuids.HEART_RATE_MEASUREMENT)

            controlPointChar = cpChar

            scope.launch(Dispatchers.Main) {
                opQueue.clear()
                opInFlight = false
                if (indoorBikeChar != null) enqueueOp(GattOp.EnableNotification(indoorBikeChar, false))
                if (ftmsStatusChar != null) enqueueOp(GattOp.EnableNotification(ftmsStatusChar, false))
                if (cscChar != null) enqueueOp(GattOp.EnableNotification(cscChar, false))
                if (cpsChar != null) enqueueOp(GattOp.EnableNotification(cpsChar, false))
                if (hrmChar != null) enqueueOp(GattOp.EnableNotification(hrmChar, false))
                if (cpChar != null) {
                    enqueueOp(GattOp.EnableNotification(cpChar, true))
                    enqueueOp(GattOp.WriteCharacteristic(cpChar, FtmsProtocol.requestControlPacket()))
                    enqueueOp(GattOp.WriteCharacteristic(cpChar, FtmsProtocol.startOrResumePacket()))
                }

                val hasResistance = cpChar != null
                _uiState.update {
                    it.copy(
                        supportsResistanceControl = hasResistance,
                        statusMessage = if (hasResistance) {
                            "FTMS Smart Trainer active (Auto Incline Sync)"
                        } else {
                            "BLE Cycling Sensor active"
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
                processNextOp()
            }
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

    private fun handleCharacteristicBytes(uuid: java.util.UUID, bytes: ByteArray) {
        val now = System.currentTimeMillis()
        when (uuid) {
            FtmsUuids.INDOOR_BIKE_DATA -> {
                val parsed = FtmsProtocol.parseIndoorBikeData(bytes) ?: return
                _uiState.update { state ->
                    val current = state.telemetry
                    state.copy(
                        telemetry = current.copy(
                            powerWatts = parsed.powerWatts ?: current.powerWatts,
                            cadenceRpm = parsed.cadenceRpm ?: current.cadenceRpm,
                            trainerSpeedKmh = parsed.speedKmh ?: current.trainerSpeedKmh,
                            resistanceLevel = parsed.resistanceLevel ?: current.resistanceLevel,
                            lastPacketMillis = now
                        )
                    )
                }
            }

            FtmsUuids.CSC_MEASUREMENT -> {
                val parsed = FtmsProtocol.parseCscMeasurement(bytes) ?: return
                var newCadence: Int? = null
                var newSpeed: Float? = null

                if (parsed.crankRevs != null && parsed.crankEventTime1024 != null) {
                    val prevRevs = lastCrankRevs
                    val prevTime = lastCrankTime
                    if (prevRevs != null && prevTime != null) {
                        val deltaRevs = (parsed.crankRevs - prevRevs) and 0xFFFF
                        val deltaTime = (parsed.crankEventTime1024 - prevTime) and 0xFFFF
                        if (deltaTime > 0 && deltaRevs > 0) {
                            val minutes = deltaTime / 1024f / 60f
                            newCadence = (deltaRevs / minutes).roundToInt().coerceIn(0, 220)
                        }
                    }
                    lastCrankRevs = parsed.crankRevs
                    lastCrankTime = parsed.crankEventTime1024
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
                    state.copy(
                        telemetry = current.copy(
                            cadenceRpm = newCadence ?: current.cadenceRpm,
                            trainerSpeedKmh = newSpeed ?: current.trainerSpeedKmh,
                            lastPacketMillis = now
                        )
                    )
                }
            }

            FtmsUuids.CPS_MEASUREMENT -> {
                val parsed = FtmsProtocol.parseCpsMeasurement(bytes) ?: return
                var newCadence: Int? = null
                if (parsed.crankRevs != null && parsed.crankEventTime1024 != null) {
                    val prevRevs = lastCrankRevs
                    val prevTime = lastCrankTime
                    if (prevRevs != null && prevTime != null) {
                        val deltaRevs = (parsed.crankRevs - prevRevs) and 0xFFFF
                        val deltaTime = (parsed.crankEventTime1024 - prevTime) and 0xFFFF
                        if (deltaTime > 0 && deltaRevs > 0) {
                            val minutes = deltaTime / 1024f / 60f
                            newCadence = (deltaRevs / minutes).roundToInt().coerceIn(0, 220)
                        }
                    }
                    lastCrankRevs = parsed.crankRevs
                    lastCrankTime = parsed.crankEventTime1024
                }

                _uiState.update { state ->
                    val current = state.telemetry
                    state.copy(
                        telemetry = current.copy(
                            powerWatts = parsed.powerWatts,
                            cadenceRpm = newCadence ?: current.cadenceRpm,
                            lastPacketMillis = now
                        )
                    )
                }
            }

            FtmsUuids.FTMS_CONTROL_POINT -> {
                // Indication response code: [0x80, reqOpcode, resultCode]
                if (bytes.size >= 3 && bytes[0] == 0x80.toByte() && bytes[1] == 0x00.toByte() && bytes[2] == 0x01.toByte()) {
                    _uiState.update {
                        it.copy(telemetry = it.telemetry.copy(controlGranted = true))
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
            val targetChar = cpsChar ?: cscChar ?: return

            activeGatt.setCharacteristicNotification(targetChar, true)
            val ccc = targetChar.getDescriptor(FtmsUuids.CCC_DESCRIPTOR) ?: return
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
}
