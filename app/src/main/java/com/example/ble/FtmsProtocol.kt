package com.example.ble

import java.util.UUID
import kotlin.math.roundToInt

object FtmsUuids {
    val FTMS_SERVICE: UUID = UUID.fromString("00001826-0000-1000-8000-00805f9b34fb")
    val INDOOR_BIKE_DATA: UUID = UUID.fromString("00002AD2-0000-1000-8000-00805f9b34fb")
    val FTMS_CONTROL_POINT: UUID = UUID.fromString("00002AD9-0000-1000-8000-00805f9b34fb")
    val FTMS_STATUS: UUID = UUID.fromString("00002ADA-0000-1000-8000-00805f9b34fb")
    val TREADMILL_DATA: UUID = UUID.fromString("00002ACD-0000-1000-8000-00805f9b34fb")

    val CSC_SERVICE: UUID = UUID.fromString("00001816-0000-1000-8000-00805f9b34fb")
    val CSC_MEASUREMENT: UUID = UUID.fromString("00002A5B-0000-1000-8000-00805f9b34fb")

    val CPS_SERVICE: UUID = UUID.fromString("00001818-0000-1000-8000-00805f9b34fb")
    val CPS_MEASUREMENT: UUID = UUID.fromString("00002A63-0000-1000-8000-00805f9b34fb")

    val HEART_RATE_SERVICE: UUID = UUID.fromString("0000180D-0000-1000-8000-00805f9b34fb")
    val HEART_RATE_MEASUREMENT: UUID = UUID.fromString("00002A37-0000-1000-8000-00805f9b34fb")

    // BLE Shifter / Clicker services (Zwift Click / Play custom service + standard BLE HID)
    val ZWIFT_CLICK_SERVICE: UUID = UUID.fromString("00000001-19ca-4651-86e5-fa29dcdd09d1")
    val ZWIFT_CLICK_NOTIFY_CHAR: UUID = UUID.fromString("00000002-19ca-4651-86e5-fa29dcdd09d1")
    val ZWIFT_CLICK_WRITE_CHAR: UUID = UUID.fromString("00000003-19ca-4651-86e5-fa29dcdd09d1")
    val BLE_HID_SERVICE: UUID = UUID.fromString("00001812-0000-1000-8000-00805f9b34fb")
    val BLE_HID_REPORT_CHAR: UUID = UUID.fromString("00002A4D-0000-1000-8000-00805f9b34fb")

    // BLE Steering Block (Elite Sterzo Smart / JetBlack Smart Turn Block compatible)
    val STEERING_SERVICE: UUID = UUID.fromString("347b0001-7635-408b-8918-8ff3949ce592")
    val STEERING_ANGLE_CHAR: UUID = UUID.fromString("347b0030-7635-408b-8918-8ff3949ce592")
    val STEERING_CONTROL_POINT_CHAR: UUID = UUID.fromString("347b0031-7635-408b-8918-8ff3949ce592")
    val STEERING_CHALLENGE_CHAR: UUID = UUID.fromString("347b0032-7635-408b-8918-8ff3949ce592")

    // ThinkRider XXPro Virtual Cog Gear notification characteristic
    val THINKRIDER_GEAR_CHAR: UUID = UUID.fromString("0000fd09-0000-1000-8000-00805f9b34fb")

    // Wahoo KICKR / KICKR Snap legacy proprietary control point inside CPS (0x1818)
    val WAHOO_CONTROL_POINT: UUID = UUID.fromString("A026E005-0A7D-4AB3-97FA-F1500F9FEB8B")

    val CCC_DESCRIPTOR: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}

data class ParsedIndoorBikeData(
    val speedKmh: Float? = null,
    val cadenceRpm: Int? = null,
    val resistanceLevel: Int? = null,
    val powerWatts: Int? = null
)

data class ParsedCscData(
    val wheelRevs: Long? = null,
    val wheelEventTime1024: Int? = null,
    val crankRevs: Int? = null,
    val crankEventTime1024: Int? = null
)

data class ParsedCpsData(
    val powerWatts: Int,
    val crankRevs: Int? = null,
    val crankEventTime1024: Int? = null
)

/** FTMS Treadmill Data (0x2ACD) fields used by the running mode. */
data class ParsedTreadmillData(
    val speedKmh: Float? = null,
    val totalDistanceMeters: Int? = null,
    val inclinePercent: Float? = null,
    val positiveElevationGainMeters: Float? = null,
    val heartRateBpm: Int? = null,
    val elapsedTimeSec: Int? = null
)

