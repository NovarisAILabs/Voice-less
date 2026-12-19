package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// AURORA — Personal Intelligence Design System Tokens
object AuroraColors {
    // Light Palette
    val LightPrimary = Color(0xFF004AC6)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFF2563EB)
    val LightOnPrimaryContainer = Color(0xFFEEEFFF)
    val LightSecondary = Color(0xFF495C95)
    val LightOnSecondary = Color(0xFFFFFFFF)
    val LightSecondaryContainer = Color(0xFFACBFFF)
    val LightOnSecondaryContainer = Color(0xFF394C84)
    val LightTertiary = Color(0xFF943700)
    val LightOnTertiary = Color(0xFFFFFFFF)
    val LightTertiaryContainer = Color(0xFFBC4800)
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
    val LightBackground = Color(0xFFFAF8FF)
    val LightOnBackground = Color(0xFF191B23)
    val LightSurface = Color(0xFFFAF8FF)
    val LightSurfaceLowest = Color(0xFFFFFFFF)
    val LightSurfaceLow = Color(0xFFF3F3FE)
    val LightSurfaceContainer = Color(0xFFEDEDF9)
    val LightSurfaceHigh = Color(0xFFE7E7F3)
    val LightSurfaceHighest = Color(0xFFE1E2ED)
    val LightOnSurface = Color(0xFF191B23)
    val LightOnSurfaceVariant = Color(0xFF434655)
    val LightOutline = Color(0xFF737686)
    val LightOutlineVariant = Color(0xFFC3C6D7)

    // Dark Palette (Default)
    val DarkPrimary = Color(0xFFB4C5FF)
    val DarkOnPrimary = Color(0xFF002A78)
    val DarkPrimaryContainer = Color(0xFF2563EB)
    val DarkOnPrimaryContainer = Color(0xFFEEEFFF)
    val DarkSecondary = Color(0xFFB4C5FF)
    val DarkOnSecondary = Color(0xFF182D63)
    val DarkSecondaryContainer = Color(0xFF273A6B)
    val DarkOnSecondaryContainer = Color(0xFFDCE6FF)
    val DarkTertiary = Color(0xFFFFB596)
    val DarkOnTertiary = Color(0xFF581E00)
    val DarkTertiaryContainer = Color(0xFFBC4800)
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
    val DarkBackground = Color(0xFF11131B)
    val DarkOnBackground = Color(0xFFE1E2ED)
    val DarkSurface = Color(0xFF11131B)
    val DarkSurfaceLowest = Color(0xFF0C0E16)
    val DarkSurfaceLow = Color(0xFF191B23)
    val DarkSurfaceContainer = Color(0xFF1D1F27)
    val DarkSurfaceHigh = Color(0xFF282A32)
    val DarkSurfaceHighest = Color(0xFF32343D)
    val DarkOnSurface = Color(0xFFE1E2ED)
    val DarkOnSurfaceVariant = Color(0xFFC3C6D7)
    val DarkOutline = Color(0xFF8D90A0)
    val DarkOutlineVariant = Color(0xFF5E6478)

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
