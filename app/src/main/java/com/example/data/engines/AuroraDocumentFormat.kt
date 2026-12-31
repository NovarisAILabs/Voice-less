package com.example.data.engines

internal enum class AuroraDocumentFormat {
    DOCX, XLSX, TEXT, PDF_OCR, UNSUPPORTED
}

/** File-type routing is kept separate so format support can be regression-tested without Android storage. */
internal object AuroraDocumentFormatDetector {
    fun detect(displayName: String, mimeType: String): AuroraDocumentFormat {
        val name = displayName.lowercase()
        val mime = mimeType.lowercase()
        return when {
            name.endsWith(".docx") || mime.contains("wordprocessingml") -> AuroraDocumentFormat.DOCX
            name.endsWith(".xlsx") || mime.contains("spreadsheetml") -> AuroraDocumentFormat.XLSX
            name.endsWith(".pdf") || mime == "application/pdf" -> AuroraDocumentFormat.PDF_OCR
            name.endsWith(".json") || mime.contains("application/json") ||
                name.endsWith(".xml") || mime.contains("application/xml") || mime.contains("text/xml") ||
                name.endsWith(".txt") || name.endsWith(".csv") || name.endsWith(".md") ||
                name.endsWith(".markdown") || name.endsWith(".html") || name.endsWith(".htm") ||
                mime.startsWith("text/") -> AuroraDocumentFormat.TEXT
            else -> AuroraDocumentFormat.UNSUPPORTED
        }
    }
}
