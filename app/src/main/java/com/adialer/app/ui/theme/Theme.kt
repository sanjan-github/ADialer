package com.adialer.app.ui.theme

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

private val FallbackLightColors = lightColorScheme(
    primary = Color(0xFF2B50D8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF0E1F63),
    secondary = Color(0xFF0F6D6E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6F1F1),
    onSecondaryContainer = Color(0xFF063233),
    tertiary = Color(0xFF5D4688),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFECE4FA),
    onTertiaryContainer = Color(0xFF211142),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF161B26),
    surface = Color(0xFFF6F7FB),
    onSurface = Color(0xFF161B26),
    surfaceVariant = Color(0xFFE9ECF4),
    onSurfaceVariant = Color(0xFF555E70),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF0F2F8),
    surfaceContainerHigh = Color(0xFFE8ECF4),
    surfaceContainerHighest = Color(0xFFDFE4EE),
    outline = Color(0xFF8C95A6),
    outlineVariant = Color(0xFFD5DBE7),
    error = Color(0xFFB42318),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF55160C)
)

private val FallbackDarkColors = darkColorScheme(
    primary = Color(0xFFB8C4FF),
    onPrimary = Color(0xFF00218C),
    primaryContainer = Color(0xFF1F3092),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFF80D4D6),
    onSecondary = Color(0xFF003738),
    secondaryContainer = Color(0xFF004F51),
    onSecondaryContainer = Color(0xFF9DF0F2),
    tertiary = Color(0xFFD6BBFB),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val LocalIsAmoled = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun adialerCardBorder(): androidx.compose.foundation.BorderStroke? =
    if (LocalIsAmoled.current) {
        androidx.compose.foundation.BorderStroke(
            androidx.compose.ui.unit.Dp(1f),
            MaterialTheme.colorScheme.outlineVariant
        )
    } else {
        null
    }

@Composable
fun ADialerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledBlack: Boolean = false,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val isAmoled = darkTheme && amoledBlack
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColors
        else -> FallbackLightColors
    }

    val colorScheme = if (isAmoled) {
        baseScheme.copy(
            background = androidx.compose.ui.graphics.Color(0xFF000000),
            surface = androidx.compose.ui.graphics.Color(0xFF000000),
            surfaceDim = androidx.compose.ui.graphics.Color(0xFF000000),
            surfaceBright = androidx.compose.ui.graphics.Color(0xFF1A1A1E),
            surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF000000),
            surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF0A0A0C),
            surfaceContainer = androidx.compose.ui.graphics.Color(0xFF121215),
            surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF18181C),
            surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF202025),
            surfaceVariant = androidx.compose.ui.graphics.Color(0xFF141418),
            outlineVariant = androidx.compose.ui.graphics.Color(0xFF2C2C2E),
            surfaceTint = androidx.compose.ui.graphics.Color.Unspecified
        )
    } else {
        baseScheme
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalIsAmoled provides isAmoled) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ADialerTypography,
            shapes = ADialerShapes,
            content = content
        )
    }
}
