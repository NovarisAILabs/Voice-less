package com.example

import com.example.assistant.VoiceProsodyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceProsodyPolicyTest {
    @Test
    fun laughterEmojiBecomeNaturalSpokenInterjections() {
        assertEquals("That was funny. Ha ha! I agree.", VoiceProsodyPolicy.toSpeechText("That was funny 😂 I agree."))
        assertEquals("Ha ha ha! Nice one.", VoiceProsodyPolicy.toSpeechText("🤣 Nice one."))
    }

    @Test
    fun thinkingAndSurpriseEmojiAddShortSpeechCues() {
        assertEquals("Hmm... let me think. Oh! I see.", VoiceProsodyPolicy.toSpeechText("🤔 let me think. 😮 I see."))
    }

    @Test
    fun visualOnlyEmojiDoNotGetReadAloud() {
        assertEquals("I appreciate that.", VoiceProsodyPolicy.toSpeechText("I appreciate that ❤️"))
    }

    @Test
    fun moodPlansAdjustPaceWithoutChangingDisplayText() {
        val laugh = VoiceProsodyPolicy.createPlan("That is funny 😂", 1f)
        assertEquals(VoiceProsodyPolicy.Mood.LAUGHING, laugh.mood)
        assertEquals("That is funny Ha ha!", laugh.text)
        assertTrue(laugh.speedMultiplier > 1f)

        val thoughtful = VoiceProsodyPolicy.createPlan("🤔 Let me consider this.", 1f)
        assertEquals(VoiceProsodyPolicy.Mood.CURIOUS, thoughtful.mood)
        assertTrue(thoughtful.speedMultiplier < 1f)
    }

    @Test
    fun emotionalPacingStaysWithinSafeSpeechRateBounds() {
        assertTrue(VoiceProsodyPolicy.createPlan("😂", 2f).speedMultiplier <= 2f)
        assertTrue(VoiceProsodyPolicy.createPlan("🤔", 0.1f).speedMultiplier >= 0.6f)
    }

    @Test
    fun textWithoutEmojiIsPreserved() {
        assertEquals("Hello there! How are you?", VoiceProsodyPolicy.toSpeechText("Hello there! How are you?"))
    }
}
