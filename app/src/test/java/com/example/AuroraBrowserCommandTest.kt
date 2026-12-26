package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class AuroraBrowserCommandTest {
    @Test
    fun parsesReadPageCommands() {
        assertEquals(AuroraBrowserCommand.ReadPage, AuroraBrowserCommandParser.parse("read page"))
        assertEquals(AuroraBrowserCommand.ReadPage, AuroraBrowserCommandParser.parse("Summarize page"))
    }

    @Test
    fun parsesClickAndFillWithoutExecutingThem() {
        assertEquals(AuroraBrowserCommand.Click("Continue"), AuroraBrowserCommandParser.parse("click Continue"))
        assertEquals(AuroraBrowserCommand.Fill("Email", "person@example.com"), AuroraBrowserCommandParser.parse("fill Email with person@example.com"))
    }

    @Test
    fun blocksAgeGateAndRestrictedServiceTargets() {
        assertTrue(isRestrictedBrowserTarget("Verify age"))
        assertTrue(isRestrictedBrowserTarget("I am 18"))
        assertTrue(isRestrictedBrowserTarget("Age"))
        assertTrue(isRestrictedBrowserTarget("DOB"))
        assertTrue(isRestrictedBrowserTarget("Casino"))
        assertFalse(isRestrictedBrowserTarget("Continue to article"))
    }

    @Test
    fun rejectsUnknownOrIncompleteCommands() {
        assertNull(AuroraBrowserCommandParser.parse("submit the form"))
        assertNull(AuroraBrowserCommandParser.parse("click"))
        assertNull(AuroraBrowserCommandParser.parse("fill password with "))
    }
}
