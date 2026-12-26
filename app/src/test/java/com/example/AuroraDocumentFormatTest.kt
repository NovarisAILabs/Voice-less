package com.example

import com.example.data.engines.AuroraDocumentFormat
import com.example.data.engines.AuroraDocumentFormatDetector
import org.junit.Assert.assertEquals
import org.junit.Test

class AuroraDocumentFormatTest {
    @Test
    fun detectsWordAndSpreadsheetDocumentsByExtensionOrMime() {
        assertEquals(AuroraDocumentFormat.DOCX, AuroraDocumentFormatDetector.detect("notes.docx", ""))
        assertEquals(AuroraDocumentFormat.DOCX, AuroraDocumentFormatDetector.detect("notes", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
        assertEquals(AuroraDocumentFormat.XLSX, AuroraDocumentFormatDetector.detect("data.xlsx", ""))
        assertEquals(AuroraDocumentFormat.XLSX, AuroraDocumentFormatDetector.detect("data", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
    }

    @Test
    fun detectsTextJsonXmlMarkdownHtmlAndCsv() {
        listOf("notes.txt", "data.csv", "readme.md", "readme.markdown", "page.html", "page.htm", "data.json", "data.xml")
            .forEach { assertEquals(it, AuroraDocumentFormat.TEXT, AuroraDocumentFormatDetector.detect(it, "")) }
        assertEquals(AuroraDocumentFormat.TEXT, AuroraDocumentFormatDetector.detect("unknown", "application/json"))
        assertEquals(AuroraDocumentFormat.TEXT, AuroraDocumentFormatDetector.detect("unknown", "text/xml"))
    }

    @Test
    fun routesPdfToOcrAndRejectsUnknownBinaryFormats() {
        assertEquals(AuroraDocumentFormat.PDF_OCR, AuroraDocumentFormatDetector.detect("scan.pdf", ""))
        assertEquals(AuroraDocumentFormat.PDF_OCR, AuroraDocumentFormatDetector.detect("document", "application/pdf"))
        assertEquals(AuroraDocumentFormat.UNSUPPORTED, AuroraDocumentFormatDetector.detect("archive.zip", "application/zip"))
    }
}
