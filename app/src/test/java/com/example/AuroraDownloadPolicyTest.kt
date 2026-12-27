package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraDownloadPolicyTest {
    @Test
    fun allowsCommonFilesOnlyOverHttps() {
        assertTrue(AuroraDownloadPolicy.allows("https://example.com/notes.pdf", "notes.pdf"))
        assertTrue(AuroraDownloadPolicy.allows("https://example.com/photo.webp", "photo.webp"))
        assertFalse(AuroraDownloadPolicy.allows("http://example.com/notes.pdf", "notes.pdf"))
        assertFalse(AuroraDownloadPolicy.allows("file:///sdcard/notes.pdf", "notes.pdf"))
        assertFalse(AuroraDownloadPolicy.allows("https://example.com/app.apk", "app.apk"))
    }

    @Test
    fun rejectsUnsafeOrMalformedFileNames() {
        assertFalse(AuroraDownloadPolicy.allows("https://example.com/notes.pdf", "../notes.pdf"))
        assertFalse(AuroraDownloadPolicy.allows("https://example.com/notes.pdf", "notes.pdf\\n"))
        assertFalse(AuroraDownloadPolicy.allows("https://example.com/notes", "notes"))
    }
}
