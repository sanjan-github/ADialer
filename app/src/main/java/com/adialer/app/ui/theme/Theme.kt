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
    primary = Color(0xFF3949AB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF001258),
    secondary = Color(0xFF00696B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF9DF0F2),
    onSecondaryContainer = Color(0xFF002021),
    tertiary = Color(0xFF6B538C),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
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
            content = content
        )
    }
}
