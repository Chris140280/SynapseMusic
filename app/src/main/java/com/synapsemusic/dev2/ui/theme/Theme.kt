package com.synapsemusic.dev2.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class AppColorTheme(val title: String, val primary: Color, val secondary: Color) {
    PURPLE("Synapse Purple", Color(0xFF9D85FF), Color(0xFF60D5FA)),
    CYBERPUNK("Neon Cyan", Color(0xFF00E5FF), Color(0xFFFF007F)),
    GOLD("Audiophile Gold", Color(0xFFFFD700), Color(0xFFFFA000)),
    EMERALD("Emerald Green", Color(0xFF10B981), Color(0xFF38BDF8)),
    CRIMSON("Ruby Crimson", Color(0xFFF43F5E), Color(0xFFFB7185))
}

enum class AppThemeMode(val title: String) {
    DARK("Dunkel"),
    LIGHT("Hell"),
    SYSTEM("Systemstandard")
}

@Composable
fun SynapseMusicTheme(
    colorTheme: AppColorTheme = AppColorTheme.PURPLE,
    themeMode: AppThemeMode = AppThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    val DarkColorScheme = darkColorScheme(
        primary = colorTheme.primary,
        secondary = colorTheme.secondary,
        background = SynapseBackgroundDark,
        surface = SynapseSurfaceDark,
        surfaceVariant = SynapseSurfaceVariantDark,
        onPrimary = SynapseBackgroundDark,
        onBackground = SynapseTextPrimary,
        onSurface = SynapseTextPrimary
    )

    val LightColorScheme = lightColorScheme(
        primary = colorTheme.primary,
        secondary = colorTheme.secondary,
        background = Color(0xFFF9FAFB),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFF3F4F6),
        onPrimary = Color.White,
        onBackground = Color(0xFF111827),
        onSurface = Color(0xFF111827)
    )

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
