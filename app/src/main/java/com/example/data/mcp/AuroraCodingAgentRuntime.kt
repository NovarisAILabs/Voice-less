package com.example.data.mcp

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.util.Locale

enum class AgentSkillPack(
    val id: String,
    val label: String,
    val isDefaultLoaded: Boolean
) {
    CORE_DOCS("core_docs", "Core & Context7", isDefaultLoaded = true),
    CODING_WORKSPACE("coding_workspace", "Coding Agent", isDefaultLoaded = false),
    BLENDER_3D("blender_3d", "Blender 3D", isDefaultLoaded = false),
    BROWSER_TEST("browser_test", "Playwright", isDefaultLoaded = false),
    GITHUB_VCS("github_vcs", "GitHub VCS", isDefaultLoaded = false),
    CLOUDFLARE_EDGE("cloudflare_edge", "Cloudflare", isDefaultLoaded = false),
    CLOUD_APPS("cloud_apps", "Cloud Apps", isDefaultLoaded = false),
    SLIDES_DECK("slides_deck", "Slides Agent", isDefaultLoaded = false),
    SPATIAL_DEVICE("spatial_device", "Spatial & Device", isDefaultLoaded = false)
}

enum class McpLoadingMode(val label: String) {
    ALWAYS_ON("Default Loaded"),
    ON_DEMAND("Dynamic On-Demand")
}

data class EssentialMcpPreset(
    val id: String,
    val name: String,
    val categoryLabel: String,
    val description: String,
    val defaultUrl: String,
    val skillPack: AgentSkillPack,
    val defaultLoadingMode: McpLoadingMode,
    val isRemoteHttps: Boolean,
    val requiresAuth: Boolean = false,
    val supportsOAuthLogin: Boolean = false,
    val signInAssistUrl: String? = null,
    val starterPrompt: String = "",
    val stdioCommandHint: String = ""
)

data class ParsedMcpServerConfig(
    val name: String,
    val endpointUrl: String?,
    val headers: Map<String, String>,
    val command: String?,
    val args: List<String>,
    val env: Map<String, String>,
    val skillPack: AgentSkillPack,
    val loadingMode: McpLoadingMode
)

data class WorkspaceFileEntry(
    val path: String,
    val sizeBytes: Long,
    val updatedAtMillis: Long
)

data class WorkspacePreviewBundle(
    val title: String,
    val entryFile: String,
    val html: String,
    val fileCount: Int
)

