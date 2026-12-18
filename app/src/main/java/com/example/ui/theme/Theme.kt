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
    surfaceVariant = AuroraColors.DarkSurfaceHigh,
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
    surfaceVariant = AuroraColors.LightSurfaceHigh,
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
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }

    val baseScheme = if (isDark) AuroraDarkColorScheme else AuroraLightColorScheme
    val colorScheme = if (highContrastEnabled) {
        if (isDark) {
            baseScheme.copy(
                background = AuroraColors.HcDarkBackground,
                surface = AuroraColors.HcDarkSurface,
                onSurface = AuroraColors.HcDarkOnSurface,
                onSurfaceVariant = AuroraColors.HcDarkOnSurfaceVariant,
                outline = AuroraColors.HcDarkOutline,
                outlineVariant = AuroraColors.HcDarkOutlineVariant
            )
        } else {
            baseScheme.copy(
                background = AuroraColors.HcLightBackground,
                surface = AuroraColors.HcLightSurface,
                onSurface = AuroraColors.HcLightOnSurface,
                onSurfaceVariant = AuroraColors.HcLightOnSurfaceVariant,
                outline = AuroraColors.HcLightOutline,
                outlineVariant = AuroraColors.HcLightOutlineVariant
            )
        }
    } else {
        baseScheme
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
            surfaceLowest = AuroraColors.DarkSurfaceLowest,
            surfaceLow = AuroraColors.DarkSurfaceLow,
            surfaceContainer = AuroraColors.DarkSurfaceContainer,
            surfaceHigh = AuroraColors.DarkSurfaceHigh,
            surfaceHighest = AuroraColors.DarkSurfaceHighest,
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
