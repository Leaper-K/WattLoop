package com.example.data

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.BubblegumViolet
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralClimb
import com.example.ui.theme.MintSprint
import com.example.ui.theme.Tangerine
import com.example.ui.theme.VoltLime
import java.security.MessageDigest

enum class AvatarVibe(val label: String) {
    GRIN("Big Grin"),
    FOCUSED("Aero Focus"),
    WINK("Cheeky Wink"),
    TONGUE_OUT("Full Send")
}

enum class AvatarEyewear(val label: String) {
    AERO_SHADES("Aero Visor"),
    ROUND_SPECS("Retro Specs"),
    GOGGLES("Trail Goggles"),
    NONE("No Glasses")
}

enum class AvatarHairStyle(val label: String) {
    CLEAN("Clean Cut"),
    MUSTACHE("Handlebar"),
    BEARD("Gravel Beard"),
    WINDY_HAIR("Windy Tufts")
}

enum class AvatarSkinTone(val label: String, val fill: Color, val shadow: Color) {
    PORCELAIN("Light", Color(0xFFFFDFC4), Color(0xFFEBC1A1)),
    WARM_PEACH("Warm", Color(0xFFF3C69F), Color(0xFFD9A67C)),
    GOLDEN("Golden", Color(0xFFD99E6B), Color(0xFFBC7F4F)),
    CHESTNUT("Tan", Color(0xFFA96D44), Color(0xFF8C532E)),
    ESPRESSO("Deep", Color(0xFF6B4229), Color(0xFF512F1B))
}

enum class AvatarJerseyColor(val label: String, val jersey: Color, val helmet: Color) {
    VOLT("Volt Lime", VoltLime, Color(0xFF141821)),
    COBALT("Cobalt", CobaltBlue, Color(0xFFFFC933)),
    CORAL("Coral", CoralClimb, Color.White),
    MINT("Mint", MintSprint, Color(0xFF141821)),
    TANGERINE("Orange", Tangerine, Color.White),
    VIOLET("Violet", BubblegumViolet, VoltLime)
}

data class RiderProfile(
    val nickname: String = "Rider 1",
    val ftpWatts: Int = 200,
    val vibe: AvatarVibe = AvatarVibe.GRIN,
    val eyewear: AvatarEyewear = AvatarEyewear.AERO_SHADES,
    val hairStyle: AvatarHairStyle = AvatarHairStyle.WINDY_HAIR,
    val skinTone: AvatarSkinTone = AvatarSkinTone.WARM_PEACH,
    val jerseyColor: AvatarJerseyColor = AvatarJerseyColor.VOLT
) {
    val shortTag: String
        get() {
            val clean = nickname.trim().uppercase().replace(" ", "")
            return if (clean.isEmpty()) "YOU" else clean.take(4)
        }

    companion object {
        /**
         * Derives a permanent, deterministic 6-digit database-style Rider ID number (100000..999999)
         * directly from the user's globally unique Firebase Auth UID.
         */
        fun uniqueIdNumberFor(uid: String): Int {
            val clean = uid.trim()
            if (clean.isEmpty()) return 100000
            val digest = MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
            val unsigned32 = ((digest[0].toLong() and 0xFFL) shl 24) or
                ((digest[1].toLong() and 0xFFL) shl 16) or
                ((digest[2].toLong() and 0xFFL) shl 8) or
                (digest[3].toLong() and 0xFFL)
            return (100_000L + (unsigned32 % 900_000L)).toInt()
        }

        fun formatRiderId(uid: String): String = "#${uniqueIdNumberFor(uid)}"

        fun isDefaultPlaceholderNickname(raw: String?): Boolean {
            val trimmed = raw?.trim().orEmpty()
            return trimmed.isEmpty() ||
                trimmed.equals("Rider 1", ignoreCase = true) ||
                trimmed.equals("Player 1", ignoreCase = true)
        }
    }
}