object EssentialMcpCatalog {
    val presets: List<EssentialMcpPreset> = listOf(
        EssentialMcpPreset(
            id = "preset_context7",
            name = "Context7 Docs",
            categoryLabel = "Docs & APIs",
            description = "Live, version-accurate SDK and library documentation so generated code stays up to date.",
            defaultUrl = "https://mcp.context7.com/mcp",
            skillPack = AgentSkillPack.CORE_DOCS,
            defaultLoadingMode = McpLoadingMode.ALWAYS_ON,
            isRemoteHttps = true,
            starterPrompt = "Use Context7 Docs to look up the latest Next.js or Jetpack Compose API"
        ),
        EssentialMcpPreset(
            id = "preset_cloudflare_api",
            name = "Cloudflare",
            categoryLabel = "Edge & Workers · OAuth",
            description = "Manage Cloudflare Workers, Pages, D1, R2, and KV. Tap Connect to sign in with your Cloudflare account.",
            defaultUrl = "https://mcp.cloudflare.com/mcp",
            skillPack = AgentSkillPack.CLOUDFLARE_EDGE,
            defaultLoadingMode = McpLoadingMode.ON_DEMAND,
            isRemoteHttps = true,
            requiresAuth = true,
            supportsOAuthLogin = true,
            signInAssistUrl = "https://dash.cloudflare.com/profile/api-tokens",
            starterPrompt = "Use Cloudflare MCP to check my Cloudflare account and Workers"
        ),
        EssentialMcpPreset(
            id = "preset_cloudflare",
            name = "Cloudflare Docs",
            categoryLabel = "Edge Docs · Keyless",
            description = "Instant Cloudflare Workers, Pages, D1, R2, and Wrangler documentation without sign-in.",
            defaultUrl = "https://docs.mcp.cloudflare.com/mcp",
            skillPack = AgentSkillPack.CLOUDFLARE_EDGE,
            defaultLoadingMode = McpLoadingMode.ON_DEMAND,
            isRemoteHttps = true,
            starterPrompt = "Use Cloudflare Docs to show how to build a Worker with D1 and R2"
        ),
        EssentialMcpPreset(
            id = "preset_github",
            name = "GitHub",
            categoryLabel = "Repos & PRs · Sign-In",
            description = "Sign in with your GitHub account to inspect repositories, commits, pull requests, and issues.",
            defaultUrl = "https://api.githubcopilot.com/mcp/",
            skillPack = AgentSkillPack.GITHUB_VCS,
            defaultLoadingMode = McpLoadingMode.ON_DEMAND,
            isRemoteHttps = true,
            requiresAuth = true,
            supportsOAuthLogin = true,
            signInAssistUrl = null,
            starterPrompt = "Use GitHub MCP to list my recent repositories and open pull requests"
        ),
        EssentialMcpPreset(
            id = "preset_linear",
            name = "Linear",
            categoryLabel = "Issues & Sprints · OAuth",
            description = "View and update Linear issues, projects, and cycles. Tap Connect to log in with Linear.",
            defaultUrl = "https://mcp.linear.app/mcp",
            skillPack = AgentSkillPack.CLOUD_APPS,
            defaultLoadingMode = McpLoadingMode.ON_DEMAND,
            isRemoteHttps = true,
            requiresAuth = true,
            supportsOAuthLogin = true,
            signInAssistUrl = "https://linear.app/settings/api",
            starterPrompt = "Use Linear MCP to show my active issues and current sprint"
        ),
        EssentialMcpPreset(
            id = "preset_notion",
            name = "Notion",
            categoryLabel = "Docs & Databases · OAuth",
            description = "Search, read, and create Notion pages and databases. Tap Connect to sign in with Notion.",
            defaultUrl = "https://mcp.notion.com/mcp",
            skillPack = AgentSkillPack.CLOUD_APPS,
            defaultLoadingMode = McpLoadingMode.ON_DEMAND,
            isRemoteHttps = true,
            requiresAuth = true,
            supportsOAuthLogin = true,
            signInAssistUrl = "https://www.notion.so/profile/integrations",
            starterPrompt = "Use Notion MCP to search my recent workspace notes and docs"
        ),
        EssentialMcpPreset(
            id = "preset_vercel",
            name = "Vercel",
            categoryLabel = "Deployments · OAuth",
            description = "Inspect Vercel projects, deployments, domains, and build logs. Tap Connect to log in with Vercel.",
            defaultUrl = "https://mcp.vercel.com/mcp",
            skillPack = AgentSkillPack.CLOUD_APPS,
            defaultLoadingMode = McpLoadingMode.ON_DEMAND,
            isRemoteHttps = true,
            requiresAuth = true,
            supportsOAuthLogin = true,
            signInAssistUrl = "https://vercel.com/account/tokens",
            starterPrompt = "Use Vercel MCP to inspect my latest deployments and projects"
        ),
        EssentialMcpPreset(
            id = "preset_supabase",
            name = "Supabase",
            categoryLabel = "Postgres & Edge · OAuth",
            description = "Manage Supabase projects, SQL schemas, Edge Functions, and logs. Tap Connect to sign in.",
            defaultUrl = "https://mcp.supabase.com/mcp",
            skillPack = AgentSkillPack.CLOUD_APPS,
            defaultLoadingMode = McpLoadingMode.ON_DEMAND,
            isRemoteHttps = true,
            requiresAuth = true,
            supportsOAuthLogin = true,
            signInAssistUrl = "https://supabase.com/dashboard/account/tokens",
            starterPrompt = "Use Supabase MCP to list my projects and database tables"
        ),
        EssentialMcpPreset(
            id = "preset_desktop_commander",
            name = "Desktop Commander",
            categoryLabel = "Host Bridge · Local",
            description = "Host terminal & file bridge (npx @wonderwhy-er/desktop-commander). On-device workspace is already active.",
            defaultUrl = "http://10.0.2.2:3100/mcp",
            skillPack = AgentSkillPack.CODING_WORKSPACE,
            defaultLoadingMode = McpLoadingMode.ALWAYS_ON,
            isRemoteHttps = false,
            starterPrompt = "/code List files and build a project in the Coding Workspace",
            stdioCommandHint = "npx -y @wonderwhy-er/desktop-commander"
        ),
        EssentialMcpPreset(
            id = "preset_blender",
            name = "MCP for Blender",
            categoryLabel = "3D & Creative · Bridge",
            description = "Live Blender scene, mesh, PBR shader, lighting & render control via bridge or built-in Three.js 3D Studio.",
            defaultUrl = "http://10.0.2.2:3101/mcp",
            skillPack = AgentSkillPack.BLENDER_3D,
            defaultLoadingMode = McpLoadingMode.ON_DEMAND,
            isRemoteHttps = false,
            starterPrompt = "Build an interactive 3D sci-fi observatory scene with PBR lighting and orbit controls",
            stdioCommandHint = "uvx mcp-for-blender"
        ),
        EssentialMcpPreset(
            id = "preset_playwright",
            name = "Playwright MCP",
            categoryLabel = "Browser & Testing · Bridge",
            description = "Headless browser automation & UI screenshots via bridge or built-in WebView test sandbox.",
            defaultUrl = "http://10.0.2.2:3102/mcp",
            skillPack = AgentSkillPack.BROWSER_TEST,
            defaultLoadingMode = McpLoadingMode.ON_DEMAND,
            isRemoteHttps = false,
            starterPrompt = "/code Create a web app and test its UI interactions",
            stdioCommandHint = "npx -y @playwright/mcp@latest"
        )
    )

