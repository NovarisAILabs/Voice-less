package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.RedHatMonoFontFamily

private sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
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
    isStreaming: Boolean = false
) {
    val ext = LocalAuroraColors.current
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = if (ext.isDark) Color(0xFF1F2437) else ext.surfaceHigh

    val sanitized = remember(markdown, isStreaming) {
        sanitizeMarkdownForDisplay(markdown, isStreaming)
    }
    val blocks = remember(sanitized) { parseMarkdownBlocks(sanitized) }

    SelectionContainer {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        parseInlineMarkdown(block.text, textColor, linkColor, codeBg)
                    }
                    Text(
                        text = annotated,
                        style = when (block.level) {
                            1 -> MaterialTheme.typography.headlineSmall.copy(fontSize = 25.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold)
                            2 -> MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
                            3 -> MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                            4 -> MaterialTheme.typography.titleSmall.copy(fontSize = 16.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
                            else -> MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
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
                            fontSize = 16.sp,
                            lineHeight = 25.sp
                        ),
                        color = textColor
                    )
                }

                is MarkdownBlock.Quote -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        shape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .padding(vertical = 2.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp))
                            )
                            Text(
                                text = parseInlineMarkdown(block.text, textColor.copy(alpha = 0.88f), linkColor, codeBg),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 23.sp),
                                color = textColor.copy(alpha = 0.88f),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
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
                                fontSize = 15.5.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = annotated,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.5.sp,
                                lineHeight = 23.sp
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
            flushParagraph()
            blocks.add(MarkdownBlock.Quote(quoteText))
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
    codeBg: Color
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
                                    )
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
