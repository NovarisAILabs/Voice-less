package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import coil.compose.AsyncImage
import com.example.domain.model.SourceItem
import com.example.data.widgets.WikimediaPhotoHydrator
import com.example.data.widgets.extractHydratedGalleryItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.ui.theme.InstrumentSansFontFamily
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.RedHatMonoFontFamily

private sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletItem(val marker: String, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

/**
 * Streaming-safe ChatGPT-grade Jetpack Compose Markdown renderer.
 * Ensures zero raw markdown artifacts (###, **, *, __, ---) leak into chat or overlay UIs,
 * uses clean 1.48x line spacing, and renders fenced code blocks with copy actions.
 */
@Composable
fun MarkdownRichText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    fontFamily: FontFamily = InstrumentSansFontFamily,
    baseFontSizeSp: Float = 15.5f,
    isStreaming: Boolean = false
) {
    val ext = LocalAuroraColors.current
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = if (ext.isDark) Color(0xFF1F2437) else ext.surfaceHigh
    val bodySp = baseFontSizeSp.coerceIn(13f, 24f)
    val lineHeightSp = (bodySp * 1.48f)
    var inAppLink by remember { mutableStateOf<String?>(null) }
    val openLink: (String) -> Unit = { candidate ->
        val parsed = runCatching { android.net.Uri.parse(candidate) }.getOrNull()
        if (parsed?.scheme.equals("https", true) && !parsed?.host.isNullOrBlank()) {
            inAppLink = candidate
        } else if (parsed?.scheme.equals("http", true) && !parsed?.host.isNullOrBlank()) {
            inAppLink = candidate.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        }
    }

    val sanitized = remember(markdown, isStreaming) {
        sanitizeMarkdownForDisplay(markdown, isStreaming)
    }
    val blocks = remember(sanitized) { parseMarkdownBlocks(sanitized) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }

                is MarkdownBlock.Heading -> {
                    val annotated = remember(block.text, textColor, linkColor, codeBg) {
                        parseInlineMarkdown(block.text, textColor, linkColor, codeBg, openLink)
                    }
                    Text(
                        text = annotated,
                        style = when (block.level) {
                            1 -> MaterialTheme.typography.titleLarge.copy(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (bodySp + 4.5f).sp,
                                lineHeight = ((bodySp + 4.5f) * 1.32f).sp
                            )
                            else -> MaterialTheme.typography.titleMedium.copy(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (bodySp + 2f).sp,
                                lineHeight = ((bodySp + 2f) * 1.35f).sp
                            )
                        },
                        color = textColor
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    val annotated = remember(block.text, textColor, linkColor, codeBg) {
                        parseInlineMarkdown(block.text, textColor, linkColor, codeBg)
                    }
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = fontFamily,
                            fontSize = bodySp.sp,
                            lineHeight = lineHeightSp.sp
                        ),
                        color = textColor
                    )
                }

                is MarkdownBlock.BulletItem -> {
                    val annotated = remember(block.text, textColor, linkColor, codeBg) {
                        parseInlineMarkdown(block.text, textColor, linkColor, codeBg)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(start = 2.dp)
                    ) {
                        Text(
                            text = block.marker,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = fontFamily,
                                fontSize = bodySp.sp,
                                lineHeight = lineHeightSp.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = annotated,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = fontFamily,
                                fontSize = bodySp.sp,
                                lineHeight = lineHeightSp.sp
                            ),
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    MarkdownCodeCard(
                        language = block.language,
                        code = block.code,
                        isDark = ext.isDark
                    )
                }
            }
        }
    }
    inAppLink?.let { url ->
        AuroraInAppBrowserDialog(url = url, onDismiss = { inAppLink = null })
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AuroraInAppBrowserDialog(url: String, onDismiss: () -> Unit) {
    var webView by remember(url) { mutableStateOf<WebView?>(null) }
    androidx.compose.runtime.LaunchedEffect(url) {
        webView?.loadUrl(url)
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AURORA · In-app page", style = MaterialTheme.typography.titleSmall)
                    androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Close") }
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(560.dp),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.setSupportMultipleWindows(false)
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val target = request?.url ?: return true
                                    return when (target.scheme?.lowercase()) {
                                        "https" -> false
                                        "http" -> {
                                            view?.loadUrl(target.toString().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://"))
                                            true
                                        }
                                        else -> true
                                    }
                                }
                            }
                            webView = this
                            loadUrl(url)
                        }
                    },
                    update = { view ->
                        webView = view
                    },
                    onRelease = { view ->
                        if (webView === view) webView = null
                        runCatching { view.stopLoading(); view.loadUrl("about:blank"); view.removeAllViews(); view.destroy() }
                    }
                )
            }
        }
    }
}