    fun findByIdOrName(serverId: String, serverName: String): EssentialMcpPreset? =
        presets.firstOrNull { it.id == serverId || it.name.equals(serverName, ignoreCase = true) }
}

/**
 * Context-efficient dynamic tool router: keeps core/Context7 tools active by default
 * and loads Blender 3D, Playwright, Cloudflare, GitHub, Coding Workspace, or Slides tools
 * only when the user's prompt genuinely needs them.
 */
object AuroraAgentToolRouter {

    fun classifyPromptSkills(
        prompt: String,
        remoteServers: List<McpServerRecord> = emptyList()
    ): Set<AgentSkillPack> {
        val lower = prompt.lowercase(Locale.US).trim()
        val active = linkedSetOf(AgentSkillPack.CORE_DOCS)

        val wantsSlides = lower.startsWith("/slides") ||
            listOf("slide", "slides", "presentation", "pitch deck", "powerpoint", "pptx", "keynote").any { it in lower }
        if (wantsSlides) active.add(AgentSkillPack.SLIDES_DECK)

        val wantsCloudflare = listOf(
            "cloudflare", "wrangler", "workers.dev", "cloudflare worker", "d1 database", "r2 bucket", "kv namespace", "durable object"
        ).any { it in lower }
        if (wantsCloudflare) {
            active.add(AgentSkillPack.CLOUDFLARE_EDGE)
            active.add(AgentSkillPack.CODING_WORKSPACE)
        }

        val wantsGitHub = listOf(
            "github", "pull request", "git commit", "create repo", "repository", "git branch", "open an issue"
        ).any { it in lower }
        if (wantsGitHub) {
            active.add(AgentSkillPack.GITHUB_VCS)
            active.add(AgentSkillPack.CODING_WORKSPACE)
        }

        val wantsBlender3D = (listOf(
            "blender", "3d scene", "3d model", "three.js", "threejs", "mesh", "shader",
            "pbr", "raytrace", "lighting setup", "low poly", "sculpt", "render a 3d",
            "make a 3d", "create a 3d", "build a 3d", "3d cube", "3d solar", "3d car", "3d house"
        ).any { it in lower }) || (Regex("\\b3d\\b").containsMatchIn(lower) && !lower.contains("3d earth") && !lower.contains("3d globe"))
        if (wantsBlender3D) {
            active.add(AgentSkillPack.BLENDER_3D)
            active.add(AgentSkillPack.CODING_WORKSPACE)
        }

        val wantsBrowserTest = listOf(
            "playwright", "browser test", "test ui", "test the ui", "e2e test", "end-to-end",
            "headless browser", "automate browser", "click button on", "web scraping", "screenshot of"
        ).any { it in lower }
        if (wantsBrowserTest) {
            active.add(AgentSkillPack.BROWSER_TEST)
            active.add(AgentSkillPack.CODING_WORKSPACE)
        }

        val wantsCoding = lower.startsWith("/code") || listOf(
            "coding agent", "code workspace", "write a script", "write code", "build a web", "build an app",
            "create an app", "create a website", "create a game", "html", "css", "javascript", "typescript",
            "react", "python", "kotlin", "compose", "refactor", "debug", "patch file", "edit file",
            "workspace", "desktop commander", "mcp server", "mcp tool", "make anything", "calculator app",
            "todo app", "landing page", "dashboard app", "svg", "canvas"
        ).any { it in lower }
        if (wantsCoding) active.add(AgentSkillPack.CODING_WORKSPACE)

        val wantsCloudApps = listOf(
            "linear", "notion", "vercel", "supabase", "figma", "sentry", "atlassian", "jira", "stripe", "deployment", "database table"
        ).any { it in lower }
        if (wantsCloudApps) {
            active.add(AgentSkillPack.CLOUD_APPS)
        }

        val wantsSpatialOrDevice = listOf(
            "call me", "ring me", "buzz me", "remind me", "flashlight", "torch", "volume",
            "mute", "unmute", "timer", "alarm", "wi-fi", "wifi", "bluetooth", "open ", "launch ",
            "3d earth", "3d globe", "fly to ", "show me on earth", "diagnostic", "system status",
            "battery", "storage", "device status", "weather", "temperature", "what time", "clock in",
            "btc", "bitcoin", "stock", "price of", "quote"
        ).any { it in lower }
        if (wantsSpatialOrDevice) active.add(AgentSkillPack.SPATIAL_DEVICE)

        // Dynamically load any ON_DEMAND remote server whose name or token is mentioned
        remoteServers.filter { it.enabled }.forEach { srv ->
            val words = srv.name.lowercase(Locale.US)
                .split(Regex("[^a-z0-9]+"))
                .filter { it.length >= 4 }
            if (words.any { lower.contains(it) }) {
                active.add(srv.skillPack)
            }
        }

        return active
    }

