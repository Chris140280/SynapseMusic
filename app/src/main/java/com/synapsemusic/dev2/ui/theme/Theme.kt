package com.synapsemusic.dev2.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class AppColorTheme(
    val title: String,
    val primary: Color,
    val secondary: Color,
    val lightPrimary: Color = primary,
    val lightSecondary: Color = secondary
) {
    PURPLE("Synapse Purple", Color(0xFF9D85FF), Color(0xFF60D5FA), Color(0xFF7C3AED), Color(0xFF0284C7)),
    CYBERPUNK("Neon Cyan", Color(0xFF00E5FF), Color(0xFFFF007F), Color(0xFF0097A7), Color(0xFFD81B60)),
    GOLD("Audiophile Gold", Color(0xFFFFD700), Color(0xFFFFA000), Color(0xFFD97706), Color(0xFFB45309)),
    EMERALD("Emerald Green", Color(0xFF10B981), Color(0xFF38BDF8), Color(0xFF059669), Color(0xFF0284C7)),
    CRIMSON("Ruby Crimson", Color(0xFFF43F5E), Color(0xFFFB7185), Color(0xFFE11D48), Color(0xFFF43F5E)),
    OCEAN("Ocean Blue", Color(0xFF3B82F6), Color(0xFF22D3EE), Color(0xFF2563EB), Color(0xFF0891B2)),
    COBALT("Cobalt Indigo", Color(0xFF6366F1), Color(0xFFA855F7), Color(0xFF4F46E5), Color(0xFF9333EA)),
    SUNSET("Sunset Amber", Color(0xFFFF6B35), Color(0xFFFFBE0B), Color(0xFFEA580C), Color(0xFFD97706)),
    ORCHID("Velvet Orchid", Color(0xFFE879F9), Color(0xFFF472B6), Color(0xFFC026D3), Color(0xFFDB2777)),
    MINT("Arctic Mint", Color(0xFF2DD4BF), Color(0xFF67E8F9), Color(0xFF0D9488), Color(0xFF0891B2)),
    LIME("Electric Lime", Color(0xFF84CC16), Color(0xFF22C55E), Color(0xFF65A30D), Color(0xFF16A34A)),
    COPPER("Warm Copper", Color(0xFFE07A5F), Color(0xFFF2CC8F), Color(0xFFC2410C), Color(0xFFB45309)),
    SAKURA("Sakura Rose", Color(0xFFFB7185), Color(0xFFF9A8D4), Color(0xFFE11D48), Color(0xFFDB2777)),
    SLATE("Steel Mono", Color(0xFF94A3B8), Color(0xFFCBD5E1), Color(0xFF475569), Color(0xFF64748B))
}

enum class AppThemeMode(val title: String, val isGlass: Boolean = false) {
    DARK("Dunkel"),
    LIGHT("Hell"),
    SYSTEM("System"),
    DARK_GLASS("Dark Glass", isGlass = true),
    LIGHT_GLASS("Light Glass", isGlass = true)
}

@Immutable
data class SynapseThemeStyle(
    val isDark: Boolean = true,
    val isGlass: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val colorTheme: AppColorTheme = AppColorTheme.PURPLE,
    val glassBorderTopColor: Color = Color.Transparent,
    val glassBorderBottomColor: Color = Color.Transparent,
    val dialogContainerColor: Color = SynapseSurfaceVariantDark
)

val LocalSynapseThemeStyle = staticCompositionLocalOf { SynapseThemeStyle() }

@Composable
fun synapseGlassBorder(
    isSelected: Boolean = false,
    width: Dp = 1.dp
): BorderStroke? {
    val style = LocalSynapseThemeStyle.current
    if (!style.isGlass) {
        return if (isSelected) BorderStroke(1.5.dp, SynapsePrimary) else null
    }
    val topColor = if (isSelected) {
        SynapsePrimary.copy(alpha = 0.85f)
    } else {
        style.glassBorderTopColor
    }
    val bottomColor = if (isSelected) {
        SynapseSecondary.copy(alpha = 0.55f)
    } else {
        style.glassBorderBottomColor
    }
    return BorderStroke(
        width = if (isSelected) 1.5.dp else width,
        brush = Brush.linearGradient(colors = listOf(topColor, bottomColor))
    )
}

@Composable
fun synapseSheetContainerColor(): Color {
    return LocalSynapseThemeStyle.current.dialogContainerColor
}

@Composable
fun synapseGlassDividerColor(): Color {
    val style = LocalSynapseThemeStyle.current
    return when {
        style.isGlass && style.isDark -> Color.White.copy(alpha = 0.14f)
        style.isGlass && !style.isDark -> Color.White.copy(alpha = 0.78f)
        style.isDark -> Color(0xFF2C2C3C)
        else -> Color(0xFFE2E8F0)
    }
}

