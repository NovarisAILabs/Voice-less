package com.example.data.widgets

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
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

data class HydratedGalleryItem(
    val url: String,
    val caption: String,
    val source: String = "Wikimedia Commons"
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
private val GALLERY_JSON_COMMENT_REGEX = Regex(
    """<!--\s*AURORA_GALLERY:([\s\S]*?)-->""",
    RegexOption.IGNORE_CASE
)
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
        ?: "Visual Breakdown"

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

fun extractHydratedGalleryItems(hydratedHtml: String): List<HydratedGalleryItem> {
    val match = GALLERY_JSON_COMMENT_REGEX.find(hydratedHtml) ?: return emptyList()
    return runCatching {
        val arr = Json.parseToJsonElement(match.groupValues[1].trim()).jsonArray
        buildList {
            arr.forEachIndexed { i, element ->
                val obj = element.jsonObject
                val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (isSafeHttpsImageUrl(url)) {
                    val caption = obj["caption"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        .ifBlank { "Subject photo ${i + 1}" }
                    val source = obj["source"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        .ifBlank { "Wikimedia Commons" }
                    add(
                        HydratedGalleryItem(
                            url = url,
                            caption = caption,
                            source = source
                        )
                    )
                }
            }
        }
    }.getOrDefault(emptyList())
}

/**
 * Resolves `<img data-img-query="..."/>` tags using ultra-specific Wikimedia Commons +
 * Wikipedia page image queries, collecting up to 8 gallery photos so the `+N photos`
 * badge opens a rich full-screen swipeable photo gallery.
 */
class WikimediaPhotoHydrator(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    private val cache = ConcurrentHashMap<String, List<HydratedGalleryItem>>()

    suspend fun hydrateHtml(rawHtml: String): Pair<String, Int> = withContext(Dispatchers.IO) {
        val sanitized = sanitizeWidgetFragment(rawHtml)
        val matches = IMG_QUERY_TAG_REGEX.findAll(sanitized).toList()
        if (matches.isEmpty()) return@withContext sanitized to 0

        val uniqueQueries = matches
            .map { it.groupValues[2].trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(8)

        val resolvedMap = coroutineScope {
            uniqueQueries.map { query ->
                async {
                    val urls = withTimeoutOrNull(7_000L) { resolvePhotoCandidates(query) }.orEmpty()
                    query to urls
                }
            }.awaitAll().toMap()
        }

        val usedUrls = LinkedHashSet<String>()
        val allGalleryItems = mutableListOf<HydratedGalleryItem>()
        val seenGalleryUrls = LinkedHashSet<String>()

        var hydratedCount = 0
        val out = StringBuilder(sanitized.length + 1024)
        var cursor = 0
        matches.forEachIndexed { idx, match ->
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

            val candidates = resolvedMap[query].orEmpty()
            val chosen = candidates.firstOrNull { it.url !in usedUrls } ?: candidates.firstOrNull()
            if (chosen != null) {
                usedUrls.add(chosen.url)
            }
            candidates.forEach { item ->
                if (seenGalleryUrls.add(item.url)) {
                    allGalleryItems.add(item.copy(caption = item.caption.ifBlank { altText }))
                }
            }

            val fallbackDataUri = buildSvgGradientFallbackDataUri(altText)
            val finalSrc = if (chosen != null && isSafeHttpsImageUrl(chosen.url)) {
                hydratedCount++
                escapeHtmlAttr(chosen.url)
            } else {
                fallbackDataUri
            }
            val cleanTrailing = combinedAttrs.removeSuffix("/").trim()
            out.append("<img ")
            if (cleanTrailing.isNotEmpty()) {
                out.append(cleanTrailing).append(' ')
            }
            out.append("src=\"").append(finalSrc).append("\" ")
            out.append("data-gallery-index=\"").append(idx).append("\" ")
            out.append("loading=\"lazy\" referrerpolicy=\"no-referrer\" ")
            out.append("onclick=\"openAuroraGallery(").append(idx).append(", this.src, this.getAttribute('alt') || '')\" ")
            out.append("onerror=\"this.onerror=null;this.src='").append(fallbackDataUri).append("';\" ")
            out.append("/>")
            cursor = match.range.last + 1
        }
        out.append(sanitized, cursor, sanitized.length)

        val galleryJson = buildJsonArray {
            allGalleryItems.take(10).forEach { item ->
                add(
                    buildJsonObject {
                        put("url", item.url)
                        put("caption", item.caption)
                        put("source", item.source)
                    }
                )
            }
        }.toString().replace("--", "- -")

        val finalHtml = "${out}<!--AURORA_GALLERY:$galleryJson-->"
        finalHtml to maxOf(hydratedCount, allGalleryItems.size)
    }

    private fun resolvePhotoCandidates(query: String): List<HydratedGalleryItem> {
        val cacheKey = query.lowercase(Locale.US).trim()
        cache[cacheKey]?.let { cached ->
            if (cached.isNotEmpty()) return cached
        }

        val combined = buildList {
            addAll(fetchFromWikipediaPageImages(query))
            addAll(fetchFromWikimediaCommons(query))
        }.distinctBy { it.url }.take(6)

        cache[cacheKey] = combined
        return combined
    }

    private fun fetchFromWikimediaCommons(query: String): List<HydratedGalleryItem> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val endpoint = "https://commons.wikimedia.org/w/api.php" +
                "?action=query&generator=search&gsrsearch=$encoded" +
                "&gsrnamespace=6&gsrlimit=6&prop=imageinfo&iiprop=url|mime|extmetadata&iiurlwidth=960&format=json&origin=*"
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", "AuroraAndroidAssistant/2.0 (ChatGPT-style visual layout)")
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching emptyList()
                val pages = Json.parseToJsonElement(body).jsonObject["query"]
                    ?.jsonObject?.get("pages")?.jsonObject
                    ?: return@runCatching emptyList()
                val items = mutableListOf<HydratedGalleryItem>()
                for ((_, pageElement) in pages) {
                    val page = pageElement.jsonObject
                    val rawTitle = page["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val titleLower = rawTitle.lowercase(Locale.US)
                    if (titleLower.contains("icon") || titleLower.contains("logo") ||
                        titleLower.contains("flag_of") || titleLower.contains("coat_of_arms")
                    ) {
                        continue
                    }
                    val info = page["imageinfo"]?.jsonArray?.firstOrNull()?.jsonObject ?: continue
                    val mime = info["mime"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.US)
                    if (mime != "image/jpeg" && mime != "image/png" && mime != "image/webp") {
                        continue
                    }
                    val url = info["thumburl"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        .ifBlank { info["url"]?.jsonPrimitive?.contentOrNull.orEmpty() }
                    if (isSafeHttpsImageUrl(url)) {
                        val cleanTitle = rawTitle.removePrefix("File:")
                            .substringBeforeLast('.')
                            .replace('_', ' ')
                            .take(70)
                        items.add(
                            HydratedGalleryItem(
                                url = url,
                                caption = cleanTitle.ifBlank { query },
                                source = "Wikimedia Commons"
                            )
                        )
                    }
                }
                items
            }
        }.onFailure {
            Log.d(TAG, "Wikimedia Commons lookup failed for '$query': ${it.message}")
        }.getOrDefault(emptyList())
    }

    private fun fetchFromWikipediaPageImages(query: String): List<HydratedGalleryItem> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val endpoint = "https://en.wikipedia.org/w/api.php" +
                "?action=query&generator=search&gsrsearch=$encoded" +
                "&gsrlimit=5&prop=pageimages&piprop=thumbnail|original&pithumbsize=960&format=json&origin=*"
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", "AuroraAndroidAssistant/2.0 (ChatGPT-style visual layout)")
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching emptyList()
                val pages = Json.parseToJsonElement(body).jsonObject["query"]
                    ?.jsonObject?.get("pages")?.jsonObject
                    ?: return@runCatching emptyList()
                val items = mutableListOf<HydratedGalleryItem>()
                for ((_, pageElement) in pages) {
                    val page = pageElement.jsonObject
                    val title = page["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val thumb = page["thumbnail"]?.jsonObject?.get("source")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val orig = page["original"]?.jsonObject?.get("source")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val url = thumb.ifBlank { orig }
                    if (isSafeHttpsImageUrl(url) && !url.endsWith(".svg", ignoreCase = true)) {
                        items.add(
                            HydratedGalleryItem(
                                url = url,
                                caption = title.ifBlank { query },
                                source = "Wikipedia"
                            )
                        )
                    }
                }
                items
            }
        }.onFailure {
            Log.d(TAG, "Wikipedia pageimage lookup failed for '$query': ${it.message}")
        }.getOrDefault(emptyList())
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
        """fill='#f8fafc' font-family='system-ui,sans-serif' font-size='24' font-weight='600'>$cleanLabel</text>""" +
        """</svg>"""
    return "data:image/svg+xml;charset=UTF-8," + URLEncoder.encode(svg, "UTF-8").replace("+", "%20")
}

/**
 * Wraps hydrated widget HTML in a clean inline CSP-hardened document with zero outer wrapper box:
 * - ChatGPT-style 2-column left-hero + 2-stacked-right photo collage (inline, borderless)
 * - Structured editorial facts (bold underlined title, bulleted facts, 📍 Location:)
 * - Dark-mode Leaflet + CartoDB Dark Matter Mini-Map Card with Nominatim geocoding & native ↗ expansion
 */
fun buildSandboxedWidgetDocument(hydratedFragment: String, isDark: Boolean): String {
    val galleryItems = extractHydratedGalleryItems(hydratedFragment)
    val strippedComment = GALLERY_JSON_COMMENT_REGEX.replace(hydratedFragment, "").trim()
    val safeFragment = sanitizeWidgetFragment(strippedComment)
    val textMain = if (isDark) "#F1F5F9" else "#0F172A"
    val textMuted = if (isDark) "#94A3B8" else "#475569"
    val borderCol = if (isDark) "rgba(148,163,184,0.22)" else "rgba(15,23,42,0.12)"
    val accent = if (isDark) "#38BDF8" else "#2563EB"
    val mapCardBg = if (isDark) "#111827" else "#0F172A"
    val galleryJsonLiteral = buildJsonArray {
        galleryItems.forEach { item ->
            add(
                buildJsonObject {
                    put("url", item.url)
                    put("caption", item.caption)
                    put("source", item.source)
                }
            )
        }
    }.toString().replace("</", "<\\/")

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
    line-height: 1.55;
    -webkit-font-smoothing: antialiased;
  }
  #aurora-root {
    padding: 0;
    width: 100%;
    max-width: 100%;
  }
  #aurora-root ul {
    margin: 6px 0 10px 18px;
    padding: 0;
    list-style-type: disc;
  }
  #aurora-root li {
    margin-bottom: 5px;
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
  /* ChatGPT-style clean inline left-hero + 2-stacked-right photo collage */
  .chatgpt-photo-grid {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 6px;
    border-radius: 16px;
    overflow: hidden;
    margin-bottom: 14px;
    background: transparent;
  }
  .chatgpt-hero-img {
    grid-row: span 2;
    height: 224px;
    width: 100%;
    object-fit: cover;
  }
  .chatgpt-stack-img {
    height: 109px;
    width: 100%;
    object-fit: cover;
  }
  .chatgpt-stack-badge-wrap {
    position: relative;
    height: 109px;
    width: 100%;
    cursor: pointer;
  }
  .chatgpt-stack-badge-wrap img {
    height: 109px;
    width: 100%;
    object-fit: cover;
  }
  .chatgpt-more-badge {
    position: absolute;
    inset: 0;
    background: rgba(3, 7, 18, 0.56);
    backdrop-filter: blur(2px);
    color: #FFFFFF;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 15px;
    font-weight: 600;
    cursor: pointer;
  }
  /* Sleek dark mode mini-map card matching ChatGPT places UI */
  .aurora-minimap-card {
    position: relative;
    border-radius: 16px;
    overflow: hidden;
    border: 1px solid rgba(148, 163, 184, 0.25);
    background: $mapCardBg;
    margin-top: 12px;
    margin-bottom: 4px;
    color: #F8FAFC;
  }
  #aurora-map-container {
    height: 178px;
    width: 100%;
    background: #0b1120;
    z-index: 1;
  }
  .aurora-minimap-expand {
    position: absolute;
    top: 10px;
    right: 10px;
    z-index: 400;
    width: 34px;
    height: 34px;
    border-radius: 999px;
    background: rgba(15, 23, 42, 0.86);
    border: 1px solid rgba(255, 255, 255, 0.24);
    color: #F8FAFC;
    font-size: 16px;
    font-weight: 700;
    display: flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
  }
  .aurora-minimap-overlay {
    padding: 11px 13px;
    background: rgba(15, 23, 42, 0.94);
    border-top: 1px solid rgba(148, 163, 184, 0.18);
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
  }
  /* Fallback DOM Lightbox if native bridge is absent */
  #aurora-lightbox {
    position: fixed;
    inset: 0;
    z-index: 9999;
    background: rgba(3, 7, 18, 0.94);
    display: none;
    align-items: center;
    justify-content: center;
    padding: 16px;
  }
  #aurora-lightbox.active {
    display: flex;
  }
  #aurora-lightbox img {
    max-width: 94vw;
    max-height: 78vh;
    border-radius: 14px;
  }
  #aurora-lightbox-caption {
    margin-top: 10px;
    text-align: center;
    color: #F8FAFC;
    font-size: 13px;
  }
  #aurora-lightbox-close {
    position: absolute;
    top: 16px;
    right: 16px;
    background: rgba(255,255,255,0.2);
    border: none;
    color: white;
    width: 38px;
    height: 38px;
    border-radius: 50%;
    font-size: 20px;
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
  <div>
    <img id="aurora-lightbox-img" src="" alt="" onclick="event.stopPropagation()" />
    <div id="aurora-lightbox-caption"></div>
  </div>
