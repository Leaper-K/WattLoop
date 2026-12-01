package com.example.strava

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val Context.stravaAuthDataStore by preferencesDataStore(name = "strava_auth")

data class StravaConnectionState(
    val isConnected: Boolean = false,
    val athleteName: String = "",
    val isConfigured: Boolean = false
)

/**
 * Manages Strava OAuth2 authorization (wattloop://localhost), token persistence/refresh,
 * and direct multipart .TCX workout uploads to Strava's POST /api/v3/uploads endpoint.
 */
class StravaManager(private val context: Context) {

    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("strava_access_token")
        val REFRESH_TOKEN = stringPreferencesKey("strava_refresh_token")
        val EXPIRES_AT_SEC = longPreferencesKey("strava_expires_at_sec")
        val ATHLETE_NAME = stringPreferencesKey("strava_athlete_name")
    }

    private val clientId: String
        get() = BuildConfig.STRAVA_CLIENT_ID.trim()

    private val clientSecret: String
        get() = BuildConfig.STRAVA_CLIENT_SECRET.trim()

    val isConfigured: Boolean
        get() = clientId.isNotBlank() && clientSecret.isNotBlank()

    val connectionStateFlow: Flow<StravaConnectionState> = context.stravaAuthDataStore.data.map { prefs ->
        val token = prefs[Keys.ACCESS_TOKEN].orEmpty()
        val refresh = prefs[Keys.REFRESH_TOKEN].orEmpty()
        StravaConnectionState(
            isConnected = token.isNotBlank() && refresh.isNotBlank(),
            athleteName = prefs[Keys.ATHLETE_NAME].orEmpty(),
            isConfigured = isConfigured
        )
    }

    fun buildAuthorizeIntent(): Intent {
        val redirectUri = URLEncoder.encode(REDIRECT_URI, "UTF-8")
        val scope = URLEncoder.encode("activity:write", "UTF-8")
        val url = "https://www.strava.com/oauth/mobile/authorize" +
            "?client_id=$clientId" +
            "&redirect_uri=$redirectUri" +
            "&response_type=code" +
            "&approval_prompt=auto" +
            "&scope=$scope"
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    suspend fun exchangeAuthorizationCode(code: String): Result<String> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Strava API credentials are not configured."))
        }
        try {
            val formBody = buildString {
                append("client_id=").append(URLEncoder.encode(clientId, "UTF-8"))
                append("&client_secret=").append(URLEncoder.encode(clientSecret, "UTF-8"))
                append("&code=").append(URLEncoder.encode(code, "UTF-8"))
                append("&grant_type=authorization_code")
            }
            val (httpCode, responseBody) = postForm(TOKEN_URL, formBody)
            if (httpCode !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Strava login failed (HTTP $httpCode): ${extractErrorMessage(responseBody)}"))
            }
            val json = JSONObject(responseBody)
            val accessToken = json.optString("access_token")
            val refreshToken = json.optString("refresh_token")
            val expiresAt = json.optLong("expires_at", 0L)
            val athleteObj = json.optJSONObject("athlete")
            val firstName = athleteObj?.optString("firstname").orEmpty()
            val lastName = athleteObj?.optString("lastname").orEmpty()
            val fullName = "$firstName $lastName".trim().ifBlank { "Strava Athlete" }

            if (accessToken.isBlank() || refreshToken.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Strava returned an empty token."))
            }

            context.stravaAuthDataStore.edit { prefs ->
                prefs[Keys.ACCESS_TOKEN] = accessToken
                prefs[Keys.REFRESH_TOKEN] = refreshToken
                prefs[Keys.EXPIRES_AT_SEC] = expiresAt
                prefs[Keys.ATHLETE_NAME] = fullName
            }
            Result.success(fullName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun disconnect() {
        context.stravaAuthDataStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.EXPIRES_AT_SEC)
            prefs.remove(Keys.ATHLETE_NAME)
        }
    }

    suspend fun uploadTcxWorkout(
        tcxXml: String,
        title: String,
        description: String,
        sportType: String = "VirtualRide"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Strava API credentials are not configured."))
        }
        val tokenResult = getValidAccessToken()
        val accessToken = tokenResult.getOrElse { return@withContext Result.failure(it) }

        try {
            val boundary = "----WattLoopStrava${System.currentTimeMillis()}"
            val conn = (URL(UPLOAD_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                doInput = true
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }

            val lineEnd = "\r\n"
            DataOutputStream(BufferedOutputStream(conn.outputStream)).use { out ->
                fun writeField(name: String, value: String) {
                    out.writeBytes("--$boundary$lineEnd")
                    out.writeBytes("Content-Disposition: form-data; name=\"$name\"$lineEnd$lineEnd")
                    out.write(value.toByteArray(Charsets.UTF_8))
                    out.writeBytes(lineEnd)
                }

                writeField("data_type", "tcx")
                writeField("sport_type", sportType)
                writeField("name", title.take(100))
                writeField("description", description.take(500))

                out.writeBytes("--$boundary$lineEnd")
                out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"wattloop_ride.tcx\"$lineEnd")
                out.writeBytes("Content-Type: application/xml$lineEnd$lineEnd")
                out.write(tcxXml.toByteArray(Charsets.UTF_8))
                out.writeBytes(lineEnd)

                out.writeBytes("--$boundary--$lineEnd")
                out.flush()
            }

            val httpCode = conn.responseCode
            val stream = if (httpCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()

            if (httpCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Strava upload failed (HTTP $httpCode): ${extractErrorMessage(body)}")
                )
            }

            val json = JSONObject(body)
            val err = json.optString("error").takeIf { it.isNotBlank() && it != "null" }
            if (err != null) {
                return@withContext Result.failure(IllegalStateException("Strava error: $err"))
            }
            val status = json.optString("status").ifBlank { "Uploaded to Strava!" }
            Result.success(status)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun getValidAccessToken(): Result<String> {
        val prefs = context.stravaAuthDataStore.data.first()
        val accessToken = prefs[Keys.ACCESS_TOKEN].orEmpty()
        val refreshToken = prefs[Keys.REFRESH_TOKEN].orEmpty()
        val expiresAtSec = prefs[Keys.EXPIRES_AT_SEC] ?: 0L

        if (accessToken.isBlank() || refreshToken.isBlank()) {
            return Result.failure(IllegalStateException("Please connect Strava first."))
        }

        val nowSec = System.currentTimeMillis() / 1000L
        if (expiresAtSec > nowSec + 120L) {
            return Result.success(accessToken)
        }

        // Refresh expired token
        return try {
            val formBody = buildString {
                append("client_id=").append(URLEncoder.encode(clientId, "UTF-8"))
                append("&client_secret=").append(URLEncoder.encode(clientSecret, "UTF-8"))
                append("&refresh_token=").append(URLEncoder.encode(refreshToken, "UTF-8"))
                append("&grant_type=refresh_token")
            }
            val (httpCode, responseBody) = postForm(TOKEN_URL, formBody)
            if (httpCode !in 200..299) {
                return Result.failure(IllegalStateException("Strava session expired (HTTP $httpCode). Please reconnect Strava."))
            }
            val json = JSONObject(responseBody)
            val newAccess = json.optString("access_token")
            val newRefresh = json.optString("refresh_token").ifBlank { refreshToken }
            val newExpires = json.optLong("expires_at", 0L)
            if (newAccess.isBlank()) {
                return Result.failure(IllegalStateException("Failed to refresh Strava token."))
            }
            context.stravaAuthDataStore.edit { editPrefs ->
                editPrefs[Keys.ACCESS_TOKEN] = newAccess
                editPrefs[Keys.REFRESH_TOKEN] = newRefresh
                editPrefs[Keys.EXPIRES_AT_SEC] = newExpires
            }
            Result.success(newAccess)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun postForm(urlString: String, formBody: String): Pair<Int, String> {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            doInput = true
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        conn.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to body
    }

    private fun extractErrorMessage(body: String): String {
        return try {
            val json = JSONObject(body)
            json.optString("message").ifBlank { body.take(140) }
        } catch (_: Exception) {
            body.take(140).ifBlank { "unknown error" }
        }
    }

    companion object {
        const val REDIRECT_URI = "wattloop://localhost"
        private const val TOKEN_URL = "https://www.strava.com/oauth/token"
        private const val UPLOAD_URL = "https://www.strava.com/api/v3/uploads"
    }
}
