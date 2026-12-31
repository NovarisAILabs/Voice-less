package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraDownloadPolicyTest {
    @Test
    fun allowsCommonFilesOnlyOverPublicHttps() {
        assertTrue(AuroraDownloadPolicy.allows("https://example.com/notes.pdf", "notes.pdf"))
        assertTrue(AuroraDownloadPolicy.allows("https://cdn.example.com/photo.webp", "photo.webp"))
        assertFalse(AuroraDownloadPolicy.allows("http://example.com/notes.pdf", "notes.pdf"))
        assertFalse(AuroraDownloadPolicy.allows("file:///sdcard/notes.pdf", "notes.pdf"))
        assertFalse(AuroraDownloadPolicy.allows("https://example.com/app.apk", "app.apk"))
    }

    @Test
    fun rejectsPrivateHostsAndCredentialBearingUrls() {
        assertFalse(AuroraDownloadPolicy.allows("https://localhost/notes.pdf", "notes.pdf"))
        assertFalse(AuroraDownloadPolicy.allows("https://127.0.0.1/notes.pdf", "notes.pdf"))
        assertFalse(AuroraDownloadPolicy.allows("https://192.168.1.2/notes.pdf", "notes.pdf"))
        assertFalse(AuroraDownloadPolicy.allows("https://user:pass@example.com/notes.pdf", "notes.pdf"))
    }

    @Test
    fun rejectsUnsafeOrMalformedFileNames() {
        assertFalse(AuroraDownloadPolicy.allows("https://example.com/notes.pdf", "../notes.pdf"))
        assertFalse(AuroraDownloadPolicy.allows("https://example.com/notes.pdf", "notes.pdf\\n"))
        assertFalse(AuroraDownloadPolicy.allows("https://example.com/notes", "notes"))
    }
}
