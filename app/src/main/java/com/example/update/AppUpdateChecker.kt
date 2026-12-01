package com.example.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AvailableAppUpdate(
    val latestVersion: String,
    val downloadUrl: String,
    val releaseNotes: String
)

/**
 * Lightweight startup check against GitHub Releases for newer WattLoop APKs.
 * Fails silently when offline or when no newer release exists.
 */
object AppUpdateChecker {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/Leaper-K/WattLoop-Releases/releases/latest"

    suspend fun checkForUpdate(currentVersion: String): AvailableAppUpdate? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "WattLoop-Android")
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                return@withContext null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            parseReleaseJson(body, currentVersion)
        } catch (_: Exception) {
            null
        }
    }

    fun parseReleaseJson(jsonBody: String, currentVersion: String): AvailableAppUpdate? {
        return try {
            val json = JSONObject(jsonBody)
            val tagName = json.optString("tag_name").trim()
            if (tagName.isBlank() || !isNewerVersion(currentVersion, tagName)) {
                return null
            }
            val htmlUrl = json.optString("html_url").trim()
            val notes = json.optString("body").trim().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(120)

            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                        apkUrl = url
                        break
                    }
                }
            }

            val targetUrl = apkUrl ?: htmlUrl
            if (targetUrl.isBlank()) return null

            AvailableAppUpdate(
                latestVersion = tagName.removePrefix("v").removePrefix("V"),
                downloadUrl = targetUrl,
                releaseNotes = notes
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Compares dotted numeric version strings (e.g. "1.6" vs "v1.7" or "1.9" vs "1.10").
     */
    fun isNewerVersion(currentVersion: String, candidateVersion: String): Boolean {
        val currentParts = parseVersionParts(currentVersion)
        val candidateParts = parseVersionParts(candidateVersion)
        if (candidateParts.isEmpty()) return false
        val maxLen = maxOf(currentParts.size, candidateParts.size)
        for (i in 0 until maxLen) {
            val cur = currentParts.getOrElse(i) { 0 }
            val cand = candidateParts.getOrElse(i) { 0 }
            if (cand > cur) return true
            if (cand < cur) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        return cleaned.split(".")
            .mapNotNull { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull()
            }
    }
}
