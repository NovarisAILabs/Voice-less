package com.example

import com.example.data.engines.AuroraDocumentLinkExtractor
import org.junit.Assert.assertEquals
import org.junit.Test

class AuroraDocumentLinkExtractorTest {
    @Test
    fun extractsAndDeduplicatesHttpLinksFromTextMarkdownAndHtml() {
        val text = """
            Read https://example.com/docs.
            [Project](https://example.com/project)
            <a href="https://example.com/docs">Docs</a>
        """.trimIndent()
        assertEquals(
            listOf("https://example.com/docs", "https://example.com/project"),
            AuroraDocumentLinkExtractor.extract(text)
        )
    }

    @Test
    fun ignoresNonWebSchemesAndMalformedFragments() {
        assertEquals(
            listOf("https://example.org/path#section"),
            AuroraDocumentLinkExtractor.extract("file:///tmp/a https://example.org/path#section mailto:user@example.org")
        )
    }
}