/** Decoded FTMS Fitness Machine Status (0x2ADA) notifications relevant to treadmill arbitration. */
sealed class FitnessMachineStatus {
    data object Reset : FitnessMachineStatus()
    data class StoppedOrPausedByUser(val paused: Boolean) : FitnessMachineStatus()
    data object StoppedBySafetyKey : FitnessMachineStatus()
    data object StartedOrResumedByUser : FitnessMachineStatus()
    data class TargetSpeedChanged(val speedKmh: Float) : FitnessMachineStatus()
    data class TargetInclineChanged(val inclinePercent: Float) : FitnessMachineStatus()
    data object ControlPermissionLost : FitnessMachineStatus()
    data class Other(val opcode: Int) : FitnessMachineStatus()
}

object FtmsProtocol {

    fun requestControlPacket(): ByteArray = byteArrayOf(0x00)

    /**
     * Parses ThinkRider XXPro virtual cog notification on 0xFD09:
     * [D9, 06, 17, 0C, <signed-gear>, <checksum>] -> returns signed gear value (e.g. -15..+10).
     */
    fun parseThinkRiderVirtualGear(bytes: ByteArray): Int? {
        if (bytes.size < 6) return null
        val b0 = bytes[0].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        if (b0 != 0xD9 || b2 != 0x17) return null
        return bytes[4].toInt() // signed int8 (-128..127)
    }

    fun startOrResumePacket(): ByteArray = byteArrayOf(0x07)

    /**
     * FTMS Opcode 0x11: Set Indoor Bike Simulation Parameters
     * - Wind Speed: sint16 (0.001 m/s) -> 0
     * - Grade: sint16 (0.01 %) -> clamped to [-20.0%, +25.0%]
     * - Rolling Resistance (crr): uint8 (0.0001) -> 40 (0.0040)
     * - Wind Resistance (cw): uint8 (0.01 kg/m) -> 51 (0.51)
     */
    fun buildSimulationParametersPacket(
        gradePercent: Float,
        windSpeedMps: Float = 0f,
        crr: Int = 40,
        cw: Int = 51
    ): ByteArray {
        val clampedGrade = gradePercent.coerceIn(-20f, 25f)
        val gradeRaw = (clampedGrade * 100f).roundToInt().coerceIn(-32768, 32767)
        val windRaw = (windSpeedMps * 1000f).roundToInt().coerceIn(-32768, 32767)

        return byteArrayOf(
            0x11.toByte(),
            (windRaw and 0xFF).toByte(),
            ((windRaw shr 8) and 0xFF).toByte(),
            (gradeRaw and 0xFF).toByte(),
            ((gradeRaw shr 8) and 0xFF).toByte(),
            (crr and 0xFF).toByte(),
            (cw and 0xFF).toByte()
        )
    }

    /**
     * Fallback FTMS Opcode 0x04: Set Target Resistance Level (0.1 unit per LSB, 0.0..20.0 -> 0..200).
     */
    fun buildTargetResistancePacket(level: Float): ByteArray {
        val raw = (level.coerceIn(0f, 20f) * 10f).roundToInt().coerceIn(0, 200)
        return byteArrayOf(0x04, (raw and 0xFF).toByte())
    }

    /**
     * Parses FTMS Control Point indication [0x80, requestOpcode, resultCode].
     * Result code 0x01 = Success, 0x02 = OpCode Not Supported, 0x05 = Control Not Permitted.
     */
    data class ControlPointResponse(
        val requestOpcode: Int,
        val resultCode: Int
    ) {
        val isSuccess: Boolean get() = resultCode == 0x01
        val isNotSupported: Boolean get() = resultCode == 0x02
        val isControlNotPermitted: Boolean get() = resultCode == 0x05
    }

    fun parseControlPointResponse(bytes: ByteArray): ControlPointResponse? {
        if (bytes.size < 3 || (bytes[0].toInt() and 0xFF) != 0x80) return null
        return ControlPointResponse(
            requestOpcode = bytes[1].toInt() and 0xFF,
            resultCode = bytes[2].toInt() and 0xFF
        )
    }

    /**
     * FTMS Opcode 0x05: Set Target Power (ERG Mode for Ramp Tests)
     * - Target Power: sint16 (1 W resolution), clamped to [0, 1500] W
     */
    fun buildTargetPowerPacket(targetWatts: Int): ByteArray {
        val clamped = targetWatts.coerceIn(0, 1500)
        return byteArrayOf(
            0x05.toByte(),
            (clamped and 0xFF).toByte(),
            ((clamped shr 8) and 0xFF).toByte()
        )
    }