    fun isAgenticPrompt(skills: Set<AgentSkillPack>): Boolean {
        return skills.contains(AgentSkillPack.CODING_WORKSPACE) ||
            skills.contains(AgentSkillPack.BLENDER_3D) ||
            skills.contains(AgentSkillPack.BROWSER_TEST) ||
            skills.contains(AgentSkillPack.CLOUDFLARE_EDGE) ||
            skills.contains(AgentSkillPack.GITHUB_VCS) ||
            skills.contains(AgentSkillPack.CLOUD_APPS)
    }

    fun formatActiveSkillBadge(skills: Set<AgentSkillPack>): String {
        val primary = when {
            skills.contains(AgentSkillPack.BLENDER_3D) -> "Blender 3D Agent"
            skills.contains(AgentSkillPack.BROWSER_TEST) -> "Playwright Test Agent"
            skills.contains(AgentSkillPack.CLOUDFLARE_EDGE) -> "Cloudflare Coding Agent"
            skills.contains(AgentSkillPack.GITHUB_VCS) -> "GitHub Coding Agent"
            skills.contains(AgentSkillPack.CLOUD_APPS) -> "Cloud MCP Agent"
            skills.contains(AgentSkillPack.CODING_WORKSPACE) -> "Coding Agent"
            skills.contains(AgentSkillPack.SLIDES_DECK) -> "Slides Agent"
            else -> "AURORA Agent"
        }
        val packs = skills.filter { it != AgentSkillPack.SPATIAL_DEVICE }.joinToString(" + ") { it.label }
        return if (packs.isBlank()) primary else "$primary · $packs"
    }

