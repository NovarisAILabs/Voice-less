package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class AuroraExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surfaceContainer: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val isDark: Boolean
)

val LocalAuroraColors = staticCompositionLocalOf {
    AuroraExtendedColors(
        success = AuroraColors.DarkSuccess,
        onSuccess = AuroraColors.DarkOnSuccess,
        successContainer = AuroraColors.DarkSuccessContainer,
        onSuccessContainer = AuroraColors.DarkOnSuccessContainer,
        warning = AuroraColors.DarkWarning,
        warningContainer = AuroraColors.DarkWarningContainer,
        onWarningContainer = AuroraColors.DarkOnWarningContainer,
        surfaceLowest = AuroraColors.DarkSurfaceLowest,
        surfaceLow = AuroraColors.DarkSurfaceLow,
        surfaceContainer = AuroraColors.DarkSurfaceContainer,
        surfaceHigh = AuroraColors.DarkSurfaceHigh,
        surfaceHighest = AuroraColors.DarkSurfaceHighest,
        isDark = true
    )
}

val AuroraDarkColorScheme = darkColorScheme(
    primary = AuroraColors.DarkPrimary,
    onPrimary = AuroraColors.DarkOnPrimary,
    primaryContainer = AuroraColors.DarkPrimaryContainer,
    onPrimaryContainer = AuroraColors.DarkOnPrimaryContainer,
    secondary = AuroraColors.DarkSecondary,
    onSecondary = AuroraColors.DarkOnSecondary,
    secondaryContainer = AuroraColors.DarkSecondaryContainer,
    onSecondaryContainer = AuroraColors.DarkOnSecondaryContainer,
    tertiary = AuroraColors.DarkTertiary,
    onTertiary = AuroraColors.DarkOnTertiary,
    tertiaryContainer = AuroraColors.DarkTertiaryContainer,
    onTertiaryContainer = AuroraColors.DarkOnTertiaryContainer,
    error = AuroraColors.DarkError,
    onError = AuroraColors.DarkOnError,
    errorContainer = AuroraColors.DarkErrorContainer,
    onErrorContainer = AuroraColors.DarkOnErrorContainer,
    background = AuroraColors.DarkBackground,
    onBackground = AuroraColors.DarkOnBackground,
    surface = AuroraColors.DarkSurface,
    onSurface = AuroraColors.DarkOnSurface,
    surfaceVariant = AuroraColors.DarkSurfaceVariant,
    onSurfaceVariant = AuroraColors.DarkOnSurfaceVariant,
    outline = AuroraColors.DarkOutline,
    outlineVariant = AuroraColors.DarkOutlineVariant
)

val AuroraLightColorScheme = lightColorScheme(
    primary = AuroraColors.LightPrimary,
    onPrimary = AuroraColors.LightOnPrimary,
    primaryContainer = AuroraColors.LightPrimaryContainer,
    onPrimaryContainer = AuroraColors.LightOnPrimaryContainer,
    secondary = AuroraColors.LightSecondary,
    onSecondary = AuroraColors.LightOnSecondary,
    secondaryContainer = AuroraColors.LightSecondaryContainer,
    onSecondaryContainer = AuroraColors.LightOnSecondaryContainer,
    tertiary = AuroraColors.LightTertiary,
    onTertiary = AuroraColors.LightOnTertiary,
    tertiaryContainer = AuroraColors.LightTertiaryContainer,
    onTertiaryContainer = AuroraColors.LightOnTertiaryContainer,
    error = AuroraColors.LightError,
    onError = AuroraColors.LightOnError,
    errorContainer = AuroraColors.LightErrorContainer,
    onErrorContainer = AuroraColors.LightOnErrorContainer,
    background = AuroraColors.LightBackground,
    onBackground = AuroraColors.LightOnBackground,
    surface = AuroraColors.LightSurface,
    onSurface = AuroraColors.LightOnSurface,
    surfaceVariant = AuroraColors.LightSurfaceVariant,
    onSurfaceVariant = AuroraColors.LightOnSurfaceVariant,
    outline = AuroraColors.LightOutline,
    outlineVariant = AuroraColors.LightOutlineVariant
)

