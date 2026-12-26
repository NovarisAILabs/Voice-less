package com.example.data.engines

/** Extracts ordinary HTTP(S) URLs from supported text-like documents without fetching them. */
internal object AuroraDocumentLinkExtractor {
    private val urlPattern = Regex("""https?://[^\s<>"'\])}]+""", RegexOption.IGNORE_CASE)
    private val hrefPattern = Regex("""href\s*=\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)

    fun extract(text: String): List<String> = buildList {
        (urlPattern.findAll(text).map { it.value } + hrefPattern.findAll(text).map { it.groupValues[1] })
            .map { it.trimEnd('.', ',', ';', ':') }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .forEach { if (it !in this) add(it) }
    }
}