    fun inferSkillPackForName(name: String, urlOrCommand: String): AgentSkillPack {
        val hay = "$name $urlOrCommand".lowercase(Locale.US)
        return when {
            hay.contains("blender") || hay.contains("3d") -> AgentSkillPack.BLENDER_3D
            hay.contains("playwright") || hay.contains("puppeteer") || hay.contains("browser") -> AgentSkillPack.BROWSER_TEST
            hay.contains("cloudflare") || hay.contains("wrangler") -> AgentSkillPack.CLOUDFLARE_EDGE
            hay.contains("github") || hay.contains("gitlab") -> AgentSkillPack.GITHUB_VCS
            hay.contains("linear") || hay.contains("notion") || hay.contains("vercel") || hay.contains("supabase") || hay.contains("figma") || hay.contains("sentry") -> AgentSkillPack.CLOUD_APPS
            hay.contains("slide") || hay.contains("pptx") -> AgentSkillPack.SLIDES_DECK
            hay.contains("desktop") || hay.contains("filesystem") || hay.contains("commander") || hay.contains("code") -> AgentSkillPack.CODING_WORKSPACE
            else -> AgentSkillPack.CORE_DOCS
        }
    }
}

/**
 * Parses and exports standard `mcpServers` JSON configurations:
 * `{ "mcpServers": { "context7": { "url": "...", "headers": {...} }, "blender": { "command": "uvx", "args": ["mcp-for-blender"] } } }`
 */
object McpConfigCodec {

    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()

    fun parseMcpServersJson(rawJson: String): Result<List<ParsedMcpServerConfig>> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Paste a valid mcpServers JSON object." }
        val root = prettyJson.parseToJsonElement(trimmed).jsonObject
        val serversObj = (root["mcpServers"] as? JsonObject) ?: root
        val results = mutableListOf<ParsedMcpServerConfig>()
        serversObj.forEach { (rawName, rawEntry) ->
            val serverName = rawName.trim()
            val entry = rawEntry as? JsonObject ?: return@forEach
            val url = entry.str("url")
                .ifBlank { entry.str("endpointUrl") }
                .ifBlank { entry.str("serverUrl") }
                .ifBlank { entry.str("bridgeUrl") }
                .trim()
                .takeIf { it.isNotEmpty() }

            val command = entry.str("command").trim().takeIf { it.isNotEmpty() }
            val args = (entry["args"] as? JsonArray)
                ?.mapNotNull { el ->
                    runCatching { el.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() } }.getOrNull()
                }
                .orEmpty()

            val headers = linkedMapOf<String, String>()
            (entry["headers"] as? JsonObject)?.forEach { (hk, hvEl) ->
                val hv = runCatching { hvEl.jsonPrimitive.contentOrNull }.getOrNull().orEmpty()
                if (hk.isNotBlank() && hv.isNotBlank()) {
                    headers[hk] = hv
                }
            }

            val env = linkedMapOf<String, String>()
            (entry["env"] as? JsonObject)?.forEach { (ek, evEl) ->
                val ev = runCatching { evEl.jsonPrimitive.contentOrNull }.getOrNull().orEmpty()
                if (ek.isNotBlank()) env[ek] = ev
            }

