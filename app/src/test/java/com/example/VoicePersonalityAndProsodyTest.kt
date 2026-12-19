package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.engines.AuroraKokoroVoiceEngine
import com.example.data.engines.AuroraVoiceProfiles
import com.example.data.engines.CartesiaVoiceEngine
import com.example.data.engines.ElevenLabsVoiceEngine
import com.example.data.engines.VoiceCloneEngine
import com.example.ui.theme.ReplyColorOptions
import com.example.ui.theme.ReplyFontOptions
import com.example.ui.theme.resolveReplyTextColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class VoicePersonalityAndProsodyTest {

    @Test
    fun `builtInVoices includes all six voices including Jarvis and Bella with distinct personalities`() {
        val voices = AuroraVoiceProfiles.builtInVoices
        assertEquals(6, voices.size)
        val ids = voices.map { it.id }
        assertEquals(listOf("Nova", "Orion", "Lyra", "Atlas", "Jarvis", "Bella"), ids)

        // Distinct system prompts and non-blank taglines
        assertEquals(6, voices.map { it.personalitySystemPrompt }.distinct().size)
        assertTrue(voices.all { it.personalityTagline.isNotBlank() && it.archetype.isNotBlank() })

        // Jarvis and Bella resolve to valid distinct Kokoro, Cartesia, and ElevenLabs voice IDs
        assertEquals(10, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("Jarvis"))
        assertEquals(3, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("Bella"))
        // Existing af_bella compatibility preserved
        assertEquals(1, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("af_bella"))

        val jarvisIdx = AuroraVoiceProfiles.resolveVoiceIndex("Jarvis")
        val bellaIdx = AuroraVoiceProfiles.resolveVoiceIndex("Bella")
        assertEquals(4, jarvisIdx)
        assertEquals(5, bellaIdx)
        assertNotEquals(CartesiaVoiceEngine.resolveVoiceId(jarvisIdx), CartesiaVoiceEngine.resolveVoiceId(bellaIdx))
        assertNotEquals(ElevenLabsVoiceEngine.resolveVoiceId(jarvisIdx), ElevenLabsVoiceEngine.resolveVoiceId(bellaIdx))
    }

    @Test
    fun `analyzeVoiceExpressionSegments adapts tone style pitch and speed to emojis`() {
        val segments = AuroraVoiceProfiles.analyzeVoiceExpressionSegments(
            rawText = "We launched today! 🚀🎉 Haha that was wild 😂 Take a slow breath tonight... 🌙😢",
            voiceName = "Bella",
            userSpeed = 1.0f
        )

        assertTrue("Expected at least 3 segments, got ${segments.size}", segments.size >= 3)

        val excited = segments[0]
        assertEquals(AuroraKokoroVoiceEngine.Style.ENERGETIC, excited.kokoroStyle)
        assertFalse(excited.spokenText.contains("🚀"))
        assertFalse(excited.spokenText.contains("🎉"))

        val calm = segments.last()
        assertEquals(AuroraKokoroVoiceEngine.Style.CALM, calm.kokoroStyle)
        assertTrue("Calm/sad segment should pitch lower than excited segment", calm.pitchMultiplier < excited.pitchMultiplier)
        assertTrue("Calm/sad segment should speak slower than excited segment", calm.speedMultiplier < excited.speedMultiplier)
        assertTrue("Calm/sad segment should pause longer", calm.pauseAfterMs >= 200)
    }

    @Test
    fun `voice clone acoustic analyzer estimates fundamental pitch and preserves finite audio on shift`() {
        val sampleRate = 16_000
        val lowWave = FloatArray(sampleRate) { i ->
            (0.6 * sin(2.0 * PI * 110.0 * i / sampleRate)).toFloat()
        }
        val highWave = FloatArray(sampleRate) { i ->
            (0.6 * sin(2.0 * PI * 225.0 * i / sampleRate)).toFloat()
        }

        val lowSig = VoiceCloneEngine.analyzePcmSignature(lowWave, sampleRate)
        val highSig = VoiceCloneEngine.analyzePcmSignature(highWave, sampleRate)

        assertTrue("Low wave F0=${lowSig.estimatedPitchHz} should be near 110Hz", lowSig.estimatedPitchHz in 95f..125f)
        assertTrue("High wave F0=${highSig.estimatedPitchHz} should be near 225Hz", highSig.estimatedPitchHz in 205f..245f)
        assertNotEquals(lowSig.baseKokoroSpeakerId, highSig.baseKokoroSpeakerId)

        val shifted = VoiceCloneEngine.shiftPitchSamples(lowWave, 1.15f)
        assertTrue(shifted.isNotEmpty())
        assertTrue(shifted.all { it.isFinite() })
    }

    @Test
    fun `reply typography fonts and colors resolve cleanly for light and dark themes`() {
        assertEquals(6, ReplyFontOptions.size)
        assertEquals(6, ReplyColorOptions.size)

        val fallback = Color.White
        assertEquals(fallback, resolveReplyTextColor("default", isDark = true, fallback = fallback))
        assertNotEquals(
            resolveReplyTextColor("aurora_cyan", isDark = true, fallback = fallback),
            resolveReplyTextColor("aurora_cyan", isDark = false, fallback = fallback)
        )
    }
}
