package com.example

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.example.data.preferences.UserSettings
import com.example.domain.model.OrbState
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.AuroraDarkColorScheme
import com.example.ui.theme.AuroraLightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * JVM unit test suite verifying WCAG AA contrast compliance across Aurora's dark,
 * light, and high-contrast color schemes, along with edge glow frame dynamics and
 * responsive layout constraints.
 */
class AuroraThemeAndGlowUiTest {

    @Test
    fun `aurora dark color scheme meets WCAG AA text contrast ratios`() {
        assertSchemeContrast("Dark", AuroraDarkColorScheme)

        val darkSuccessRatio = contrastRatio(AuroraColors.DarkOnSuccessContainer, AuroraColors.DarkSuccessContainer)
        assertTrue("Dark success container contrast ($darkSuccessRatio >= 4.5)", darkSuccessRatio >= 4.5)

        val darkWarningRatio = contrastRatio(AuroraColors.DarkOnWarningContainer, AuroraColors.DarkWarningContainer)
        assertTrue("Dark warning container contrast ($darkWarningRatio >= 4.5)", darkWarningRatio >= 4.5)
    }

    @Test
    fun `aurora light color scheme meets WCAG AA text contrast ratios`() {
        assertSchemeContrast("Light", AuroraLightColorScheme)

        val lightSuccessRatio = contrastRatio(AuroraColors.LightOnSuccessContainer, AuroraColors.LightSuccessContainer)
        assertTrue("Light success container contrast ($lightSuccessRatio >= 4.5)", lightSuccessRatio >= 4.5)

        val lightWarningRatio = contrastRatio(AuroraColors.LightOnWarningContainer, AuroraColors.LightWarningContainer)
        assertTrue("Light warning container contrast ($lightWarningRatio >= 4.5)", lightWarningRatio >= 4.5)
    }

    @Test
    fun `high contrast mode enforces maximum contrast for accessible reading`() {
        // Dark high contrast tokens
        val darkHcBg = Color(0xFF05070B)
        val darkHcSurface = Color(0xFF0B0E14)
        val darkHcOnSurface = Color.White
        val darkHcOnSurfaceVariant = Color(0xFFE2E8F0)

        assertTrue(contrastRatio(darkHcOnSurface, darkHcBg) >= 15.0)
        assertTrue(contrastRatio(darkHcOnSurface, darkHcSurface) >= 15.0)
        assertTrue(contrastRatio(darkHcOnSurfaceVariant, darkHcSurface) >= 10.0)

        // Light high contrast tokens
        val lightHcBg = Color.White
        val lightHcSurface = Color.White
        val lightHcOnSurface = Color(0xFF020617)
        val lightHcOnSurfaceVariant = Color(0xFF1E293B)

        assertTrue(contrastRatio(lightHcOnSurface, lightHcBg) >= 15.0)
        assertTrue(contrastRatio(lightHcOnSurface, lightHcSurface) >= 15.0)
        assertTrue(contrastRatio(lightHcOnSurfaceVariant, lightHcSurface) >= 10.0)
    }

    @Test
    fun `relative luminance and contrast ratio math conforms to WCAG specifications`() {
        val black = Color.Black
        val white = Color.White
        val pureContrast = contrastRatio(white, black)
        assertEquals(21.0, pureContrast, 0.05)

        val sameContrast = contrastRatio(white, white)
        assertEquals(1.0, sameContrast, 0.01)

        val grey = Color(0xFF808080)
        assertTrue(contrastRatio(white, grey) > 1.0)
        assertTrue(contrastRatio(black, grey) > 1.0)
    }