@Composable
fun SynapseAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalSynapseThemeStyle.current
    val primary = SynapsePrimary
    val secondary = SynapseSecondary

    val bgModifier = if (style.isGlass) {
        val baseGradient = if (style.isDark) {
            listOf(Color(0xFF060812), Color(0xFF0D1326), Color(0xFF070A15))
        } else {
            listOf(Color(0xFFEBF0FF), Color(0xFFF7F9FF), Color(0xFFE4F1FE))
        }
        Modifier
            .background(Brush.verticalGradient(colors = baseGradient))
            .drawBehind {
                val topOrbRadius = size.maxDimension * 0.65f
                val bottomOrbRadius = size.maxDimension * 0.60f
                val midOrbRadius = size.maxDimension * 0.45f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = if (style.isDark) 0.28f else 0.22f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.14f),
                        radius = topOrbRadius
                    ),
                    radius = topOrbRadius,
                    center = Offset(size.width * 0.12f, size.height * 0.14f)
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondary.copy(alpha = if (style.isDark) 0.22f else 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.90f, size.height * 0.82f),
                        radius = bottomOrbRadius
                    ),
                    radius = bottomOrbRadius,
                    center = Offset(size.width * 0.90f, size.height * 0.82f)
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = if (style.isDark) 0.12f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.28f),
                        radius = midOrbRadius
                    ),
                    radius = midOrbRadius,
                    center = Offset(size.width * 0.82f, size.height * 0.28f)
                )
            }
    } else {
        Modifier.background(SynapseBackground)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(bgModifier),
        content = content
    )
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
        AppThemeMode.DARK, AppThemeMode.DARK_GLASS -> true
        AppThemeMode.LIGHT, AppThemeMode.LIGHT_GLASS -> false
        AppThemeMode.SYSTEM -> systemDark
    }
    val isGlass = themeMode.isGlass

    val activePrimary = if (darkTheme) colorTheme.primary else colorTheme.lightPrimary
    val activeSecondary = if (darkTheme) colorTheme.secondary else colorTheme.lightSecondary
    val onPrimaryColor = if (activePrimary.luminance() > 0.45f) Color(0xFF0F172A) else Color.White

    val darkColorScheme = darkColorScheme(
        primary = activePrimary,
        secondary = activeSecondary,
        background = if (isGlass) SynapseBackgroundDarkGlass else SynapseBackgroundDark,
        surface = if (isGlass) SynapseSurfaceDarkGlass else SynapseSurfaceDark,
        surfaceVariant = if (isGlass) SynapseSurfaceVariantDarkGlass else SynapseSurfaceVariantDark,
        onPrimary = onPrimaryColor,
        onSecondary = if (activeSecondary.luminance() > 0.45f) Color(0xFF0F172A) else Color.White,
        onBackground = SynapseTextPrimary,
        onSurface = SynapseTextPrimary,
        onSurfaceVariant = Color(0xFF9CA3AF),
        outline = if (isGlass) Color.White.copy(alpha = 0.22f) else Color(0xFF3F3F52),
        outlineVariant = if (isGlass) Color.White.copy(alpha = 0.14f) else Color(0xFF2C2C3C)
    )

    val lightColorScheme = lightColorScheme(
        primary = activePrimary,
        secondary = activeSecondary,
        background = if (isGlass) SynapseBackgroundLightGlass else SynapseBackgroundLight,
        surface = if (isGlass) SynapseSurfaceLightGlass else SynapseSurfaceLight,
        surfaceVariant = if (isGlass) SynapseSurfaceVariantLightGlass else SynapseSurfaceVariantLight,
        onPrimary = onPrimaryColor,
        onSecondary = if (activeSecondary.luminance() > 0.45f) Color(0xFF0F172A) else Color.White,
        onBackground = Color(0xFF0F172A),
        onSurface = Color(0xFF0F172A),
        onSurfaceVariant = Color(0xFF475569),
        outline = if (isGlass) Color(0xFF94A3B8).copy(alpha = 0.45f) else Color(0xFFCBD5E1),
        outlineVariant = if (isGlass) Color.White.copy(alpha = 0.70f) else Color(0xFFE2E8F0)
    )

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme
        else -> lightColorScheme
    }

    val themeStyle = SynapseThemeStyle(
        isDark = darkTheme,
        isGlass = isGlass,
        themeMode = themeMode,
        colorTheme = colorTheme,
        glassBorderTopColor = if (darkTheme) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.92f),
        glassBorderBottomColor = if (darkTheme) Color.White.copy(alpha = 0.06f) else activePrimary.copy(alpha = 0.22f),
        dialogContainerColor = when {
            isGlass && darkTheme -> Color(0xFF151B2E).copy(alpha = 0.92f)
            isGlass && !darkTheme -> Color(0xFFF6F9FF).copy(alpha = 0.94f)
            darkTheme -> SynapseSurfaceVariantDark
            else -> SynapseSurfaceLight
        }
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = if (isGlass) Color.Transparent.toArgb() else colorScheme.background.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalSynapseThemeStyle provides themeStyle) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