            val skillPack = AuroraAgentToolRouter.inferSkillPackForName(
                serverName,
                listOfNotNull(url, command, args.joinToString(" ")).joinToString(" ")
            )
            val loadingRaw = entry.str("loadingMode").trim()
            val loadingMode = McpLoadingMode.entries.firstOrNull {
                it.name.equals(loadingRaw, ignoreCase = true)
            } ?: if (skillPack == AgentSkillPack.CORE_DOCS || skillPack == AgentSkillPack.CODING_WORKSPACE) {
                McpLoadingMode.ALWAYS_ON
            } else {
                McpLoadingMode.ON_DEMAND
            }

            if (url != null || command != null) {
                results.add(
                    ParsedMcpServerConfig(
                        name = serverName,
                        endpointUrl = url,
                        headers = headers,
                        command = command,
                        args = args,
                        env = env,
                        skillPack = skillPack,
                        loadingMode = loadingMode
                    )
                )
            }
        }
        require(results.isNotEmpty()) { "No valid entries found inside mcpServers JSON." }
        results
    }

    fun exportMcpServersJson(servers: List<McpServerRecord>): String {
        val rootObj = buildJsonObject {
            put("mcpServers", buildJsonObject {
                servers.forEach { srv ->
                    put(srv.name, buildJsonObject {
                        if (srv.stdioCommand.isNotBlank() && srv.endpointUrl.startsWith("stdio://")) {
                            val parts = srv.stdioCommand.split(Regex("\\s+")).filter { it.isNotBlank() }
                            if (parts.isNotEmpty()) {
                                put("command", parts.first())
                                put("args", buildJsonArray {
                                    parts.drop(1).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                                })
                            }
                        } else {
                            put("url", srv.endpointUrl)
                            if (srv.stdioCommand.isNotBlank()) {
                                put("stdioBridgeFor", srv.stdioCommand)
                            }
                        }
                        if (srv.headers.isNotEmpty()) {
                            put("headers", buildJsonObject {
                                srv.headers.forEach { (k, v) ->
                                    val isSensitive = k.equals("Authorization", ignoreCase = true) ||
                                        k.contains("token", ignoreCase = true) ||
                                        k.contains("secret", ignoreCase = true) ||
                                        k.contains("key", ignoreCase = true)
                                    put(k, if (isSensitive) "\${${srv.id.uppercase(Locale.US)}_TOKEN}" else v)
                                }
                            })
                        }
                        put("loadingMode", srv.loadingMode.name)
                        put("skillPack", srv.skillPack.id)
                    })
                }
            })
        }
        return prettyJson.encodeToString(rootObj)
    }

    val sampleTemplateJson: String = """
        {
          "mcpServers": {
            "context7": {
              "url": "https://mcp.context7.com/mcp",
              "loadingMode": "ALWAYS_ON"
            },
            "cloudflare": {
              "url": "https://docs.mcp.cloudflare.com/mcp",
              "loadingMode": "ON_DEMAND"
            },
            "blender": {
              "command": "uvx",
              "args": ["mcp-for-blender"],
              "bridgeUrl": "http://10.0.2.2:3101/mcp"
            }
          }
        }
    """.trimIndent()
}

/**
 * Real on-device file workspace sandbox scoped strictly inside app filesDir/aurora/agent_workspace.
 * Supports reading, writing, patching, listing, and bundling runnable HTML/CSS/JS/Three.js previews.
 */
class AuroraCodingWorkspace(private val rootDir: File) {

    init {
        if (!rootDir.exists()) {
            rootDir.mkdirs()
        }
    }

    private fun resolveSafe(relativePath: String): Result<File> = runCatching {
        val cleaned = relativePath.trim()
            .replace('\\', '/')
            .removePrefix("/")
        require(cleaned.isNotEmpty()) { "File path cannot be empty." }
        require(!cleaned.contains('\u0000')) { "Invalid path characters." }
        val rootCanonical = rootDir.canonicalFile
        val target = File(rootCanonical, cleaned).canonicalFile
        val rootPath = rootCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        require(target.path.startsWith(rootPath)) {
            "Path escapes workspace sandbox: $relativePath"
        }
        target
    }