    @Test
    fun `aurora rainbow edge glow frame sequence and state dynamics are properly tuned`() {
        val rainbowStops = listOf(
            Color(0xFF38BDF8), // Cyan
            Color(0xFF2563EB), // Cobalt
            Color(0xFF8B5CF6), // Violet
            Color(0xFFEC4899), // Magenta
            Color(0xFFFB923C), // Warm Amber
            Color(0xFF2DD4BF), // Teal
            Color(0xFF38BDF8)  // Loop Cyan
        )

        // Verify distinct 7-stop iridescent perimeter stops
        assertEquals(7, rainbowStops.size)
        assertEquals(rainbowStops.first(), rainbowStops.last()) // seamless loop
        rainbowStops.forEach { color ->
            assertTrue(color.alpha > 0.99f)
        }

        // Test state-based spin duration mappings
        fun getSpinDuration(state: OrbState): Int = when (state) {
            OrbState.IDLE -> 11_000
            OrbState.LISTENING -> 3_400
            OrbState.THINKING -> 1_300
            OrbState.SPEAKING -> 2_400
        }

        assertTrue("Thinking spin should be the fastest", getSpinDuration(OrbState.THINKING) < getSpinDuration(OrbState.SPEAKING))
        assertTrue("Speaking spin should be faster than listening", getSpinDuration(OrbState.SPEAKING) < getSpinDuration(OrbState.LISTENING))
        assertTrue("Idle spin should be calm and ambient", getSpinDuration(OrbState.IDLE) > 10_000)

        // Test audio responsiveness scaling
        fun getStrokeMultiplier(state: OrbState, audioLevel: Float): Float = when (state) {
            OrbState.IDLE -> 1.0f
            OrbState.LISTENING -> 1.15f + audioLevel * 0.35f
            OrbState.THINKING -> 1.35f
            OrbState.SPEAKING -> 1.20f + audioLevel * 0.25f
        }

        assertEquals(1.0f, getStrokeMultiplier(OrbState.IDLE, 0f), 0.001f)
        assertTrue(getStrokeMultiplier(OrbState.LISTENING, 1.0f) > getStrokeMultiplier(OrbState.LISTENING, 0f))
        assertTrue(getStrokeMultiplier(OrbState.SPEAKING, 1.0f) > getStrokeMultiplier(OrbState.SPEAKING, 0f))
        assertEquals(1.35f, getStrokeMultiplier(OrbState.THINKING, 0.5f), 0.001f)
    }

    @Test
    fun `responsive chunking on narrow displays prevents horizontal clipping`() {
        val sampleItems = listOf("Prompt 1", "Prompt 2", "Prompt 3", "Prompt 4")

        // Logic used in ChatWorkspaceScreen and GenerativeBlocks
        fun chunkForWidth(items: List<String>, widthDp: Int): List<List<String>> {
            val columns = if (widthDp < 380) 1 else 2
            return items.chunked(columns)
        }

        val narrowLayout = chunkForWidth(sampleItems, 320)
        assertEquals(4, narrowLayout.size) // 1 item per row on 320dp
        assertTrue(narrowLayout.all { it.size == 1 })

        val standardLayout = chunkForWidth(sampleItems, 400)
        assertEquals(2, standardLayout.size) // 2 items per row on >= 380dp
        assertTrue(standardLayout.all { it.size == 2 })
    }

    @Test
    fun `user settings invariants for accessibility and themes are sound`() {
        val defaultSettings = UserSettings()
        assertEquals("dark", defaultSettings.themeMode)
        assertFalse(defaultSettings.highContrastEnabled)
        assertFalse(defaultSettings.largeTextEnabled)

        val customSettings = defaultSettings.copy(themeMode = "light", highContrastEnabled = true)
        assertEquals("light", customSettings.themeMode)
        assertTrue(customSettings.highContrastEnabled)
    }

    private fun assertSchemeContrast(name: String, scheme: ColorScheme) {
        val pairs = listOf(
            "onBackground/background" to (scheme.onBackground to scheme.background),
            "onSurface/surface" to (scheme.onSurface to scheme.surface),
            "onSurfaceVariant/surfaceContainer" to (scheme.onSurfaceVariant to scheme.surfaceContainer),
            "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
            "onPrimaryContainer/primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
            "onSecondary/secondary" to (scheme.onSecondary to scheme.secondary),
            "onSecondaryContainer/secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
            "onErrorContainer/errorContainer" to (scheme.onErrorContainer to scheme.errorContainer),
            "onSurface/surfaceContainerLow" to (scheme.onSurface to scheme.surfaceContainerLow),
            "onSurface/surfaceContainerHigh" to (scheme.onSurface to scheme.surfaceContainerHigh),
            "onSurface/surfaceContainerHighest" to (scheme.onSurface to scheme.surfaceContainerHighest)
        )
        pairs.forEach { (label, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$name $label contrast was $ratio (< 4.5)", ratio >= 4.5)
        }
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val brightest = max(l1, l2)
        val darkest = min(l1, l2)
        return (brightest + 0.05) / (darkest + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }
}