    // Wahoo KICKR / KICKR Snap legacy CPS Control Point (A026E005) packets
    fun wahooUnlockPacket(): ByteArray =
        byteArrayOf(0x20, 0xEE.toByte(), 0xFC.toByte())

    fun wahooSimModeInitPacket(weightKg: Float = 75f): ByteArray {
        val wRaw = (weightKg.coerceIn(30f, 200f) * 100f).roundToInt()
        val crrRaw = 40 // 0.0040
        val cwRaw = 510 // 0.51 kg/m
        return byteArrayOf(
            0x43,
            (wRaw and 0xFF).toByte(), ((wRaw shr 8) and 0xFF).toByte(),
            (crrRaw and 0xFF).toByte(), ((crrRaw shr 8) and 0xFF).toByte(),
            (cwRaw and 0xFF).toByte(), ((cwRaw shr 8) and 0xFF).toByte()
        )
    }

    fun wahooSetGradePacket(gradePercent: Float): ByteArray {
        val grade = gradePercent.coerceIn(-20f, 25f) / 100f
        val raw = ((grade + 1f) * 32768f).roundToInt().coerceIn(0, 65535)
        return byteArrayOf(0x46, (raw and 0xFF).toByte(), ((raw shr 8) and 0xFF).toByte())
    }

    fun wahooSetTargetPowerPacket(targetWatts: Int): ByteArray {
        val w = targetWatts.coerceIn(0, 1500)
        return byteArrayOf(0x42, (w and 0xFF).toByte(), ((w shr 8) and 0xFF).toByte())
    }

    fun wahooSetResistancePacket(level: Float): ByteArray {
        val frac = ((level.coerceIn(1f, 20f) - 1f) / 19f).coerceIn(0f, 1f)
        val raw = (frac * 16384f).roundToInt().coerceIn(0, 16384)
        return byteArrayOf(0x40, (raw and 0xFF).toByte(), ((raw shr 8) and 0xFF).toByte())
    }

    fun parseIndoorBikeData(bytes: ByteArray): ParsedIndoorBikeData? {
        if (bytes.size < 2) return null
        val flags = uInt16(bytes, 0)
        var offset = 2

        var speedKmh: Float? = null
        var cadenceRpm: Int? = null
        var resistance: Int? = null
        var powerWatts: Int? = null

        // Bit 0 == 0 means Instantaneous Speed is present (inverted flag in FTMS spec)
        if ((flags and 0x0001) == 0 && offset + 2 <= bytes.size) {
            speedKmh = uInt16(bytes, offset) * 0.01f
            offset += 2
        }
        // Bit 1: Average Speed present
        if ((flags and 0x0002) != 0 && offset + 2 <= bytes.size) {
            offset += 2
        }
        // Bit 2: Instantaneous Cadence present (0.5 rpm resolution)
        if ((flags and 0x0004) != 0 && offset + 2 <= bytes.size) {
            cadenceRpm = (uInt16(bytes, offset) * 0.5f).roundToInt()
            offset += 2
        }
        // Bit 3: Average Cadence present
        if ((flags and 0x0008) != 0 && offset + 2 <= bytes.size) {
            offset += 2
        }
        // Bit 4: Total Distance present (uint24)
        if ((flags and 0x0010) != 0 && offset + 3 <= bytes.size) {
            offset += 3
        }
        // Bit 5: Resistance Level present (sint16)
        if ((flags and 0x0020) != 0 && offset + 2 <= bytes.size) {
            resistance = sInt16(bytes, offset)
            offset += 2
        }
        // Bit 6: Instantaneous Power present (sint16)
        if ((flags and 0x0040) != 0 && offset + 2 <= bytes.size) {
            powerWatts = sInt16(bytes, offset).coerceAtLeast(0)
        }

        return ParsedIndoorBikeData(
            speedKmh = speedKmh,
            cadenceRpm = cadenceRpm,
            resistanceLevel = resistance,
            powerWatts = powerWatts
        )
    }

    // ---------------------------------------------------------------------------------------
    // Treadmill (FTMS 0x1826 + Treadmill Data 0x2ACD) — used by the Run mode
    // ---------------------------------------------------------------------------------------

    /** FTMS Opcode 0x02: Set Target Speed — uint16, 0.01 km/h resolution. */
    fun buildTargetSpeedPacket(speedKmh: Float): ByteArray {
        val raw = (speedKmh.coerceIn(0f, 40f) * 100f).roundToInt().coerceIn(0, 0xFFFF)
        return byteArrayOf(0x02, (raw and 0xFF).toByte(), ((raw shr 8) and 0xFF).toByte())
    }