/** Small, source-grounded image strip for research results. Photos are resolved from Wikimedia/Wikipedia. */
@Composable
fun ResearchImageGallery(sources: List<SourceItem>, modifier: Modifier = Modifier) {
    var photos by remember(sources) { mutableStateOf(emptyList<com.example.data.widgets.HydratedGalleryItem>()) }
    var loading by remember(sources) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(sources) {
        val queries = sources.asSequence()
            .map { it.title.trim().take(100) }
            .filter { it.length >= 8 }
            .distinct()
            .take(4)
            .toList()
        if (queries.isEmpty()) {
            photos = emptyList()
            return@LaunchedEffect
        }
        loading = true
        val fragment = queries.joinToString("\n") { query ->
            val safe = query.replace("&", "&amp;").replace("\"", "&quot;").replace("<", " ").replace(">", " ")
            """<img data-img-query="$safe" alt="$safe" />"""
        }
        val hydrated = withContext(Dispatchers.IO) {
            runCatching {
                val html = WikimediaPhotoHydrator().hydrateHtml(fragment).first
                extractHydratedGalleryItems(html)
            }.getOrDefault(emptyList())
        }
        photos = hydrated.distinctBy { it.url }.take(8)
        loading = false
    }
    if (photos.isNotEmpty() || loading) {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Research images", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                if (loading) androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.5.dp)
                Text("· Wikimedia / Wikipedia", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                photos.forEach { photo ->
                    Column(modifier = Modifier.width(156.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AsyncImage(
                            model = photo.url,
                            contentDescription = photo.caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(12.dp))
                        )
                        Text(photo.caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
                        Text(photo.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownCodeCard(
    language: String,
    code: String,
    isDark: Boolean
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(code) { mutableStateOf(false) }
    val bg = if (isDark) Color(0xFF0E1320) else Color(0xFF141926)
    val headerBg = if (isDark) Color(0xFF1A2236) else Color(0xFF1D2436)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" },
                    style = MonoTextStyle.copy(fontSize = 11.sp),
                    color = Color(0xFFCBD5E1)
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    }
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = if (copied) "Copied code" else "Copy code",
                        tint = if (copied) Color(0xFF34D399) else Color(0xFFCBD5E1),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = code,
                    style = MonoTextStyle.copy(fontSize = 13.sp, lineHeight = 19.sp),
                    color = Color(0xFFE2E8F0)
                )
            }
        }
    }
}

internal fun sanitizeMarkdownForDisplay(raw: String, isStreaming: Boolean): String {
    if (raw.isEmpty()) return ""
    var cleaned = raw.replace("\r\n", "\n")

    if (isStreaming) {
        // Prevent half-typed trailing tokens from flashing raw * or # during token-by-token streaming
        cleaned = cleaned.replace(Regex("""(\*+|_+|~~|`)+$"""), "")
        cleaned = cleaned.replace(Regex("""(^|\n)#{1,6}\s*$"""), "$1")
        val fenceCount = Regex("```").findAll(cleaned).count()
        if (fenceCount % 2 == 1) {
            cleaned += "\n```"
        }
    }
    return cleaned
}

private fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    val lines = markdown.lines()
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuf = StringBuilder()

    fun flushParagraph() {
        val text = paragraphBuf.toString().trim()
        if (text.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(text))
        }
        paragraphBuf.clear()
    }

    var idx = 0
    while (idx < lines.size) {
        val line = lines[idx]
        val trimmed = line.trim()

        // 1. Fenced Code Block
        if (trimmed.startsWith("```")) {
            flushParagraph()
            val lang = trimmed.removePrefix("```").trim()
            val codeBuf = StringBuilder()
            idx++
            while (idx < lines.size && !lines[idx].trim().startsWith("```")) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[idx])
                idx++
            }
            blocks.add(MarkdownBlock.CodeBlock(lang, codeBuf.toString()))
            idx++
            continue
        }

        // 2. Empty Line
        if (trimmed.isEmpty()) {
            flushParagraph()
            idx++
            continue
        }

        // 3. Horizontal Rules (---, ***, ___)
        if (trimmed.matches(Regex("""^([-*_])\1{2,}$"""))) {
            flushParagraph()
            blocks.add(MarkdownBlock.Divider)
            idx++
            continue
        }

        // 4. Headings (#, ##, ###, ####) -> strip raw hashes cleanly
        val headingMatch = Regex("""^(#{1,6})\s+(.+)$""").matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            val level = headingMatch.groupValues[1].length
            val headingText = headingMatch.groupValues[2].trim().trimEnd('#').trim()
            if (headingText.isNotEmpty()) {
                blocks.add(MarkdownBlock.Heading(level, headingText))
            }
            idx++
            continue
        }

        // 5. Blockquotes (> text) -> render smoothly as clean conversational text
        if (trimmed.startsWith("> ")) {
            val quoteText = trimmed.removePrefix("> ").trim()
            if (paragraphBuf.isNotEmpty()) paragraphBuf.append(' ')
            paragraphBuf.append(quoteText)
            idx++
            continue
        }

        // 6. Unordered Bullets (-, *, +, •)
        val bulletMatch = Regex("""^(?:[-*+•])\s+(.+)$""").matchEntire(trimmed)
        if (bulletMatch != null) {
            flushParagraph()
            blocks.add(MarkdownBlock.BulletItem("•", bulletMatch.groupValues[1].trim()))
            idx++
            continue
        }

        // 7. Numbered Lists (1. Item)
        val numberedMatch = Regex("""^(\d+\.)\s+(.+)$""").matchEntire(trimmed)
        if (numberedMatch != null) {
            flushParagraph()
            blocks.add(MarkdownBlock.BulletItem(numberedMatch.groupValues[1], numberedMatch.groupValues[2].trim()))
            idx++
            continue
        }

        // 8. Conversational Paragraph line
        if (paragraphBuf.isNotEmpty()) paragraphBuf.append(' ')
        paragraphBuf.append(trimmed)
        idx++
    }

    flushParagraph()
    return blocks
}

