package com.example

import java.net.URI

/** Keeps automatic website downloads limited to common, reviewable documents and media. */
internal object AuroraDownloadPolicy {
    private val allowedExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "csv", "txt", "png", "jpg", "jpeg", "webp", "mp4"
    )

    fun allows(url: String, fileName: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) return false
        if (!fileName.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,119}"))) return false
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return extension in allowedExtensions
    }
}