    /** FTMS Opcode 0x03: Set Target Inclination — sint16, 0.1 % resolution. */
    fun buildTargetInclinationPacket(inclinePercent: Float): ByteArray {
        val raw = (inclinePercent.coerceIn(-10f, 40f) * 10f).roundToInt().coerceIn(-32768, 32767)
        return byteArrayOf(0x03, (raw and 0xFF).toByte(), ((raw shr 8) and 0xFF).toByte())
    }

    /** FTMS Opcode 0x08: Stop (0x01) or Pause (0x02). */
    fun stopOrPausePacket(pause: Boolean): ByteArray =
        byteArrayOf(0x08, if (pause) 0x02 else 0x01)

    fun parseTreadmillData(bytes: ByteArray): ParsedTreadmillData? {
        if (bytes.size < 2) return null
        val flags = uInt16(bytes, 0)
        var offset = 2

        var speed: Float? = null
        var distance: Int? = null
        var incline: Float? = null
        var elevationGain: Float? = null
        var hr: Int? = null
        var elapsed: Int? = null

        // Bit 0 == 0 -> Instantaneous Speed present (0.01 km/h)
        if ((flags and 0x0001) == 0 && offset + 2 <= bytes.size) {
            speed = uInt16(bytes, offset) * 0.01f
            offset += 2
        }
        // Bit 1: Average Speed
        if ((flags and 0x0002) != 0) offset += 2
        // Bit 2: Total Distance (uint24, metres)
        if ((flags and 0x0004) != 0) {
            if (offset + 3 <= bytes.size) {
                distance = (bytes[offset].toInt() and 0xFF) or
                    ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                    ((bytes[offset + 2].toInt() and 0xFF) shl 16)
            }
            offset += 3
        }
        // Bit 3: Inclination (sint16, 0.1 %) + Ramp Angle Setting (sint16, 0.1 deg)
        if ((flags and 0x0008) != 0) {
            if (offset + 2 <= bytes.size) {
                val raw = sInt16(bytes, offset)
                // 0x7FFF means "data not available"
                if (raw != 0x7FFF) incline = raw * 0.1f
            }
            offset += 4
        }
        // Bit 4: Positive + Negative Elevation Gain (uint16 each, 0.1 m)
        if ((flags and 0x0010) != 0) {
            if (offset + 2 <= bytes.size) elevationGain = uInt16(bytes, offset) * 0.1f
            offset += 4
        }
        // Bit 5: Instantaneous Pace (uint8, 0.1 km/min)
        if ((flags and 0x0020) != 0) offset += 1
        // Bit 6: Average Pace (uint8)
        if ((flags and 0x0040) != 0) offset += 1
        // Bit 7: Expended Energy (uint16 total + uint16 per hour + uint8 per minute)
        if ((flags and 0x0080) != 0) offset += 5
        // Bit 8: Heart Rate (uint8)
        if ((flags and 0x0100) != 0) {
            if (offset + 1 <= bytes.size) {
                hr = (bytes[offset].toInt() and 0xFF).takeIf { it in 25..245 }
            }
            offset += 1
        }
        // Bit 9: Metabolic Equivalent (uint8)
        if ((flags and 0x0200) != 0) offset += 1
        // Bit 10: Elapsed Time (uint16, s)
        if ((flags and 0x0400) != 0 && offset + 2 <= bytes.size) {
            elapsed = uInt16(bytes, offset)
        }

        return ParsedTreadmillData(
            speedKmh = speed,
            totalDistanceMeters = distance,
            inclinePercent = incline,
            positiveElevationGainMeters = elevationGain,
            heartRateBpm = hr,
            elapsedTimeSec = elapsed
        )
    }

    fun parseFitnessMachineStatus(bytes: ByteArray): FitnessMachineStatus? {
        if (bytes.isEmpty()) return null
        val opcode = bytes[0].toInt() and 0xFF
        return when (opcode) {
            0x01 -> FitnessMachineStatus.Reset
            0x02 -> FitnessMachineStatus.StoppedOrPausedByUser(
                paused = bytes.size >= 2 && (bytes[1].toInt() and 0xFF) == 0x02
            )
            0x03 -> FitnessMachineStatus.StoppedBySafetyKey
            0x04 -> FitnessMachineStatus.StartedOrResumedByUser
            0x05 -> if (bytes.size >= 3) {
                FitnessMachineStatus.TargetSpeedChanged(uInt16(bytes, 1) * 0.01f)
            } else FitnessMachineStatus.Other(opcode)
            0x06 -> if (bytes.size >= 3) {
                FitnessMachineStatus.TargetInclineChanged(sInt16(bytes, 1) * 0.1f)
            } else FitnessMachineStatus.Other(opcode)
            0xFF -> FitnessMachineStatus.ControlPermissionLost
            else -> FitnessMachineStatus.Other(opcode)
        }
    }

