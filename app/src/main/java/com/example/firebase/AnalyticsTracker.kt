package com.example.firebase

import android.os.Bundle
import com.google.firebase.Firebase
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.analytics

/**
 * Thin, test-safe wrapper around Google Analytics for Firebase.
 *
 * Tracks:
 * - Active user identity (Firebase Auth UID)
 * - Tab / screen views (Solo & Laps, Train, Leagues, Group Online)
 * - Activity starts & ends with mode, sub-mode, duration in seconds, completion, and BLE usage
 * - Key feature adoption (leagues, online group rooms, AI workout generator, Strava uploads)
 */
object AnalyticsTracker {

    private fun analyticsOrNull(): FirebaseAnalytics? = try {
        Firebase.analytics
    } catch (_: Exception) {
        null
    }

    fun setUserId(userId: String?) {
        analyticsOrNull()?.setUserId(userId)
    }

    fun logTabViewed(tabName: String) {
        val analytics = analyticsOrNull() ?: return
        val normalized = tabName.lowercase().take(40)
        analytics.logEvent(
            FirebaseAnalytics.Event.SCREEN_VIEW,
            Bundle().apply {
                putString(FirebaseAnalytics.Param.SCREEN_NAME, "tab_$normalized")
                putString(FirebaseAnalytics.Param.SCREEN_CLASS, "PaddockScreen")
            }
        )
        analytics.logEvent(
            "tab_viewed",
            Bundle().apply {
                putString("tab", normalized)
            }
        )
    }

    fun logActivityStarted(
        mode: String,
        subMode: String,
        usedBleTrainer: Boolean
    ) {
        val analytics = analyticsOrNull() ?: return
        analytics.logEvent(
            FirebaseAnalytics.Event.SCREEN_VIEW,
            Bundle().apply {
                putString(FirebaseAnalytics.Param.SCREEN_NAME, "activity_${mode.lowercase().take(30)}")
                putString(FirebaseAnalytics.Param.SCREEN_CLASS, "WattLoopActivity")
            }
        )
        analytics.logEvent(
            "activity_started",
            Bundle().apply {
                putString("mode", mode.take(40))
                putString("sub_mode", subMode.take(100))
                putString("used_ble_trainer", usedBleTrainer.toString())
            }
        )
    }

    fun logActivityEnded(
        mode: String,
        subMode: String,
        durationSec: Long,
        completed: Boolean,
        usedBleTrainer: Boolean,
        avgWatts: Int = 0
    ) {
        val analytics = analyticsOrNull() ?: return
        analytics.logEvent(
            "activity_ended",
            Bundle().apply {
                putString("mode", mode.take(40))
                putString("sub_mode", subMode.take(100))
                putLong("duration_sec", durationSec.coerceAtLeast(0L))
                putString("completed", completed.toString())
                putString("used_ble_trainer", usedBleTrainer.toString())
                putLong("avg_watts", avgWatts.coerceAtLeast(0).toLong())
            }
        )
    }

    fun logLeagueAction(action: String) {
        analyticsOrNull()?.logEvent(
            "league_action",
            Bundle().apply {
                putString("action", action.take(40))
            }
        )
    }

    fun logGroupRoomAction(action: String) {
        analyticsOrNull()?.logEvent(
            "group_room_action",
            Bundle().apply {
                putString("action", action.take(40))
            }
        )
    }

    fun logAiWorkoutGenerated() {
        analyticsOrNull()?.logEvent("ai_workout_generated", null)
    }

    fun logStravaUpload(mode: String, success: Boolean) {
        analyticsOrNull()?.logEvent(
            "strava_upload",
            Bundle().apply {
                putString("mode", mode.take(40))
                putString("success", success.toString())
            }
        )
    }
}