private val AuroraShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AuroraTheme(
    themeMode: String = "dark",
    largeTextEnabled: Boolean = false,
    highContrastEnabled: Boolean = false,
    themePreset: String = "aurora",
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }

    val isAmoled = themePreset == "amoled" && isDark
    val baseScheme = if (isDark) AuroraDarkColorScheme else AuroraLightColorScheme
    val accent = when (themePreset) {
        "spring" -> Color(0xFF56A77B)
        "summer" -> Color(0xFFE29A36)
        "autumn" -> Color(0xFFC46A3D)
        "winter" -> Color(0xFF6D9EC7)
        "sunrise" -> Color(0xFFE18A65)
        "daylight" -> Color(0xFF477BC4)
        "sunset" -> Color(0xFFC66B91)
        "midnight" -> Color(0xFF8172C8)
        "ocean" -> Color(0xFF238DAB)
        "forest" -> Color(0xFF43866B)
        "cosmic" -> Color(0xFF9A70C9)
        "neon" -> Color(0xFFB4D34A)
        "amoled" -> Color(0xFF8C8CFF)
        else -> if (isDark) AuroraColors.DarkPrimary else AuroraColors.LightPrimary
    }
    val themedBaseScheme = baseScheme.copy(
        primary = accent,
        secondary = accent.copy(alpha = 0.82f),
        tertiary = accent.copy(alpha = 0.68f),
        background = if (isAmoled) Color.Black else baseScheme.background,
        surface = if (isAmoled) Color.Black else baseScheme.surface,
        surfaceVariant = if (isAmoled) Color(0xFF111111) else baseScheme.surfaceVariant,
        surfaceContainerLowest = if (isAmoled) Color.Black else baseScheme.surfaceContainerLowest,
        surfaceContainerLow = if (isAmoled) Color(0xFF050505) else baseScheme.surfaceContainerLow,
        surfaceContainer = if (isAmoled) Color(0xFF0B0B0B) else baseScheme.surfaceContainer,
        surfaceContainerHigh = if (isAmoled) Color(0xFF111111) else baseScheme.surfaceContainerHigh,
        surfaceContainerHighest = if (isAmoled) Color(0xFF171717) else baseScheme.surfaceContainerHighest
    )
    val colorScheme = if (highContrastEnabled) {
        if (isDark) {
            themedBaseScheme.copy(
                background = AuroraColors.HcDarkBackground,
                surface = AuroraColors.HcDarkSurface,
                onSurface = AuroraColors.HcDarkOnSurface,
                onSurfaceVariant = AuroraColors.HcDarkOnSurfaceVariant,
                outline = AuroraColors.HcDarkOutline,
                outlineVariant = AuroraColors.HcDarkOutlineVariant
            )
        } else {
            themedBaseScheme.copy(
                background = AuroraColors.HcLightBackground,
                surface = AuroraColors.HcLightSurface,
                onSurface = AuroraColors.HcLightOnSurface,
                onSurfaceVariant = AuroraColors.HcLightOnSurfaceVariant,
                outline = AuroraColors.HcLightOutline,
                outlineVariant = AuroraColors.HcLightOutlineVariant
            )
        }
    } else {
        themedBaseScheme
    }

    val extendedColors = if (isDark) {
        AuroraExtendedColors(
            success = AuroraColors.DarkSuccess,
            onSuccess = AuroraColors.DarkOnSuccess,
            successContainer = AuroraColors.DarkSuccessContainer,
            onSuccessContainer = AuroraColors.DarkOnSuccessContainer,
            warning = AuroraColors.DarkWarning,
            warningContainer = AuroraColors.DarkWarningContainer,
            onWarningContainer = AuroraColors.DarkOnWarningContainer,
            surfaceLowest = if (isAmoled) Color.Black else AuroraColors.DarkSurfaceLowest,
            surfaceLow = if (isAmoled) Color(0xFF050505) else AuroraColors.DarkSurfaceLow,
            surfaceContainer = if (isAmoled) Color(0xFF0B0B0B) else AuroraColors.DarkSurfaceContainer,
            surfaceHigh = if (isAmoled) Color(0xFF111111) else AuroraColors.DarkSurfaceHigh,
            surfaceHighest = if (isAmoled) Color(0xFF171717) else AuroraColors.DarkSurfaceHighest,
            isDark = true
        )
    } else {
        AuroraExtendedColors(
            success = AuroraColors.LightSuccess,
            onSuccess = AuroraColors.LightOnSuccess,
            successContainer = AuroraColors.LightSuccessContainer,
            onSuccessContainer = AuroraColors.LightOnSuccessContainer,
            warning = AuroraColors.LightWarning,
            warningContainer = AuroraColors.LightWarningContainer,
            onWarningContainer = AuroraColors.LightOnWarningContainer,
            surfaceLowest = AuroraColors.LightSurfaceLowest,
            surfaceLow = AuroraColors.LightSurfaceLow,
            surfaceContainer = AuroraColors.LightSurfaceContainer,
            surfaceHigh = AuroraColors.LightSurfaceHigh,
            surfaceHighest = AuroraColors.LightSurfaceHighest,
            isDark = false
        )
    }

    val typography = if (largeTextEnabled) {
        val factor = 1.16f
        AuroraTypography.copy(
            displayLarge = AuroraTypography.displayLarge.copy(fontSize = AuroraTypography.displayLarge.fontSize * factor, lineHeight = AuroraTypography.displayLarge.lineHeight * factor),
            headlineLarge = AuroraTypography.headlineLarge.copy(fontSize = AuroraTypography.headlineLarge.fontSize * factor, lineHeight = AuroraTypography.headlineLarge.lineHeight * factor),
            headlineMedium = AuroraTypography.headlineMedium.copy(fontSize = AuroraTypography.headlineMedium.fontSize * factor, lineHeight = AuroraTypography.headlineMedium.lineHeight * factor),
            titleMedium = AuroraTypography.titleMedium.copy(fontSize = AuroraTypography.titleMedium.fontSize * factor, lineHeight = AuroraTypography.titleMedium.lineHeight * factor),
            bodyLarge = AuroraTypography.bodyLarge.copy(fontSize = AuroraTypography.bodyLarge.fontSize * factor, lineHeight = AuroraTypography.bodyLarge.lineHeight * factor),
            bodyMedium = AuroraTypography.bodyMedium.copy(fontSize = AuroraTypography.bodyMedium.fontSize * factor, lineHeight = AuroraTypography.bodyMedium.lineHeight * factor),
            labelLarge = AuroraTypography.labelLarge.copy(fontSize = AuroraTypography.labelLarge.fontSize * factor, lineHeight = AuroraTypography.labelLarge.lineHeight * factor),
            labelSmall = AuroraTypography.labelSmall.copy(fontSize = AuroraTypography.labelSmall.fontSize * factor, lineHeight = AuroraTypography.labelSmall.lineHeight * factor)
        )
    } else {
        AuroraTypography
    }

    CompositionLocalProvider(LocalAuroraColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = AuroraShapes,
            content = content
        )
    }
}
