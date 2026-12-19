package com.example.data.widgets

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "AuroraWidgetHydrator"

data class ExtractedWidgetResult(
    val displayMarkdown: String,
    val isWidgetStreaming: Boolean,
    val widgetTitle: String = "Visual Breakdown",
    val widgetHtml: String? = null
)

private val OPEN_WIDGET_REGEX = Regex("""<aurora-widget\b([^>]*)>""", RegexOption.IGNORE_CASE)
private val CLOSE_WIDGET_REGEX = Regex("""</aurora-widget\s*>""", RegexOption.IGNORE_CASE)
private val TITLE_ATTR_REGEX = Regex("""title\s*=\s*["']([^"']{1,80})["']""", RegexOption.IGNORE_CASE)
private val FULL_WIDGET_REGEX = Regex(
    """<aurora-widget\b([^>]*)>([\s\S]*?)</aurora-widget\s*>""",
    RegexOption.IGNORE_CASE
)
private val IMG_QUERY_TAG_REGEX = Regex(
    """<img\b([^>]*?)\bdata-img-query\s*=\s*["']([^"']+)["']([^>]*?)>""",
    RegexOption.IGNORE_CASE
)
private val EXISTING_SRC_REGEX = Regex("""\bsrc\s*=\s*["'][^"']*["']""", RegexOption.IGNORE_CASE)
private val ALT_ATTR_REGEX = Regex("""\balt\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
private val DANGEROUS_TAG_REGEX = Regex(
    """<\s*(iframe|frame|object|embed|form|base|meta|link|applet)\b[^>]*>[\s\S]*?</\s*\1\s*>|<\s*(iframe|frame|object|embed|form|base|meta|link|applet)\b[^>]*?/?>""",
    RegexOption.IGNORE_CASE
)
private val UNSAFE_URL_ATTR_REGEX = Regex(
    """\b(href|src|action|xlink:href)\s*=\s*["']\s*(javascript:|data:(?!image/)|vbscript:|file:|content:)[^"']*["']""",
    RegexOption.IGNORE_CASE
)

fun extractAuroraWidget(rawText: String): ExtractedWidgetResult {
    val openMatch = OPEN_WIDGET_REGEX.find(rawText)
        ?: return ExtractedWidgetResult(
            displayMarkdown = rawText,
            isWidgetStreaming = false
        )

    val before = rawText.substring(0, openMatch.range.first).trimEnd()
    val attrs = openMatch.groupValues.getOrNull(1).orEmpty()
    val title = TITLE_ATTR_REGEX.find(attrs)?.groupValues?.getOrNull(1)?.trim()
        ?.takeIf { it.isNotBlank() }
        ?: "Visual Guide"

    val afterOpen = rawText.substring(openMatch.range.last + 1)
    val closeMatch = CLOSE_WIDGET_REGEX.find(afterOpen)
    if (closeMatch == null) {
        return ExtractedWidgetResult(
            displayMarkdown = before,
            isWidgetStreaming = true,
            widgetTitle = title,
            widgetHtml = null
        )
    }

    val rawInner = afterOpen.substring(0, closeMatch.range.first).trim()
    val afterClose = afterOpen.substring(closeMatch.range.last + 1).trimStart()
    val combinedMarkdown = when {
        before.isNotBlank() && afterClose.isNotBlank() -> "$before\n\n$afterClose"
        before.isNotBlank() -> before
        else -> afterClose
    }

    return ExtractedWidgetResult(
        displayMarkdown = combinedMarkdown,
        isWidgetStreaming = false,
        widgetTitle = title,
        widgetHtml = rawInner.takeIf { it.isNotBlank() }
    )
}

fun stripAuroraWidgets(text: String): String {
    val stripped = FULL_WIDGET_REGEX.replace(text, "").trim()
    val openMatch = OPEN_WIDGET_REGEX.find(stripped)
    return if (openMatch != null) {
        stripped.substring(0, openMatch.range.first).trim()
    } else {
        stripped
    }
}

/**
 * Resolves `<img data-img-query="..."/>` tags using ultra-specific Wikimedia Commons subject queries.
 */
class WikimediaPhotoHydrator(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()
) {
    private val cache = ConcurrentHashMap<String, String>()

    suspend fun hydrateHtml(rawHtml: String): Pair<String, Int> = withContext(Dispatchers.IO) {
        val sanitized = sanitizeWidgetFragment(rawHtml)
        val matches = IMG_QUERY_TAG_REGEX.findAll(sanitized).toList()
        if (matches.isEmpty()) return@withContext sanitized to 0

        val uniqueQueries = matches
            .map { it.groupValues[2].trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)

        val resolvedMap = coroutineScope {
            uniqueQueries.map { query ->
                async {
                    val url = withTimeoutOrNull(6_500L) { resolvePhotoUrl(query) }
                    query to url
                }
            }.awaitAll().toMap()
        }

        var hydratedCount = 0
        val out = StringBuilder(sanitized.length + 512)
        var cursor = 0
        for (match in matches) {
            out.append(sanitized, cursor, match.range.first)
            val beforeAttrs = match.groupValues[1]
            val query = match.groupValues[2].trim()
            val afterAttrs = match.groupValues[3]
            val combinedAttrs = "$beforeAttrs $afterAttrs"
                .let { EXISTING_SRC_REGEX.replace(it, "") }
                .trim()
            val altText = ALT_ATTR_REGEX.find(combinedAttrs)?.groupValues?.getOrNull(1)
                ?.takeIf { it.isNotBlank() }
                ?: query

            val resolvedUrl = resolvedMap[query]
            val fallbackDataUri = buildSvgGradientFallbackDataUri(altText)
            val finalSrc = if (resolvedUrl != null && isSafeHttpsImageUrl(resolvedUrl)) {
                hydratedCount++
                escapeHtmlAttr(resolvedUrl)
            } else {
                fallbackDataUri
            }
            val cleanTrailing = combinedAttrs.removeSuffix("/").trim()
            out.append("<img ")
            if (cleanTrailing.isNotEmpty()) {
                out.append(cleanTrailing).append(' ')
            }
            out.append("src=\"").append(finalSrc).append("\" ")
            out.append("loading=\"lazy\" referrerpolicy=\"no-referrer\" ")
            out.append("onclick=\"openLightbox(this.src, this.getAttribute('alt') || '')\" ")
            out.append("onerror=\"this.onerror=null;var tile=this.closest(\'[data-photo-tile],figure,.chatgpt-stack-badge-wrap\');if(tile){tile.remove();}else{this.remove();}\" ")
            out.append("/>")
            cursor = match.range.last + 1
        }
        out.append(sanitized, cursor, sanitized.length)
        out.toString() to hydratedCount
    }

    private fun resolvePhotoUrl(query: String): String? {
        val cacheKey = query.lowercase(Locale.US).trim()
        cache[cacheKey]?.let { cached ->
            return cached.takeIf { it.isNotEmpty() }
        }

        val commonsUrl = fetchFromWikimediaCommons(query)
            ?: fetchFromWikipediaPageImages(query)
        cache[cacheKey] = commonsUrl.orEmpty()
        return commonsUrl
    }

    private fun fetchFromWikimediaCommons(query: String): String? {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val endpoint = "https://en.wikipedia.org/w/api.php" +
                "?action=query&generator=search&gsrsearch=$encoded" +
                "&gsrnamespace=6&gsrlimit=6&prop=imageinfo&iiprop=url|mime&iiurlwidth=900&format=json&origin=*"
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", "AuroraAndroidAssistant/2.0 (ChatGPT-style visual layout)")
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching null
                val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages")
                    ?: return@runCatching null
                val keys = pages.keys()
                while (keys.hasNext()) {
                    val page = pages.optJSONObject(keys.next()) ?: continue
                    val title = page.optString("title").lowercase(Locale.US)
                    if (title.contains("icon") || title.contains("logo") || title.contains("flag_of")) {
                        continue
                    }
                    val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                    val mime = info.optString("mime").lowercase(Locale.US)
                    if (mime != "image/jpeg" && mime != "image/png" && mime != "image/webp") {
                        continue
                    }
                    val url = info.optString("thumburl").ifBlank { info.optString("url") }
                    if (isSafeHttpsImageUrl(url)) return@runCatching url
                }
                null
            }
        }.onFailure {
            Log.d(TAG, "Wikimedia Commons lookup failed for '$query': ${it.message}")
        }.getOrNull()
    }

    private fun fetchFromWikipediaPageImages(query: String): String? {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val endpoint = "https://en.wikipedia.org/w/api.php" +
                "?action=query&generator=search&gsrsearch=$encoded" +
                "&gsrlimit=5&prop=pageimages&piprop=thumbnail|original&pithumbsize=900&format=json&origin=*"
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", "AuroraAndroidAssistant/2.0 (ChatGPT-style visual layout)")
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching null
                val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages")
                    ?: return@runCatching null
                val keys = pages.keys()
                while (keys.hasNext()) {
                    val page = pages.optJSONObject(keys.next()) ?: continue
                    val thumb = page.optJSONObject("thumbnail")?.optString("source").orEmpty()
                    val orig = page.optJSONObject("original")?.optString("source").orEmpty()
                    val url = thumb.ifBlank { orig }
                    if (isSafeHttpsImageUrl(url) && !url.endsWith(".svg", ignoreCase = true)) {
                        return@runCatching url
                    }
                }
                null
            }
        }.onFailure {
            Log.d(TAG, "Wikipedia pageimage lookup failed for '$query': ${it.message}")
        }.getOrNull()
    }
}

private fun sanitizeWidgetFragment(rawHtml: String): String {
    return rawHtml
        .replace(DANGEROUS_TAG_REGEX, "")
        .replace(UNSAFE_URL_ATTR_REGEX, "$1=\"#\"")
        .replace(Regex("""\bwindow\.open\s*\(""", RegexOption.IGNORE_CASE), "void(")
        .replace(Regex("""\btop\.location\b|\bparent\.location\b""", RegexOption.IGNORE_CASE), "void")
        .trim()
}

private fun isSafeHttpsImageUrl(url: String): Boolean {
    return url.startsWith("https://", ignoreCase = true) &&
        !url.contains(" ") &&
        !url.contains("\"") &&
        !url.contains("'") &&
        !url.contains("<") &&
        !url.contains(">")
}

private fun escapeHtmlAttr(value: String): String {
    return value
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}

private fun buildSvgGradientFallbackDataUri(label: String): String {
    val cleanLabel = label.trim().take(34)
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "")
        .replace("'", "")
    val svg = """<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 640 360'>""" +
        """<defs><linearGradient id='g' x1='0' y1='0' x2='1' y2='1'>""" +
        """<stop offset='0%' stop-color='#1e293b'/><stop offset='55%' stop-color='#312e81'/>""" +
        """<stop offset='100%' stop-color='#0e7490'/></linearGradient></defs>""" +
        """<rect width='640' height='360' rx='18' fill='url(#g)'/>""" +
        """<circle cx='520' cy='90' r='70' fill='#38bdf8' fill-opacity='0.18'/>""" +
        """<circle cx='120' cy='280' r='90' fill='#a78bfa' fill-opacity='0.16'/>""" +
        """<text x='50%' y='52%' dominant-baseline='middle' text-anchor='middle' """ +
        """fill='#f8fafc' font-family='system-ui,sans-serif' font-size='26' font-weight='600'>$cleanLabel</text>""" +
        """</svg>"""
    return "data:image/svg+xml;charset=UTF-8," + URLEncoder.encode(svg, "UTF-8").replace("+", "%20")
}

/**
 * Wraps hydrated widget HTML in a mobile-first CSP-hardened document featuring:
 * - ChatGPT-style 2-column left-hero + 2-stacked-right photo collage (no wrapper box)
 * - Structured editorial facts & Location lines
 * - Dark mode mini-map card streaming Google Maps & Nominatim navigation
 * - Full-screen lightbox gallery
 */
fun buildSandboxedWidgetDocument(hydratedFragment: String, isDark: Boolean): String {
    val safeFragment = sanitizeWidgetFragment(hydratedFragment)
    val bg = if (isDark) "#111625" else "#FFFFFF"
    val textMain = if (isDark) "#F1F5F9" else "#0F172A"
    val textMuted = if (isDark) "#94A3B8" else "#475569"
    val borderCol = if (isDark) "rgba(148,163,184,0.22)" else "rgba(15,23,42,0.12)"
    val accent = if (isDark) "#38BDF8" else "#2563EB"

    return """
<!DOCTYPE html>
<html lang="en" class="${if (isDark) "dark" else ""}">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src https: data:; style-src 'unsafe-inline' https:; script-src 'unsafe-inline' https://cdn.tailwindcss.com https://unpkg.com; connect-src https:; font-src https: data:;" />
<script src="https://cdn.tailwindcss.com"></script>
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<script>
  try {
    if (window.tailwind) {
      tailwind.config = { darkMode: 'class' };
    }
  } catch (e) {}
</script>
<style>
  :root {
    --aurora-bg: $bg;
    --aurora-text: $textMain;
    --aurora-muted: $textMuted;
    --aurora-border: $borderCol;
    --aurora-accent: $accent;
  }
  * { box-sizing: border-box; }
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    max-width: 100%;
    overflow-x: hidden;
    background: transparent;
    color: var(--aurora-text);
    font-family: system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    font-size: 14.5px;
    line-height: 1.5;
    -webkit-font-smoothing: antialiased;
  }
  #aurora-root {
    padding: 2px 0;
    width: 100%;
    max-width: 100%;
  }
  /* Response typography tokens: calm, adaptive and content-led rather than one fixed card style. */
  #aurora-root {
    --aurora-font-body: clamp(15px, 3.8vw, 16px);
    --aurora-font-small: 0.86em;
    --aurora-font-h1: clamp(25px, 6vw, 30px);
    --aurora-font-h2: clamp(21px, 5vw, 24px);
    --aurora-font-h3: clamp(18px, 4.4vw, 20px);
    font-family: Inter, ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
    font-size: var(--aurora-font-body);
    line-height: 1.62;
    letter-spacing: -0.012em;
    color: var(--aurora-text);
    overflow-wrap: anywhere;
  }
  #aurora-root h1, #aurora-root h2, #aurora-root h3,
  #aurora-root h4, #aurora-root h5, #aurora-root h6 {
    color: var(--aurora-text);
    line-height: 1.24;
    letter-spacing: -0.028em;
    font-weight: 680;
    margin: 1.25em 0 0.48em;
  }
  #aurora-root h1 { font-size: var(--aurora-font-h1); }
  #aurora-root h2 { font-size: var(--aurora-font-h2); }
  #aurora-root h3 { font-size: var(--aurora-font-h3); }
  #aurora-root h4 { font-size: 1.08em; }
  #aurora-root h5, #aurora-root h6 { font-size: 0.98em; }
  #aurora-root p { margin: 0 0 0.9em; }
  #aurora-root p:last-child { margin-bottom: 0; }
  #aurora-root strong, #aurora-root b { font-weight: 680; color: var(--aurora-text); }
  #aurora-root em, #aurora-root i { font-style: italic; }
  #aurora-root a { color: var(--aurora-accent); text-decoration: underline; text-decoration-thickness: 1px; text-underline-offset: 3px; }
  #aurora-root ul, #aurora-root ol { padding-left: 1.45em; margin: 0.45em 0 1em; }
  #aurora-root li { padding-left: 0.18em; margin: 0.32em 0; }
  #aurora-root li::marker { color: var(--aurora-accent); }
  #aurora-root blockquote {
    margin: 0.8em 0;
    padding: 0.65em 0.9em;
    color: var(--aurora-muted);
    background: ${if (isDark) "rgba(148,163,184,.09)" else "rgba(15,23,42,.045)"};
    border-left: 3px solid var(--aurora-accent);
    border-radius: 0 12px 12px 0;
  }
  #aurora-root pre, #aurora-root code {
    font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
    font-size: 0.9em;
  }
  #aurora-root pre {
    max-width: 100%;
    overflow-x: auto;
    padding: 14px;
    border: 1px solid var(--aurora-border);
    border-radius: 14px;
    background: ${if (isDark) "#0E1320" else "#F3F5F8"};
    line-height: 1.55;
  }
  #aurora-root :not(pre) > code {
    padding: 0.12em 0.38em;
    border-radius: 6px;
    background: ${if (isDark) "rgba(148,163,184,.16)" else "rgba(15,23,42,.07)"};
  }
  #aurora-root table { width: 100%; border-collapse: separate; border-spacing: 0; margin: 0.8em 0; font-size: 0.92em; }
  #aurora-root th, #aurora-root td { padding: 9px 11px; border-bottom: 1px solid var(--aurora-border); text-align: left; vertical-align: top; }
  #aurora-root th { color: var(--aurora-text); font-weight: 680; background: ${if (isDark) "rgba(148,163,184,.10)" else "rgba(15,23,42,.045)"}; }
  #aurora-root hr { border: 0; border-top: 1px solid var(--aurora-border); margin: 1.2em 0; }
  #aurora-root button, #aurora-root [role="button"] { -webkit-tap-highlight-color: transparent; }
  #aurora-root button:focus-visible, #aurora-root a:focus-visible, #aurora-root [role="button"]:focus-visible {
    outline: 2px solid var(--aurora-accent); outline-offset: 3px;
  }
  @media (prefers-reduced-motion: reduce) {
    #aurora-root *, #aurora-lightbox { transition-duration: 0.01ms !important; animation-duration: 0.01ms !important; }
  }
  img {
    max-width: 100%;
    display: block;
    object-fit: cover;
    cursor: pointer;
    transition: transform 0.2s ease, filter 0.2s ease;
  }
  img:active {
    transform: scale(0.99);
  }
  /* ChatGPT-style clean inline 3-photo collage layout */
  .chatgpt-photo-grid {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 6px;
    border-radius: 16px;
    overflow: hidden;
    margin-bottom: 14px;
    background: rgba(0,0,0,0.04);
  }
  .chatgpt-hero-img {
    grid-row: span 2;
    height: 236px;
    width: 100%;
    object-fit: cover;
  }
  .chatgpt-stack-img {
    height: 115px;
    width: 100%;
    object-fit: cover;
  }
  .chatgpt-stack-badge-wrap {
    position: relative;
    height: 115px;
    width: 100%;
  }
  .chatgpt-stack-badge-wrap img {
    height: 115px;
    width: 100%;
    object-fit: cover;
  }
  .chatgpt-more-badge {
    position: absolute;
    right: 8px;
    bottom: 8px;
    background: rgba(3, 7, 18, 0.72);
    backdrop-filter: blur(8px);
    color: #FFFFFF;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 7px 11px;
    font-size: 13px;
    font-weight: 650;
    border: 1px solid rgba(255,255,255,.18);
    border-radius: 999px;
    cursor: pointer;
  }
  /* Dark mode minimap card */
  .aurora-minimap-card {
    border-radius: 16px;
    overflow: hidden;
    border: 1px solid var(--aurora-border);
    background: ${if (isDark) "#182036" else "#FFFFFF"};
    margin-top: 14px;
    margin-bottom: 8px;
    box-shadow: 0 4px 12px rgba(0,0,0,0.08);
  }
  #aurora-map-container {
    height: 170px;
    width: 100%;
    background: #0f172a;
    z-index: 1;
  }
  .aurora-minimap-card.expanded { position:fixed; inset:0; z-index:10000; margin:0; border-radius:0; background:#0b1220; }
  .aurora-map-summary { position:absolute; z-index:10001; left:12px; right:12px; bottom:12px; padding:12px 14px; border-radius:14px; color:#f8fafc; background:rgba(15,23,42,.9); backdrop-filter:blur(12px); box-shadow:0 8px 28px rgba(0,0,0,.28); }
  .aurora-map-expand { position:absolute; z-index:10002; top:10px; right:10px; border:0; border-radius:999px; padding:8px 12px; color:#fff; background:rgba(15,23,42,.88); font-weight:700; cursor:pointer; }
  .aurora-gallery-extra { display:none !important; }
  .aurora-minimap-card.expanded #aurora-map-container { height:100dvh; min-height:100vh; }
  .aurora-map-close { position:absolute; z-index:10002; top:max(14px,env(safe-area-inset-top)); right:14px; border:0; border-radius:999px; padding:10px 14px; color:#fff; background:rgba(15,23,42,.88); font-weight:650; }
  #aurora-lightbox-prev,#aurora-lightbox-next { position:absolute; top:50%; transform:translateY(-50%); z-index:10001; width:42px; height:42px; border:0; border-radius:50%; color:white; background:rgba(255,255,255,.18); font-size:28px; }
  #aurora-lightbox-prev { left:10px; }
  #aurora-lightbox-next { right:10px; }
  #aurora-lightbox-count { color:#cbd5e1; text-align:center; margin-top:8px; font-size:12px; }
  /* Mobile-first horizontal card rails and ranked bento photo layouts. */
  .aurora-card-rail { display:flex; gap:12px; overflow-x:auto; overscroll-behavior-x:contain; scroll-snap-type:x mandatory; padding:2px 16px 10px 0; margin-right:-16px; scrollbar-width:thin; -webkit-overflow-scrolling:touch; }
  .aurora-card-rail > * { flex:0 0 min(82vw,320px); min-width:240px; scroll-snap-align:start; }
  .aurora-bento-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); grid-auto-rows:minmax(108px,auto); gap:6px; margin:0 0 14px; }
  .aurora-bento-grid [data-photo-tile] { position:relative; min-width:0; overflow:hidden; border-radius:16px; background:#182036; }
  .aurora-bento-grid .aurora-bento-hero { grid-row:span 2; min-height:220px; }
  .aurora-bento-grid .aurora-bento-wide { grid-column:span 2; min-height:112px; }
  .aurora-bento-grid img { width:100%; height:100%; object-fit:cover; }
  .aurora-bento-caption { position:absolute; inset:auto 0 0; padding:24px 10px 9px; color:#fff; font-size:12px; font-weight:650; background:linear-gradient(transparent,rgba(0,0,0,.76)); pointer-events:none; }
  .chatgpt-more-badge { user-select:none; }
  /* Lightbox overlay */
  #aurora-lightbox {
    position: fixed;
    inset: 0;
    z-index: 9999;
    background: rgba(3, 7, 18, 0.92);
    backdrop-filter: blur(8px);
    display: none;
    align-items: center;
    justify-content: center;
    padding: 16px;
    opacity: 0;
    transition: opacity 0.25s ease;
  }
  #aurora-lightbox.active {
    display: flex;
    opacity: 1;
  }
  #aurora-lightbox img {
    max-width: 95vw;
    max-height: 78vh;
    border-radius: 16px;
    box-shadow: 0 25px 50px -12px rgba(0, 0, 0, 0.7);
    cursor: default;
  }
  #aurora-lightbox-caption {
    position: absolute;
    bottom: 24px;
    left: 20px;
    right: 20px;
    text-align: center;
    color: #F8FAFC;
    font-size: 15px;
    font-weight: 500;
    text-shadow: 0 2px 4px rgba(0,0,0,0.8);
  }
  #aurora-lightbox-close {
    position: absolute;
    top: 20px;
    right: 20px;
    background: rgba(255,255,255,0.2);
    border: none;
    color: white;
    width: 40px;
    height: 40px;
    border-radius: 50%;
    font-size: 20px;
    display: flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
  }
</style>
</head>
<body>
<div id="aurora-root">
$safeFragment
</div>

<div id="aurora-lightbox" onclick="closeLightbox()">
  <button id="aurora-lightbox-close" onclick="closeLightbox()">&times;</button>
  <button id="aurora-lightbox-prev" aria-label="Previous photo" onclick="event.stopPropagation();moveAuroraGallery(-1)">‹</button>
  <div>
    <img id="aurora-lightbox-img" src="" alt="" onclick="event.stopPropagation()" />
    <div id="aurora-lightbox-caption"></div><div id="aurora-lightbox-count"></div>
  </div>
  <button id="aurora-lightbox-next" aria-label="Next photo" onclick="event.stopPropagation();moveAuroraGallery(1)">›</button>
</div>

<script>
  var auroraGallery = [];
  var auroraGalleryIndex = 0;
  function collectAuroraGallery() {
    auroraGallery = Array.from(document.querySelectorAll('#aurora-root img')).filter(function(img){return img.src && img.style.display !== 'none';}).map(function(img){return {src:img.src,alt:img.getAttribute('alt')||''};});
  }
  function renderAuroraGallery() {
    var item=auroraGallery[auroraGalleryIndex], img=document.getElementById('aurora-lightbox-img'), cap=document.getElementById('aurora-lightbox-caption'), count=document.getElementById('aurora-lightbox-count');
    if(!item||!img)return; img.src=item.src; img.alt=item.alt; if(cap)cap.innerText=item.alt; if(count)count.innerText=auroraGallery.length>1?(auroraGalleryIndex+1)+' / '+auroraGallery.length:'';
  }
  function openLightbox(src,alt) {
    collectAuroraGallery(); var found=auroraGallery.findIndex(function(item){return item.src===src;}); auroraGalleryIndex=found>=0?found:0;
    if(found<0)auroraGallery=[{src:src,alt:alt||''}]; var lb=document.getElementById('aurora-lightbox'); if(!lb)return; renderAuroraGallery(); lb.classList.add('active');
  }
  function moveAuroraGallery(direction) { if(!auroraGallery.length)return; auroraGalleryIndex=(auroraGalleryIndex+direction+auroraGallery.length)%auroraGallery.length; renderAuroraGallery(); }
  function closeLightbox() { var lb=document.getElementById('aurora-lightbox'); if(lb)lb.classList.remove('active'); }
  function openAuroraGalleryFromBadge(element) { var grid=element.closest('.chatgpt-photo-grid,.aurora-bento-grid')||document.getElementById('aurora-root'); var first=grid.querySelector('img'); if(first)openLightbox(first.src,first.getAttribute('alt')||''); }

  // Initialize Leaflet map if container exists
  document.addEventListener('DOMContentLoaded', function() {
    document.querySelectorAll('#aurora-root img').forEach(function(img) {
      if (!img.hasAttribute('onclick')) img.setAttribute('onclick', "openLightbox(this.src, this.getAttribute('alt') || '')");
    });
    document.querySelectorAll('.chatgpt-more-badge').forEach(function(badge){badge.setAttribute('role','button');badge.setAttribute('tabindex','0');badge.setAttribute('onclick','openAuroraGalleryFromBadge(this)');});
    var galleryStartX=0, lightbox=document.getElementById('aurora-lightbox');
    if(lightbox){lightbox.addEventListener('touchstart',function(e){galleryStartX=e.changedTouches[0].clientX;},{passive:true});lightbox.addEventListener('touchend',function(e){var delta=e.changedTouches[0].clientX-galleryStartX;if(Math.abs(delta)>48)moveAuroraGallery(delta<0?1:-1);},{passive:true});}

    var mapEl = document.getElementById('aurora-map-container');
    if (mapEl && typeof L !== 'undefined') {
      var lat = parseFloat(mapEl.getAttribute('data-lat'));
      var lng = parseFloat(mapEl.getAttribute('data-lng'));
      var placeName = mapEl.getAttribute('data-place') || 'Location';
      if (!Number.isFinite(lat) || !Number.isFinite(lng)) return;

      var map = L.map(mapEl, {
        zoomControl: false,
        attributionControl: false
      }).setView([lat, lng], 14);

      L.tileLayer('https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png', {
        maxZoom: 19
      }).addTo(map);

      L.marker([lat, lng]).addTo(map);

      window.expandMap = function() {
        var card = mapEl.closest('.aurora-minimap-card');
        if (!card) return;
        card.classList.add('expanded');
        var close = card.querySelector('.aurora-map-close');
        if (!close) {
          close = document.createElement('button');
          close.className = 'aurora-map-close';
          close.type = 'button';
          close.textContent = 'Close map';
          close.setAttribute('aria-label', 'Close full-screen map');
          close.onclick = function() {
            card.classList.remove('expanded');
            close.remove();
            setTimeout(function(){ map.invalidateSize(); }, 120);
          };
          card.appendChild(close);
        }
        setTimeout(function(){ map.invalidateSize(); }, 180);
      };
    }
  });
</script>
</body>
</html>
    """.trimIndent()
}
