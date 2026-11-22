package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColorScheme = lightColorScheme(
    primary = CobaltBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FF),
    onPrimaryContainer = InkNavy,
    secondary = VoltLime,
    onSecondary = InkNavy,
    secondaryContainer = Color(0xFFECFCC0),
    onSecondaryContainer = InkNavy,
    tertiary = CoralClimb,
    onTertiary = Color.White,
    background = PaperCream,
    onBackground = InkNavy,
    surface = SurfaceWhite,
    onSurface = InkNavy,
    surfaceVariant = Color(0xFFEAF0F8),
    onSurfaceVariant = SlateMuted,
    outline = Color(0xFFCFD8E6)
)

private val DarkColorScheme = darkColorScheme(
    primary = VoltLime,
    onPrimary = InkNavy,
    primaryContainer = Color(0xFF334400),
    onPrimaryContainer = VoltLime,
    secondary = CobaltBlue,
    onSecondary = Color.White,
    secondaryContainer = CobaltDark,
    onSecondaryContainer = Color.White,
    tertiary = CoralClimb,
    onTertiary = Color.White,
    background = InkNavy,
    onBackground = PaperCream,
    surface = AsphaltDark,
    onSurface = PaperCream,
    surfaceVariant = Color(0xFF2D3546),
    onSurfaceVariant = Color(0xFFABB5C7),
    outline = Color(0xFF3F495E)
)

@Composable
fun WattLoopTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WattLoopTypography,
        content = content
    )
}
