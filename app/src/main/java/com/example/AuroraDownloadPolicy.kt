package com.example

import java.net.URI

/** Keeps website downloads limited to public HTTPS hosts and common, reviewable files. */
internal object AuroraDownloadPolicy {
    private val allowedExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "csv", "txt", "png", "jpg", "jpeg", "webp", "mp4"
    )

    fun allows(url: String, fileName: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isBlank() || uri.rawUserInfo != null) return false
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return false
        if (host == "0.0.0.0" || host == "::1" || host.startsWith("127.") ||
            host.startsWith("10.") || host.startsWith("192.168.") ||
            host.startsWith("169.254.") || host.matches(Regex("""172\.(1[6-9]|2[0-9]|3[01])\..*"""))
        ) return false
        if (!fileName.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,119}"))) return false
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return extension in allowedExtensions
    }
}