    fun listFiles(subPath: String = ""): List<WorkspaceFileEntry> {
        val baseDir = if (subPath.isBlank()) rootDir else resolveSafe(subPath).getOrNull() ?: return emptyList()
        if (!baseDir.exists()) return emptyList()
        val rootPath = rootDir.canonicalFile.path
        return baseDir.walkTopDown()
            .filter { it.isFile }
            .take(100)
            .map { file ->
                val rel = file.canonicalFile.path
                    .removePrefix(rootPath)
                    .removePrefix(File.separator)
                    .replace('\\', '/')
                WorkspaceFileEntry(
                    path = rel,
                    sizeBytes = file.length(),
                    updatedAtMillis = file.lastModified()
                )
            }
            .sortedBy { it.path }
            .toList()
    }

    fun readFile(relativePath: String): Result<String> = runCatching {
        val file = resolveSafe(relativePath).getOrThrow()
        require(file.exists() && file.isFile) { "File not found: $relativePath" }
        val raw = file.readText(Charsets.UTF_8)
        if (raw.length > 24_000) raw.take(24_000) + "\n... [truncated]" else raw
    }

    fun writeFile(relativePath: String, content: String): Result<WorkspaceFileEntry> = runCatching {
        val file = resolveSafe(relativePath).getOrThrow()
        file.parentFile?.mkdirs()
        file.writeText(content, Charsets.UTF_8)
        val rootPath = rootDir.canonicalFile.path
        val rel = file.canonicalFile.path.removePrefix(rootPath).removePrefix(File.separator).replace('\\', '/')
        WorkspaceFileEntry(rel, file.length(), file.lastModified())
    }

    fun patchFile(relativePath: String, findText: String, replaceText: String): Result<WorkspaceFileEntry> = runCatching {
        val file = resolveSafe(relativePath).getOrThrow()
        require(file.exists() && file.isFile) { "File not found: $relativePath" }
        require(findText.isNotEmpty()) { "findText cannot be empty." }
        val existing = file.readText(Charsets.UTF_8)
        require(existing.contains(findText)) { "Target snippet not found in $relativePath" }
        val updated = existing.replaceFirst(findText, replaceText)
        file.writeText(updated, Charsets.UTF_8)
        val rootPath = rootDir.canonicalFile.path
        val rel = file.canonicalFile.path.removePrefix(rootPath).removePrefix(File.separator).replace('\\', '/')
        WorkspaceFileEntry(rel, file.length(), file.lastModified())
    }

    fun deleteFile(relativePath: String): Result<Boolean> = runCatching {
        val file = resolveSafe(relativePath).getOrThrow()
        if (file.exists() && file.isFile) file.delete() else false
    }

    fun buildTreeSummary(maxFiles: Int = 20): String {
        val files = listFiles().take(maxFiles)
        if (files.isEmpty()) return "(Workspace is currently empty)"
        return files.joinToString("\n") { "- ${it.path} (${it.sizeBytes} bytes)" }
    }

    fun readFileContentForBundle(relativePath: String): String? = resolveSafe(relativePath).getOrNull()
        ?.takeIf { it.exists() && it.isFile }
        ?.readText(Charsets.UTF_8)

    fun collectPreviewBundle(
        title: String,
        entryFile: String = "index.html",
        referencedPaths: List<String> = emptyList()
    ): WorkspacePreviewBundle {
        val allEntries = listFiles()
        val chosenEntry = when {
            readFileContentForBundle(entryFile) != null -> entryFile
            allEntries.any { it.path.endsWith(".html", ignoreCase = true) } ->
                allEntries.first { it.path.endsWith(".html", ignoreCase = true) }.path
            else -> entryFile
        }
        val rawEntry = readFileContentForBundle(chosenEntry)
        val finalHtml = if (rawEntry != null && chosenEntry.endsWith(".html", ignoreCase = true)) {
            inlineLocalAssets(rawEntry, referencedPaths.ifEmpty { allEntries.map { it.path } })
        } else if (rawEntry != null) {
            wrapCodePreviewHtml(title, chosenEntry, rawEntry)
        } else {
            wrapCodePreviewHtml(
                title,
                chosenEntry,
                allEntries.joinToString("\n") { "// ${it.path} (${it.sizeBytes} bytes)" }
                    .ifBlank { "// Ready in AURORA Coding Workspace" }
            )
        }
        return WorkspacePreviewBundle(
            title = title.ifBlank { chosenEntry },
            entryFile = chosenEntry,
            html = finalHtml,
            fileCount = allEntries.size
        )
    }