</div>

<script>
  window.__AURORA_GALLERY_ITEMS__ = $galleryJsonLiteral;
  var currentPlaceState = { name: 'Selected Place', lat: 0, lng: 0 };

  function openAuroraGallery(index, fallbackSrc, fallbackAlt) {
    try {
      var list = Array.isArray(window.__AURORA_GALLERY_ITEMS__) ? window.__AURORA_GALLERY_ITEMS__ : [];
      if (list.length === 0) {
        document.querySelectorAll('#aurora-root img').forEach(function(im) {
          if (im.src) list.push({ url: im.src, caption: im.getAttribute('alt') || '', source: 'Wikimedia Commons' });
        });
      }
      if (window.AuroraWidgetBridge && typeof window.AuroraWidgetBridge.openGallery === 'function') {
        window.AuroraWidgetBridge.openGallery(JSON.stringify(list), Number(index) || 0);
        return;
      }
    } catch (e) {}
    var lb = document.getElementById('aurora-lightbox');
    var img = document.getElementById('aurora-lightbox-img');
    var cap = document.getElementById('aurora-lightbox-caption');
    if (lb && img && fallbackSrc) {
      img.src = fallbackSrc;
      if (cap) cap.innerText = fallbackAlt || '';
      lb.classList.add('active');
    }
  }
  function openLightbox(src, alt) {
    openAuroraGallery(0, src, alt);
  }
  function closeLightbox() {
    var lb = document.getElementById('aurora-lightbox');
    if (lb) lb.classList.remove('active');
  }

  window.expandMap = function(customName, customLat, customLng) {
    var name = customName || currentPlaceState.name || 'Selected Place';
    var lat = (typeof customLat === 'number' && Number.isFinite(customLat)) ? customLat : currentPlaceState.lat;
    var lng = (typeof customLng === 'number' && Number.isFinite(customLng)) ? customLng : currentPlaceState.lng;
    if (window.AuroraWidgetBridge && typeof window.AuroraWidgetBridge.expandMap === 'function') {
      window.AuroraWidgetBridge.expandMap(String(name), Number(lat) || 0, Number(lng) || 0);
    }
  };

  document.addEventListener('DOMContentLoaded', function() {
    document.querySelectorAll('#aurora-root img').forEach(function(img, i) {
      if (!img.hasAttribute('onclick')) {
        img.setAttribute('onclick', 'openAuroraGallery(' + i + ', this.src, this.getAttribute("alt") || "")');
      }
    });
    document.querySelectorAll('.chatgpt-more-badge').forEach(function(badge) {
      if (!badge.hasAttribute('onclick')) {
        badge.setAttribute('onclick', 'openAuroraGallery(2, "", "")');
      }
      var extraCount = Math.max(2, (window.__AURORA_GALLERY_ITEMS__ || []).length - 3);
      if (window.__AURORA_GALLERY_ITEMS__ && window.__AURORA_GALLERY_ITEMS__.length > 3) {
        badge.textContent = '+' + extraCount + ' photos';
      }
    });

    var mapEl = document.getElementById('aurora-map-container');
    if (mapEl) {
      var lat = parseFloat(mapEl.getAttribute('data-lat'));
      var lng = parseFloat(mapEl.getAttribute('data-lng'));
      var placeName = mapEl.getAttribute('data-place') || 'Location';
      if (!Number.isFinite(lat) || !Number.isFinite(lng)) {
        lat = 6.3350;
        lng = 5.6037;
      }
      currentPlaceState = { name: placeName, lat: lat, lng: lng };

      var card = mapEl.closest('.aurora-minimap-card');
      if (card) {
        if (!card.querySelector('.aurora-minimap-expand')) {
          var btn = document.createElement('button');
          btn.className = 'aurora-minimap-expand';
          btn.setAttribute('aria-label', 'Expand map');
          btn.innerHTML = '&#8599;';
          btn.onclick = function() { window.expandMap(); };
          card.appendChild(btn);
        }
        card.querySelectorAll('button').forEach(function(b) {
          if (b.textContent.indexOf('↗') >= 0 || b.classList.contains('aurora-minimap-expand')) {
            b.onclick = function(ev) { ev.stopPropagation(); window.expandMap(); };
          }
        });
      }

      if (typeof L !== 'undefined') {
        var map = L.map(mapEl, {
          zoomControl: false,
          attributionControl: false
        }).setView([lat, lng], 14);

        L.tileLayer('https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png', {
          maxZoom: 19
        }).addTo(map);

        var marker = L.marker([lat, lng]).addTo(map);

        // Live Nominatim refinement if data-place is provided
        if (placeName && placeName !== 'Location') {
          fetch('https://nominatim.openstreetmap.org/search?format=json&limit=1&q=' + encodeURIComponent(placeName))
            .then(function(r) { return r.json(); })
            .then(function(arr) {
              if (Array.isArray(arr) && arr.length > 0) {
                var nLat = parseFloat(arr[0].lat);
                var nLon = parseFloat(arr[0].lon);
                if (Number.isFinite(nLat) && Number.isFinite(nLon)) {
                  currentPlaceState = { name: placeName, lat: nLat, lng: nLon };
                  map.setView([nLat, nLon], 14);
                  marker.setLatLng([nLat, nLon]);
                }
              }
            }).catch(function(){});
        }
      }
    }
  });
</script>
</body>
</html>
    """.trimIndent()
}
