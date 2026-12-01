package com.example.running

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/** Short beeps + phone vibration for pre-change warnings and safety events. */
class RunCuePlayer(context: Context) {
    private val appContext = context.applicationContext
    private var tone: ToneGenerator? = null

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    private fun toneGen(): ToneGenerator? {
        if (tone == null) {
            tone = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90) }
                .onFailure { Log.w("RunCuePlayer", "ToneGenerator unavailable: ${it.message}") }
                .getOrNull()
        }
        return tone
    }

    fun countdownBeep(sound: Boolean, vibrate: Boolean) {
        if (sound) toneGen()?.startTone(ToneGenerator.TONE_PROP_BEEP, 140)
        if (vibrate) vibrate(90L)
    }

    fun changeBeep(sound: Boolean, vibrate: Boolean) {
        if (sound) toneGen()?.startTone(ToneGenerator.TONE_PROP_BEEP2, 320)
        if (vibrate) vibrate(260L)
    }

    fun warningAlert(sound: Boolean, vibrate: Boolean) {
        if (sound) toneGen()?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 600)
        if (vibrate) vibrate(500L)
    }

    private fun vibrate(ms: Long) {
        val v = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        }
    }

    fun release() {
        tone?.release()
        tone = null
    }
}
