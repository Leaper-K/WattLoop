package com.example.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Tracks handlebar steering angle when the phone is mounted on the bike's handlebars.
 *
 * Uses [Sensor.TYPE_GAME_ROTATION_VECTOR] (fused gyroscope + accelerometer without magnetometer)
 * so smart trainer magnets, steel bike frames, and nearby floor fans do not cause compass drift.
 */
class SteeringSensorManager(context: Context) : SensorEventListener {

    private val sensorManager: SensorManager? =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val rotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    val isSensorAvailable: Boolean
        get() = rotationSensor != null

    private val _steeringNormalized = MutableStateFlow(0f)
    /** -1.0f = full left lane, 0.0f = center, +1.0f = full right lane */
    val steeringNormalized: StateFlow<Float> = _steeringNormalized.asStateFlow()

    private val _steerAngleDeg = MutableStateFlow(0f)
    val steerAngleDeg: StateFlow<Float> = _steerAngleDeg.asStateFlow()

    private var isListening = false
    private var neutralAzimuthDeg: Float? = null
    private var lastAzimuthDeg: Float = 0f
    private var smoothedNormalized: Float = 0f

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    fun start() {
        if (isListening || rotationSensor == null) return
        neutralAzimuthDeg = null
        smoothedNormalized = 0f
        _steeringNormalized.value = 0f
        _steerAngleDeg.value = 0f
        isListening = sensorManager?.registerListener(
            this,
            rotationSensor,
            SensorManager.SENSOR_DELAY_GAME
        ) == true
    }

    fun stop() {
        if (!isListening) return
        sensorManager?.unregisterListener(this)
        isListening = false
        neutralAzimuthDeg = null
        smoothedNormalized = 0f
        _steeringNormalized.value = 0f
        _steerAngleDeg.value = 0f
    }

    /** Captures the current handlebar heading as straight-ahead (0°). */
    fun recenter() {
        neutralAzimuthDeg = lastAzimuthDeg
        smoothedNormalized = 0f
        _steeringNormalized.value = 0f
        _steerAngleDeg.value = 0f
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GAME_ROTATION_VECTOR &&
            event.sensor.type != Sensor.TYPE_ROTATION_VECTOR
        ) return

        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientationAngles)

        // orientationAngles[0] is azimuth around world Z axis (yaw): positive when turning clockwise (right)
        val azimuthDeg = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
        lastAzimuthDeg = azimuthDeg

        val zero = neutralAzimuthDeg
        if (zero == null) {
            neutralAzimuthDeg = azimuthDeg
            return
        }

        val deltaDeg = wrapAngleDeg(azimuthDeg - zero)
        _steerAngleDeg.value = deltaDeg

        val targetNorm = computeNormalizedSteer(deltaDeg)
        smoothedNormalized += (targetNorm - smoothedNormalized) * SMOOTHING_ALPHA
        _steeringNormalized.value = if (abs(smoothedNormalized) < 0.01f) 0f else smoothedNormalized
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        const val DEADZONE_DEG = 2.5f
        const val MAX_STEER_DEG = 18.0f
        private const val SMOOTHING_ALPHA = 0.24f

        fun wrapAngleDeg(angleDeg: Float): Float {
            var a = angleDeg
            while (a > 180f) a -= 360f
            while (a < -180f) a += 360f
            return a
        }

        fun computeNormalizedSteer(deltaDeg: Float): Float {
            val absDelta = abs(deltaDeg)
            if (absDelta <= DEADZONE_DEG) return 0f
            val effective = (absDelta - DEADZONE_DEG) / (MAX_STEER_DEG - DEADZONE_DEG)
            val clamped = effective.coerceIn(0f, 1f)
            return if (deltaDeg >= 0f) clamped else -clamped
        }
    }
}