    private fun inlineLocalAssets(html: String, candidatePaths: List<String>): String {
        var result = html
        val cssParts = mutableListOf<String>()
        val jsParts = mutableListOf<String>()
        candidatePaths.forEach { path ->
            if (path.endsWith(".css", ignoreCase = true) && !result.contains("<style", ignoreCase = true)) {
                readFileContentForBundle(path)?.let { cssParts.add(it) }
            } else if (path.endsWith(".js", ignoreCase = true) && !result.contains(path)) {
                readFileContentForBundle(path)?.let { jsParts.add(it) }
            }
        }
        // Replace <link rel="stylesheet" href="..."> and <script src="..."> for local workspace files
        candidatePaths.forEach { path ->
            val fileName = path.substringAfterLast('/')
            if (path.endsWith(".css", ignoreCase = true)) {
                val css = readFileContentForBundle(path)
                if (css != null) {
                    val linkRegex = Regex("""<link[^>]*href=["'](?:\./)?(?:${Regex.escape(path)}|${Regex.escape(fileName)})["'][^>]*>""", RegexOption.IGNORE_CASE)
                    if (linkRegex.containsMatchIn(result)) {
                        result = result.replace(linkRegex, "<style>\n$css\n</style>")
                    }
                }
            } else if (path.endsWith(".js", ignoreCase = true)) {
                val js = readFileContentForBundle(path)
                if (js != null) {
                    val scriptRegex = Regex("""<script[^>]*src=["'](?:\./)?(?:${Regex.escape(path)}|${Regex.escape(fileName)})["'][^>]*>\s*</script>""", RegexOption.IGNORE_CASE)
                    if (scriptRegex.containsMatchIn(result)) {
                        result = result.replace(scriptRegex, "<script>\n$js\n</script>")
                    }
                }
            }
        }
        if (cssParts.isNotEmpty()) {
            val styleTag = "<style>\n${cssParts.joinToString("\n")}\n</style>"
            result = if (result.contains("</head>", ignoreCase = true)) {
                result.replace("</head>", "$styleTag\n</head>", ignoreCase = true)
            } else "$styleTag\n$result"
        }
        if (jsParts.isNotEmpty()) {
            val scriptTag = "<script>\n${jsParts.joinToString("\n")}\n</script>"
            result = if (result.contains("</body>", ignoreCase = true)) {
                result.replace("</body>", "$scriptTag\n</body>", ignoreCase = true)
            } else "$result\n$scriptTag"
        }
        return result
    }

    private fun wrapCodePreviewHtml(title: String, fileName: String, code: String): String {
        val escaped = code
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return """
            <!doctype html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width,initial-scale=1"/>
            <style>
              body{margin:0;padding:16px;background:#0b1120;color:#e2e8f0;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:12px;line-height:1.55;}
              .hdr{display:flex;justify-content:space-between;align-items:center;padding:8px 12px;margin-bottom:12px;border-radius:10px;background:#1e293b;color:#38bdf8;font-weight:600;}
              pre{margin:0;white-space:pre-wrap;word-break:break-word;background:#0f172a;padding:14px;border-radius:12px;border:1px solid rgba(148,163,184,0.2);}
            </style>
            </head>
            <body>
              <div class="hdr"><span>${title.replace("<", "&lt;")}</span><span>${fileName.replace("<", "&lt;")}</span></div>
              <pre><code>$escaped</code></pre>
            </body>
            </html>
        """.trimIndent()
    }
}
