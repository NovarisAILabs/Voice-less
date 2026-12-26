package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraWorkgroundIntentTest {
    @Test
    fun detectsExplicitWebTasksButNotOrdinaryQuestions() {
        assertTrue(AuroraWorkgroundIntent.matches("Please open https://example.com"))
        assertTrue(AuroraWorkgroundIntent.matches("Fill the form on this website"))
        assertTrue(AuroraWorkgroundIntent.matches("Search the web for open source browser agents"))
        assertTrue(AuroraWorkgroundIntent.matches("Go to example.com and fill the form"))
        assertTrue(AuroraWorkgroundIntent.matches("Find me images of Saturn"))
        assertFalse(AuroraWorkgroundIntent.matches("Explain photosynthesis in simple terms"))
    }

    @Test
    fun resolvesExplicitLinksAndVisualSearches() {
        assertEquals("https://example.com/signup", AuroraWorkgroundIntent.startUrl("Open https://example.com/signup"))
        assertEquals("https://example.com", AuroraWorkgroundIntent.startUrl("Visit http://example.com"))
        assertEquals("https://example.com/signup", AuroraWorkgroundIntent.startUrl("Go to example.com/signup"))
        assertTrue(AuroraWorkgroundIntent.startUrl("Find images of Saturn").contains("tbm=isch"))
        assertTrue(AuroraWorkgroundIntent.startUrl("Find videos about robotics").contains("tbm=vid"))
    }
}
