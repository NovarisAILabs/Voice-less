package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// AURORA — Personal Intelligence Design System Tokens
object AuroraColors {
    // Light Palette
    val LightPrimary = Color(0xFF005C55)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFF0F766E)
    val LightOnPrimaryContainer = Color(0xFFA3FAEF)
    val LightSecondary = Color(0xFF466460)
    val LightOnSecondary = Color(0xFFFFFFFF)
    val LightSecondaryContainer = Color(0xFFC5E6E1)
    val LightOnSecondaryContainer = Color(0xFF4A6864)
    val LightTertiary = Color(0xFF7F4025)
    val LightOnTertiary = Color(0xFFFFFFFF)
    val LightTertiaryContainer = Color(0xFF9C573A)
    val LightOnTertiaryContainer = Color(0xFFFFEDE6)
    val LightError = Color(0xFFBA1A1A)
    val LightOnError = Color(0xFFFFFFFF)
    val LightErrorContainer = Color(0xFFFFDAD6)
    val LightOnErrorContainer = Color(0xFF93000A)
    val LightSuccess = Color(0xFF0F766E)
    val LightOnSuccess = Color(0xFFFFFFFF)
    val LightSuccessContainer = Color(0xFFCCFBF1)
    val LightOnSuccessContainer = Color(0xFF134E4A)
    val LightWarning = Color(0xFFB45309)
    val LightWarningContainer = Color(0xFFFEF3C7)
    val LightOnWarningContainer = Color(0xFF78350F)
    val LightBackground = Color(0xFFF7FAF8)
    val LightOnBackground = Color(0xFF181C1C)
    val LightSurface = Color(0xFFF7FAF8)
    val LightSurfaceLowest = Color(0xFFFFFFFF)
    val LightSurfaceLow = Color(0xFFF1F4F3)
    val LightSurfaceContainer = Color(0xFFEBEFED)
    val LightSurfaceHigh = Color(0xFFE5E9E7)
    val LightSurfaceHighest = Color(0xFFE0E3E1)
    val LightOnSurface = Color(0xFF181C1C)
    val LightSurfaceVariant = Color(0xFFD9E5E2)
    val LightOnSurfaceVariant = Color(0xFF3E4947)
    val LightOutline = Color(0xFF6E7977)
    val LightOutlineVariant = Color(0xFFBDC9C6)

    // Dark Palette (Default)
    val DarkPrimary = Color(0xFF80D5CB)
    val DarkOnPrimary = Color(0xFF003733)
    val DarkPrimaryContainer = Color(0xFF0F766E)
    val DarkOnPrimaryContainer = Color(0xFFA3FAEF)
    val DarkSecondary = Color(0xFFACCDC8)
    val DarkOnSecondary = Color(0xFF173532)
    val DarkSecondaryContainer = Color(0xFF304E4B)
    val DarkOnSecondaryContainer = Color(0xFF9EBFBA)
    val DarkTertiary = Color(0xFFFFB598)
    val DarkOnTertiary = Color(0xFF552007)
    val DarkTertiaryContainer = Color(0xFF9C573A)
    val DarkOnTertiaryContainer = Color(0xFFFFEDE6)
    val DarkError = Color(0xFFFFB4AB)
    val DarkOnError = Color(0xFF690005)
    val DarkErrorContainer = Color(0xFF93000A)
    val DarkOnErrorContainer = Color(0xFFFFDAD6)
    val DarkSuccess = Color(0xFF5EEAD4)
    val DarkOnSuccess = Color(0xFF042F2E)
    val DarkSuccessContainer = Color(0xFF115E59)
    val DarkOnSuccessContainer = Color(0xFFCCFBF1)
    val DarkWarning = Color(0xFFFCD34D)
    val DarkWarningContainer = Color(0xFF78350F)
    val DarkOnWarningContainer = Color(0xFFFEF3C7)
    val DarkBackground = Color(0xFF101414)
    val DarkOnBackground = Color(0xFFE0E3E1)
    val DarkSurface = Color(0xFF101414)
    val DarkSurfaceLowest = Color(0xFF0B0F0E)
    val DarkSurfaceLow = Color(0xFF181C1C)
    val DarkSurfaceContainer = Color(0xFF1C2020)
    val DarkSurfaceHigh = Color(0xFF262B2A)
    val DarkSurfaceHighest = Color(0xFF313635)
    val DarkOnSurface = Color(0xFFE0E3E1)
    val DarkSurfaceVariant = Color(0xFF3E4947)
    val DarkOnSurfaceVariant = Color(0xFFBDC9C6)
    val DarkOutline = Color(0xFF889391)
    val DarkOutlineVariant = Color(0xFF3E4947)

    // High-Contrast Overrides
    val HcDarkBackground = Color(0xFF05070B)
    val HcDarkSurface = Color(0xFF0B0E14)
    val HcDarkOnSurface = Color(0xFFFFFFFF)
    val HcDarkOnSurfaceVariant = Color(0xFFE2E8F0)
    val HcDarkOutline = Color(0xFF94A3B8)
    val HcDarkOutlineVariant = Color(0xFF64748B)
    val HcLightBackground = Color(0xFFFFFFFF)
    val HcLightSurface = Color(0xFFFFFFFF)
    val HcLightOnSurface = Color(0xFF020617)
    val HcLightOnSurfaceVariant = Color(0xFF1E293B)
    val HcLightOutline = Color(0xFF334155)
    val HcLightOutlineVariant = Color(0xFF475569)

    // Orb & Spatial Accents
    val OrbCobalt = Color(0xFF3B82F6)
    val OrbViolet = Color(0xFF8B5CF6)
    val OrbMagenta = Color(0xFFEC4899)
    val OrbTeal = Color(0xFF14B8A6)
    val OrbCyan = Color(0xFF38BDF8)
    val OrbEmerald = Color(0xFF34D399)
}

data class ReplyColorOption(
    val key: String,
    val label: String,
    val darkColor: Color,
    val lightColor: Color
)

val ReplyColorOptions = listOf(
    ReplyColorOption("default", "Adaptive", Color(0xFFE1E2ED), Color(0xFF191B23)),
    ReplyColorOption("aurora_cyan", "Sky Cyan", Color(0xFF7DD3FC), Color(0xFF0369A1)),
    ReplyColorOption("emerald_mint", "Mint Glow", Color(0xFF6EE7B7), Color(0xFF047857)),
    ReplyColorOption("warm_amber", "Warm Gold", Color(0xFFFDE68A), Color(0xFFB45309)),
    ReplyColorOption("soft_lavender", "Lavender", Color(0xFFD8B4FE), Color(0xFF6D28D9)),
    ReplyColorOption("rose_coral", "Coral Rose", Color(0xFFFDA4AF), Color(0xFFBE123C))
)

fun resolveReplyTextColor(key: String, isDark: Boolean, fallback: Color): Color {
    val option = ReplyColorOptions.firstOrNull { it.key == key } ?: return fallback
    if (option.key == "default") return fallback
    return if (isDark) option.darkColor else option.lightColor
}
