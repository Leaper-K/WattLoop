package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.riderProfileDataStore by preferencesDataStore(name = "rider_profile")

class RiderProfileStore(private val context: Context) {

    private object Keys {
        val NICKNAME = stringPreferencesKey("nickname")
        val FTP_WATTS = intPreferencesKey("ftp_watts")
        val VIBE = stringPreferencesKey("avatar_vibe")
        val EYEWEAR = stringPreferencesKey("avatar_eyewear")
        val HAIR_STYLE = stringPreferencesKey("avatar_hair")
        val SKIN_TONE = stringPreferencesKey("avatar_skin")
        val JERSEY_COLOR = stringPreferencesKey("avatar_jersey")
        val CONFIGURED_UIDS = stringSetPreferencesKey("nickname_configured_uids")
        val PLAYLIST_URL = stringPreferencesKey("custom_playlist_url")
    }

    val playlistUrlFlow: Flow<String> = context.riderProfileDataStore.data.map { prefs ->
        prefs[Keys.PLAYLIST_URL].orEmpty()
    }

    val profileFlow: Flow<RiderProfile> = context.riderProfileDataStore.data.map { prefs ->
        RiderProfile(
            nickname = prefs[Keys.NICKNAME]?.takeIf { it.isNotBlank() } ?: "Rider 1",
            ftpWatts = (prefs[Keys.FTP_WATTS] ?: 200).coerceIn(80, 550),
            vibe = prefs[Keys.VIBE]?.let { name -> AvatarVibe.entries.firstOrNull { it.name == name } }
                ?: AvatarVibe.GRIN,
            eyewear = prefs[Keys.EYEWEAR]?.let { name -> AvatarEyewear.entries.firstOrNull { it.name == name } }
                ?: AvatarEyewear.AERO_SHADES,
            hairStyle = prefs[Keys.HAIR_STYLE]?.let { name -> AvatarHairStyle.entries.firstOrNull { it.name == name } }
                ?: AvatarHairStyle.WINDY_HAIR,
            skinTone = prefs[Keys.SKIN_TONE]?.let { name -> AvatarSkinTone.entries.firstOrNull { it.name == name } }
                ?: AvatarSkinTone.WARM_PEACH,
            jerseyColor = prefs[Keys.JERSEY_COLOR]?.let { name -> AvatarJerseyColor.entries.firstOrNull { it.name == name } }
                ?: AvatarJerseyColor.VOLT
        )
    }

    suspend fun saveProfile(profile: RiderProfile) {
        context.riderProfileDataStore.edit { prefs ->
            prefs[Keys.NICKNAME] = profile.nickname.trim().ifBlank { "Rider 1" }.take(20)
            prefs[Keys.FTP_WATTS] = profile.ftpWatts.coerceIn(80, 550)
            prefs[Keys.VIBE] = profile.vibe.name
            prefs[Keys.EYEWEAR] = profile.eyewear.name
            prefs[Keys.HAIR_STYLE] = profile.hairStyle.name
            prefs[Keys.SKIN_TONE] = profile.skinTone.name
            prefs[Keys.JERSEY_COLOR] = profile.jerseyColor.name
        }
    }

    suspend fun markNicknameConfigured(uid: String) {
        if (uid.isBlank()) return
        context.riderProfileDataStore.edit { prefs ->
            val current = prefs[Keys.CONFIGURED_UIDS] ?: emptySet()
            prefs[Keys.CONFIGURED_UIDS] = current + uid
        }
    }

    suspend fun updateFtp(ftpWatts: Int) {
        context.riderProfileDataStore.edit { prefs ->
            prefs[Keys.FTP_WATTS] = ftpWatts.coerceIn(80, 550)
        }
    }

    suspend fun savePlaylistUrl(url: String) {
        context.riderProfileDataStore.edit { prefs ->
            prefs[Keys.PLAYLIST_URL] = url.trim().take(300)
        }
    }
}
