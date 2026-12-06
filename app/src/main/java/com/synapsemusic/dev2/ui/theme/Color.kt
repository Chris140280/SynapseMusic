package com.synapsemusic.dev2.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

// Static dark palette constants (kept for reference / non-Composable use)
val SynapseBackgroundDark = Color(0xFF0F0F14)
val SynapseSurfaceDark = Color(0xFF1A1A24)
val SynapseSurfaceVariantDark = Color(0xFF262636)

// Static light palette constants
val SynapseBackgroundLight = Color(0xFFF6F7FB)
val SynapseSurfaceLight = Color(0xFFFFFFFF)
val SynapseSurfaceVariantLight = Color(0xFFECEFF6)

// Static glass palette constants
val SynapseBackgroundDarkGlass = Color(0xFF070913)
val SynapseSurfaceDarkGlass = Color(0x9E14192E)
val SynapseSurfaceVariantDarkGlass = Color(0x8A1E2542)

val SynapseBackgroundLightGlass = Color(0xFFEEF3FC)
val SynapseSurfaceLightGlass = Color(0xADFFFFFF)
val SynapseSurfaceVariantLightGlass = Color(0x99FFFFFF)

// Theme-aware colors — always use these inside @Composable contexts
val SynapseBackground: Color
    @Composable
    get() = MaterialTheme.colorScheme.background

val SynapseSurface: Color
    @Composable
    get() = MaterialTheme.colorScheme.surface

val SynapseSurfaceVariant: Color
    @Composable
    get() = MaterialTheme.colorScheme.surfaceVariant

val SynapsePrimary: Color
    @Composable
    get() = MaterialTheme.colorScheme.primary

val SynapseSecondary: Color
    @Composable
    get() = MaterialTheme.colorScheme.secondary

val SynapseOnPrimary: Color
    @Composable
    get() = MaterialTheme.colorScheme.onPrimary

val SynapseOnBackground: Color
    @Composable
    get() = MaterialTheme.colorScheme.onBackground

val SynapseOnSurface: Color
    @Composable
    get() = MaterialTheme.colorScheme.onSurface

val SynapseOnSurfaceVariant: Color
    @Composable
    get() = MaterialTheme.colorScheme.onSurfaceVariant

val SynapseHiResGold = Color(0xFFFFD700)
val SynapseLosslessBlue = Color(0xFF38BDF8)

// Static text colors (dark-theme fallbacks — prefer SynapseOnBackground/SynapseOnSurface)
val SynapseTextPrimary = Color(0xFFF3F4F6)
val SynapseTextSecondary = Color(0xFF9CA3AF)
