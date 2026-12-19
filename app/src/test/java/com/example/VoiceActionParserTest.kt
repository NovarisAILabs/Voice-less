package com.example

import com.example.assistant.PhoneActionType
import com.example.assistant.VoiceActionParser
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceActionParserTest {
    @Test
    fun callCommandUsesConfirmedDirectCallFlow() {
        val action = VoiceActionParser.parseNaturalLanguage("call +2348012345678")
        assertEquals(PhoneActionType.DIAL_NUMBER, action?.type)
        assertEquals("+2348012345678", action?.stringParam)
    }

    @Test
    fun dialCommandKeepsSystemDialerFlow() {
        val action = VoiceActionParser.parseNaturalLanguage("dial 08012345678")
        assertEquals(PhoneActionType.DIAL_NUMBER, action?.type)
        assertEquals("08012345678", action?.stringParam)
    }

    @Test
    fun structuredDirectCallTokenUsesConfirmedFlow() {
        val action = VoiceActionParser.parseStructuredCommand("place_call", "08012345678")
        assertEquals(PhoneActionType.PLACE_CALL, action?.type)
    }
}
