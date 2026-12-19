package com.example

import com.example.assistant.VoiceProsodyPolicy
import org.junit.Assert.assertEquals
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
    fun textWithoutEmojiIsPreserved() {
        assertEquals("Hello there! How are you?", VoiceProsodyPolicy.toSpeechText("Hello there! How are you?"))
    }
}
