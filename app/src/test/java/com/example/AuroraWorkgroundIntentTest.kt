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
    fun separatesDirectWebsiteExecutionFromIndependentResearch() {
        assertFalse(AuroraWorkgroundIntent.requiresIndependentResearch(
            "Open https://example.com and fill the registration form"
        ))
        assertTrue(AuroraWorkgroundIntent.requiresIndependentResearch(
            "Research and compare free hosting platforms"
        ))
        assertTrue(AuroraWorkgroundIntent.requiresIndependentResearch(
            "Find images of Saturn"
        ))
        assertTrue(AuroraWorkgroundIntent.requiresIndependentResearch(
            "Research this website and find alternatives"
        ))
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
