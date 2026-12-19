package com.example.data.mcp

import com.example.BuildConfig

private const val OPTIONAL_EMPTY_SENTINEL = "__AURORA_OPTIONAL_EMPTY__"

/**
 * Resolves optional MCP connector tokens configured via the AI Studio Secrets panel
 * (injected through the Secrets Gradle Plugin into BuildConfig).
 * Never exposes token strings to UI labels, logs, or exported configs.
 */
object AuroraMcpSecrets {

    internal fun sanitize(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean == OPTIONAL_EMPTY_SENTINEL || clean.startsWith("MY_")) {
            return null
        }
        return clean.removePrefix("Bearer ").removePrefix("bearer ").trim().takeIf { it.isNotEmpty() }
    }

    internal fun sanitizeBackendUrl(raw: String?): String? {
        val clean = raw?.trim()?.trimEnd('/').orEmpty()
        if (clean.isEmpty() || clean == OPTIONAL_EMPTY_SENTINEL || clean.startsWith("MY_")) {
            return null
        }
        return if (McpOAuthDiscoveryParser.isSafeEndpointUrl(clean, allowLocalHttp = true)) clean else null
    }

    fun backendBaseUrl(): String? = sanitizeBackendUrl(BuildConfig.MCP_OAUTH_BACKEND_URL)

    fun hasBackendProxy(): Boolean = backendBaseUrl() != null

    fun resolveTokenForPreset(presetId: String): String? = when (presetId) {
        "preset_cloudflare_api" -> sanitize(BuildConfig.CLOUDFLARE_MCP_TOKEN)
        "preset_github" -> sanitize(BuildConfig.GITHUB_MCP_TOKEN)
        "preset_linear" -> sanitize(BuildConfig.LINEAR_MCP_TOKEN)
        "preset_notion" -> sanitize(BuildConfig.NOTION_MCP_TOKEN)
        "preset_vercel" -> sanitize(BuildConfig.VERCEL_MCP_TOKEN)
        "preset_supabase" -> sanitize(BuildConfig.SUPABASE_MCP_TOKEN)
        else -> null
    }

    fun hasConfiguredToken(presetId: String): Boolean = resolveTokenForPreset(presetId) != null

    fun configuredPresetIds(): Set<String> = listOf(
        "preset_cloudflare_api",
        "preset_github",
        "preset_linear",
        "preset_notion",
        "preset_vercel",
        "preset_supabase"
    ).filterTo(linkedSetOf()) { hasConfiguredToken(it) }
}