internal fun parseInlineMarkdown(
    text: String,
    baseColor: Color,
    linkColor: Color,
    codeBg: Color,
    onOpenLink: (String) -> Unit = {}
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            // Links: [label](url)
            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket != -1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen != -1) {
                        val label = text.substring(i + 1, closeBracket)
                        val url = text.substring(closeBracket + 2, closeParen).trim()
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            withLink(
                                LinkAnnotation.Url(
                                    url = url,
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = linkColor,
                                            fontWeight = FontWeight.Medium,
                                            textDecoration = TextDecoration.Underline
                                        )
                                    ),
                                    linkInteractionListener = LinkInteractionListener { onOpenLink(url) }
                                )
                            ) {
                                append(label)
                            }
                        } else {
                            withStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.Medium)) {
                                append(label)
                            }
                        }
                        i = closeParen + 1
                        continue
                    }
                }
                append(text[i])
                i++
            }

            // Bold + Italic: ***text*** or ___text___
            text.startsWith("***", i) || text.startsWith("___", i) -> {
                val delim = text.substring(i, i + 3)
                val end = text.indexOf(delim, i + 3)
                if (end != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, color = baseColor)) {
                        append(stripResidualInlineMarkers(text.substring(i + 3, end)))
                    }
                    i = end + 3
                } else {
                    // Never leak unmatched ***
                    i += 3
                }
            }

            // Bold: **text** or __text__
            text.startsWith("**", i) || text.startsWith("__", i) -> {
                val delim = text.substring(i, i + 2)
                val end = text.indexOf(delim, i + 2)
                if (end != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = baseColor)) {
                        append(stripResidualInlineMarkers(text.substring(i + 2, end)))
                    }
                    i = end + 2
                } else {
                    // Never leak unmatched ** or __
                    i += 2
                }
            }

            // Strikethrough: ~~text~~
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end != -1) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = baseColor.copy(alpha = 0.7f))) {
                        append(stripResidualInlineMarkers(text.substring(i + 2, end)))
                    }
                    i = end + 2
                } else {
                    i += 2
                }
            }

            // Inline Code: `code`
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = RedHatMonoFontFamily,
                            background = codeBg,
                            fontSize = 13.5.sp
                        )
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    i++
                }
            }

            // Italic: *text* (only when matching closing * exists without space edge issues)
            text[i] == '*' -> {
                val end = text.indexOf('*', i + 1)
                val canItalic = end > i + 1 && !text[i + 1].isWhitespace()
                if (canItalic) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = baseColor)) {
                        append(stripResidualInlineMarkers(text.substring(i + 1, end)))
                    }
                    i = end + 1
                } else {
                    // Skip stray * so raw asterisks never leak
                    i++
                }
            }

            // Italic: _text_ (avoid stripping snake_case identifiers!)
            text[i] == '_' && (i == 0 || text[i - 1].isWhitespace()) -> {
                val end = text.indexOf('_', i + 1)
                val canItalic = end > i + 1 && !text[i + 1].isWhitespace() &&
                    (end + 1 == text.length || !text[end + 1].isLetterOrDigit())
                if (canItalic) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = baseColor)) {
                        append(stripResidualInlineMarkers(text.substring(i + 1, end)))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            else -> {
                append(text[i])
                i++
            }
        }
    }
}

private fun stripResidualInlineMarkers(segment: String): String {
    return segment.replace("**", "").replace("__", "").replace("`", "")
}
