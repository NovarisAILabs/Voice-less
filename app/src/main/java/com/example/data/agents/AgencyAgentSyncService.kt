package com.example.data.agents

import com.example.domain.model.AgencyAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Fetches specialist agency agent Markdown files from the public
 * `msitarzewski/agency-agents` GitHub repository and parses them into
 * Firestore-safe [AgencyAgent] records.
 */
class AgencyAgentSyncService(
    private val maxConcurrentDownloads: Int = 8,
    private val connectTimeoutMs: Int = 12_000,
    private val readTimeoutMs: Int = 20_000
) {
    data class SyncFetchResult(
        val agents: List<AgencyAgent>,
        val skippedCount: Int,
        val totalEligible: Int
    )

    suspend fun fetchAgencyAgents(
        syncedByUid: String,
        onProgress: (completed: Int, total: Int, latestName: String) -> Unit = { _, _, _ -> }
    ): SyncFetchResult = withContext(Dispatchers.IO) {
        val treeJson = httpGetAllowlisted(GITHUB_TREE_URL)
        val eligiblePaths = parseTreePaths(treeJson)
        if (eligiblePaths.isEmpty()) {
            throw IOException("No eligible agent Markdown files were found in msitarzewski/agency-agents.")
        }

        val semaphore = Semaphore(maxConcurrentDownloads)
        val completedCounter = AtomicInteger(0)
        val skippedCounter = AtomicInteger(0)
        val total = eligiblePaths.size

        val fetched = coroutineScope {
            eligiblePaths.map { path ->
                async {
                    semaphore.withPermit {
                        try {
                            val rawUrl = buildRawGithubUrl(path)
                            val markdown = httpGetAllowlisted(rawUrl)
                            val parsed = parseAgentFromMarkdown(
                                path = path,
                                rawText = markdown,
                                syncedByUid = syncedByUid
                            )
                            val done = completedCounter.incrementAndGet()
                            onProgress(done, total, parsed?.name ?: path.substringAfterLast('/'))
                            if (parsed == null) {
                                skippedCounter.incrementAndGet()
                            }
                            parsed
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            val done = completedCounter.incrementAndGet()
                            skippedCounter.incrementAndGet()
                            onProgress(done, total, path.substringAfterLast('/'))
                            null
                        }
                    }
                }
            }.awaitAll()
        }

        val agents = fetched.filterNotNull()
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.department.lowercase(Locale.ROOT) }, { it.name.lowercase(Locale.ROOT) }))

        if (agents.isEmpty()) {
            throw IOException("Downloaded files could not be parsed into valid agent definitions.")
        }

        SyncFetchResult(
            agents = agents,
            skippedCount = skippedCounter.get(),
            totalEligible = total
        )
    }

    private fun httpGetAllowlisted(urlString: String): String {
        val url = URL(urlString)
        val allowedHost = url.host.equals("api.github.com", ignoreCase = true) ||
            url.host.equals("raw.githubusercontent.com", ignoreCase = true)
        require(url.protocol.equals("https", ignoreCase = true) && allowedHost) {
            "Blocked non-allowlisted GitHub host: ${url.host}"
        }

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json, text/plain;q=0.9")
            setRequestProperty("User-Agent", "Aurora-Jarvis-Agency-Sync/1.0")
        }
        try {
            val code = conn.responseCode
            if (code == 403 || code == 429) {
                throw IOException("GitHub rate limit reached (HTTP $code). Please wait a minute and try syncing again.")
            }
            if (code !in 200..299) {
                throw IOException("GitHub request failed with HTTP $code for ${url.path}")
            }
            return conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { reader ->
                val text = reader.readText()
                if (text.length > MAX_RAW_DOWNLOAD_CHARS) {
                    text.substring(0, MAX_RAW_DOWNLOAD_CHARS)
                } else {
                    text
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val GITHUB_TREE_URL =
            "https://api.github.com/repos/msitarzewski/agency-agents/git/trees/main?recursive=1"
        private const val RAW_BASE_URL =
            "https://raw.githubusercontent.com/msitarzewski/agency-agents/main/"
        const val MAX_PROMPT_CHARS = 30_000
        const val MAX_SUMMARY_CHARS = 250
        const val MAX_NAME_CHARS = 120
        const val MAX_DEPARTMENT_CHARS = 80
        const val MAX_ID_CHARS = 128
        private const val MAX_RAW_DOWNLOAD_CHARS = 200_000

        private val EXCLUDED_FILENAMES = setOf("readme.md", "contributing.md")
        private val SAFE_ID_REGEX = Regex("[^a-zA-Z0-9_-]+")
        private val MULTI_UNDERSCORE_REGEX = Regex("_+")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Returns true only for safe `.md` agent paths outside `.github/`, `README.md`, and `CONTRIBUTING.md`.
         */
        fun isEligibleAgentMarkdownPath(rawPath: String): Boolean {
            val path = rawPath.trim()
            if (path.isEmpty() || path.startsWith("/") || path.contains("\\") || path.contains('\u0000')) {
                return false
            }
            val segments = path.split("/")
            if (segments.any { it.isEmpty() || it == "." || it == ".." || it.startsWith(".") }) {
                return false
            }
            if (path.lowercase(Locale.ROOT).startsWith(".github/")) {
                return false
            }
            val fileName = segments.last().lowercase(Locale.ROOT)
            if (!fileName.endsWith(".md")) {
                return false
            }
            if (fileName in EXCLUDED_FILENAMES) {
                return false
            }
            return true
        }

        fun buildRawGithubUrl(path: String): String {
            require(isEligibleAgentMarkdownPath(path)) { "Unsafe or ineligible agent path: $path" }
            val encodedPath = path.split("/").joinToString("/") { segment ->
                URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20")
            }
            return "$RAW_BASE_URL$encodedPath"
        }

        /**
         * Parses GitHub's recursive git tree JSON payload into filtered `.md` blob paths.
         */
        fun parseTreePaths(treeJson: String): List<String> {
            val root = json.parseToJsonElement(treeJson).jsonObject
            val treeArray = root["tree"]?.jsonArray ?: return emptyList()
            return treeArray.mapNotNull { element ->
                val obj = element.jsonObject
                val type = obj["type"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val path = obj["path"]?.jsonPrimitive?.content ?: return@mapNotNull null
                if (type == "blob" && isEligibleAgentMarkdownPath(path)) path else null
            }.distinct()
        }

        /**
         * Converts a GitHub folder/file path and raw Markdown body into an [AgencyAgent].
         * Folder name becomes `department`, filename becomes `id` and `name`,
         * first 250 chars become `summary`, and full text (capped for Firestore) becomes `prompt`.
         */
        fun parseAgentFromMarkdown(
            path: String,
            rawText: String,
            syncedByUid: String
        ): AgencyAgent? {
            if (!isEligibleAgentMarkdownPath(path)) return null
            val cleanPrompt = rawText.trim().take(MAX_PROMPT_CHARS)
            if (cleanPrompt.isEmpty()) return null

            val segments = path.trim().split("/")
            val fileSlug = segments.last().removeSuffix(".md").removeSuffix(".MD")
            val departmentSlug = if (segments.size >= 2) segments.first() else "General"
            val department = humanizeSlug(departmentSlug).take(MAX_DEPARTMENT_CHARS).ifBlank { "General" }
            val name = humanizeSlug(fileSlug).take(MAX_NAME_CHARS).ifBlank { "Specialist Agent" }
            val docId = sanitizeAgentDocId(
                if (segments.size >= 2) "${segments.first()}_$fileSlug" else fileSlug
            )
            val summary = cleanPrompt
                .replace(WHITESPACE_REGEX, " ")
                .trim()
                .take(MAX_SUMMARY_CHARS)
                .ifBlank { name }

            return AgencyAgent(
                id = docId,
                name = name,
                department = department,
                summary = summary,
                prompt = cleanPrompt,
                isSystemAgent = true,
                createdBy = syncedByUid,
                sourcePath = path.trim().take(300)
            )
        }

        fun sanitizeAgentDocId(raw: String): String {
            val cleaned = raw
                .trim()
                .lowercase(Locale.ROOT)
                .replace(SAFE_ID_REGEX, "_")
                .replace(MULTI_UNDERSCORE_REGEX, "_")
                .trim('_', '-')
                .take(MAX_ID_CHARS)
            return cleaned.ifEmpty { "agent_item" }
        }

        fun humanizeSlug(slug: String): String {
            val words = slug
                .replace(Regex("[_-]+"), " ")
                .trim()
                .split(WHITESPACE_REGEX)
                .filter { it.isNotEmpty() }
            if (words.isEmpty()) return ""
            return words.joinToString(" ") { word ->
                if (word.length <= 3 && word.all { it.isUpperCase() }) {
                    word
                } else {
                    word.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                    }
                }
            }
        }
    }
}