    /**
     * FTMS service data in advertising packets: [flags, machineType LSB, machineType MSB].
     * Machine Type bit 0 = Treadmill.
     */
    fun isTreadmillServiceData(serviceData: ByteArray?): Boolean {
        if (serviceData == null || serviceData.size < 2) return false
        return (serviceData[1].toInt() and 0x01) != 0
    }

    fun parseCscMeasurement(bytes: ByteArray): ParsedCscData? {
        if (bytes.isEmpty()) return null
        val flags = bytes[0].toInt() and 0xFF
        var offset = 1

        var wheelRevs: Long? = null
        var wheelTime: Int? = null
        var crankRevs: Int? = null
        var crankTime: Int? = null

        if ((flags and 0x01) != 0 && offset + 6 <= bytes.size) {
            wheelRevs = uInt32(bytes, offset)
            wheelTime = uInt16(bytes, offset + 4)
            offset += 6
        }
        if ((flags and 0x02) != 0 && offset + 4 <= bytes.size) {
            crankRevs = uInt16(bytes, offset)
            crankTime = uInt16(bytes, offset + 2)
        }

        return ParsedCscData(wheelRevs, wheelTime, crankRevs, crankTime)
    }

    fun parseCpsMeasurement(bytes: ByteArray): ParsedCpsData? {
        if (bytes.size < 4) return null
        val flags = uInt16(bytes, 0)
        val power = sInt16(bytes, 2).coerceAtLeast(0)
        var offset = 4

        if ((flags and 0x0001) != 0 && offset + 1 <= bytes.size) offset += 1 // Pedal Power Balance
        if ((flags and 0x0004) != 0 && offset + 2 <= bytes.size) offset += 2 // Accumulated Torque
        if ((flags and 0x0010) != 0 && offset + 6 <= bytes.size) offset += 6 // Wheel Rev Data

        var crankRevs: Int? = null
        var crankTime: Int? = null
        if ((flags and 0x0020) != 0 && offset + 4 <= bytes.size) {
            crankRevs = uInt16(bytes, offset)
            crankTime = uInt16(bytes, offset + 2)
        }

        return ParsedCpsData(power, crankRevs, crankTime)
    }

    /**
     * Bluetooth SIG Heart Rate Measurement (0x2A37):
     * Bit 0 of flags: 0 = UINT8 BPM at offset 1, 1 = UINT16 BPM (LE) at offset 1..2.
     */
    fun parseHeartRateMeasurement(bytes: ByteArray): Int? {
        if (bytes.size < 2) return null
        val flags = bytes[0].toInt() and 0xFF
        val isUint16 = (flags and 0x01) != 0
        val bpm = if (isUint16) {
            if (bytes.size < 3) return null
            uInt16(bytes, 1)
        } else {
            bytes[1].toInt() and 0xFF
        }
        return if (bpm in 25..245) bpm else null
    }

    fun toHexString(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it) }

    // ---------------------------------------------------------------------------------------
    // Steering Block (Sterzo / JetBlack Smart Turn Block 347b0001)
    // ---------------------------------------------------------------------------------------

    fun steeringChallengeRequestPacket(): ByteArray = byteArrayOf(0x03, 0x10)

    fun steeringActivatePacket(): ByteArray = byteArrayOf(0x02, 0x02)

    fun parseSteeringChallengeCode(bytes: ByteArray): Int? {
        if (bytes.size < 4) return null
        return ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
    }

    fun buildSteeringChallengeResponsePacket(challengeCode: Int, challengeTable: ByteArray): ByteArray? {
        val offset = (challengeCode and 0xFFFF) * 2
        if (offset + 1 >= challengeTable.size) return null
        return byteArrayOf(
            0x03,
            0x11,
            challengeTable[offset],
            challengeTable[offset + 1]
        )
    }

    /** Parses a 4-byte little-endian IEEE 754 float32 steering angle in degrees. */
    fun parseSteeringAngleDegrees(bytes: ByteArray): Float? {
        if (bytes.size < 4) return null
        val bits = uInt32(bytes, 0).toInt()
        val angle = Float.fromBits(bits)
        return if (angle.isFinite() && angle in -90f..90f) angle else null
    }

    private fun uInt16(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun sInt16(bytes: ByteArray, offset: Int): Int {
        val raw = uInt16(bytes, offset)
        return if (raw and 0x8000 != 0) raw - 0x10000 else raw
    }

    private fun uInt32(bytes: ByteArray, offset: Int): Long {
        return (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)
    }
}
