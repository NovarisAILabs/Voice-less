package com.example.data.mcp

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.assistant.DeviceActionController
import com.example.data.realtime.RealTimeCardDataRepository
import com.example.data.search.RealSearchAndMapRepository
import com.example.data.weather.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "AuroraMcpClient"
private const val MCP_PROTOCOL_VERSION = "2025-03-26"
private const val MAX_RESPONSE_BYTES = 32_768
private const val MAX_TOOL_OUTPUT_CHARS = 3_000

data class McpToolSpec(
    val name: String,
    val description: String,
    val serverId: String,
    val inputSummary: String = ""
)

enum class McpConnectionState {
    IDLE,
    TESTING,
    CONNECTED,
    ERROR
}

data class McpServerRecord(
    val id: String,
    val name: String,
    val endpointUrl: String,
    val isBuiltIn: Boolean = false,
    val enabled: Boolean = true,
    val status: McpConnectionState = McpConnectionState.IDLE,
    val latencyMs: Long = 0L,
    val lastError: String? = null,
    val tools: List<McpToolSpec> = emptyList(),
    val sessionId: String? = null,
    val skillPack: AgentSkillPack = AgentSkillPack.CORE_DOCS,
    val loadingMode: McpLoadingMode = McpLoadingMode.ALWAYS_ON,
    val headers: Map<String, String> = emptyMap(),
    val stdioCommand: String = ""
)

sealed interface McpConnectOutcome {
    data class Connected(val record: McpServerRecord) : McpConnectOutcome
    data class OAuthBrowserRequired(
        val serverId: String,
        val serverName: String,
        val authorizationUrl: String
    ) : McpConnectOutcome
    data class ManualAuthRequired(
        val serverId: String,
        val serverName: String,
        val endpointUrl: String,
        val skillPack: AgentSkillPack,
        val loadingMode: McpLoadingMode,
        val stdioCommand: String,
        val reason: String,
        val signInAssistUrl: String?
    ) : McpConnectOutcome
    data class Failed(val message: String, val record: McpServerRecord? = null) : McpConnectOutcome
}

private class McpHttpAuthException(
    val httpCode: Int,
    val wwwAuthenticate: String?,
    message: String
) : IOException(message)

/**
 * Real Model Context Protocol (MCP) Streamable HTTP JSON-RPC 2.0 client plus built-in
 * keyless Jarvis tool connectors, OAuth 2.1 + PKCE sign-in flow, standard `mcpServers` JSON config
 * import/export, dynamic skill-based tool filtering, and on-device Coding Workspace sandbox.
 */
class AuroraMcpClient(
    context: Context,
    private val weatherRepository: WeatherRepository,
    private val searchAndMapRepository: RealSearchAndMapRepository,
    private val realTimeCardDataRepository: RealTimeCardDataRepository,
    private val deviceActionController: DeviceActionController
) {
    private val registryFile = File(context.applicationContext.filesDir, "aurora_mcp_servers.json")
    val workspace = AuroraCodingWorkspace(File(context.applicationContext.filesDir, "aurora/agent_workspace"))
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val rpcId = AtomicInteger(1)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    val oauthManager = AuroraMcpOAuthManager(
        storeFile = File(context.applicationContext.filesDir, "aurora_mcp_oauth.json"),
        httpClient = httpClient
    )

    val backendProxy = AuroraMcpBackendProxyClient(httpClient = httpClient)

    private val _servers = MutableStateFlow<List<McpServerRecord>>(emptyList())
    val servers: StateFlow<List<McpServerRecord>> = _servers.asStateFlow()

    init {
        loadCustomServers()
    }

    fun getBuiltInTools(): List<McpToolSpec> = listOf(
        McpToolSpec("workspaceListFiles", "List files inside AURORA's sandboxed coding workspace.", "builtin_workspace"),
        McpToolSpec("workspaceReadFile", "Read source code or docs from the coding workspace.", "builtin_workspace"),
        McpToolSpec("workspaceWriteFile", "Create or update HTML, JS, Three.js, Python, Kotlin, or Cloudflare Worker files.", "builtin_workspace"),
        McpToolSpec("workspacePatchFile", "Apply targeted find/replace edits to existing workspace files.", "builtin_workspace"),
        McpToolSpec("openCodePreview", "Launch interactive web app or Three.js 3D scene live in Canvas Drawer.", "builtin_workspace"),
        McpToolSpec("generateSlidesDeck", "Slides Agent: synthesize a multi-slide presentation deck with PPTX/PDF export.", "builtin_slides"),
        McpToolSpec("getSystemDiagnostics", "Live battery, network, volume, torch, storage, and OS telemetry.", "builtin_device"),
        McpToolSpec("getLiveWeather", "Live weather conditions, humidity, wind, and air quality for any city.", "builtin_weather"),
        McpToolSpec("getWorldTime", "Accurate local date and time for any city or IANA timezone.", "builtin_time"),
        McpToolSpec("getMarketQuote", "Real-time crypto, stock, or FX market quote.", "builtin_markets"),
        McpToolSpec("searchLiveWeb", "On-demand web and knowledge lookup with citations.", "builtin_search"),
        McpToolSpec("executePhoneControl", "Control flashlight, volume, media, timers, alarms, settings, and apps.", "builtin_device"),
        McpToolSpec("scheduleCallReminder", "Schedule an incoming voice call reminder on the device.", "builtin_device")
    )

    fun getAllConnectedRemoteTools(): List<McpToolSpec> =
        _servers.value
            .filter { it.enabled && it.status == McpConnectionState.CONNECTED }
            .flatMap { it.tools }

    fun getDynamicConnectedRemoteTools(activePacks: Set<AgentSkillPack>): List<McpToolSpec> =
        _servers.value
            .filter { srv ->
                srv.enabled &&
                    srv.status == McpConnectionState.CONNECTED &&
                    (srv.loadingMode == McpLoadingMode.ALWAYS_ON || srv.skillPack in activePacks)
            }
            .flatMap { it.tools }

    fun hasEnabledRemoteTools(): Boolean = getAllConnectedRemoteTools().isNotEmpty()

    fun hasEnabledRemoteToolsFor(activePacks: Set<AgentSkillPack>): Boolean =
        getDynamicConnectedRemoteTools(activePacks).isNotEmpty()

    fun buildRemoteToolsContextSummary(): String =
        buildDynamicRemoteToolsContextSummary(AgentSkillPack.entries.toSet())

    fun buildDynamicRemoteToolsContextSummary(activePacks: Set<AgentSkillPack>): String {
        val eligibleServers = _servers.value.filter { srv ->
            srv.enabled &&
                srv.status == McpConnectionState.CONNECTED &&
                (srv.loadingMode == McpLoadingMode.ALWAYS_ON || srv.skillPack in activePacks)
        }
        val activeTools = eligibleServers.flatMap { it.tools }
        if (activeTools.isEmpty()) return ""
        val serverSummary = eligibleServers.joinToString(", ") { "${it.name} (${it.loadingMode.label})" }
        val lines = activeTools.take(24).joinToString("\n") { t ->
            val argsHint = if (t.inputSummary.isNotBlank()) " args: ${t.inputSummary}" else ""
            "- serverId='${t.serverId}' toolName='${t.name}': ${t.description}$argsHint"
        }
        return "\n\n[CONNECTED REMOTE MCP TOOLS — Dynamically Loaded: $serverSummary — invoke via callMcpTool(serverId, toolName, argumentsJson)]\n$lines"
    }

    fun validateEndpointUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val isLocal = host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
        if (scheme == "https") return trimmed
        if (scheme == "http" && isLocal) return trimmed
        return null
    }

    suspend fun connectPreset(
        preset: EssentialMcpPreset,
        customUrl: String? = null,
        bearerToken: String? = null
    ): Result<McpServerRecord> {
        val url = customUrl?.trim()?.takeIf { it.isNotEmpty() } ?: preset.defaultUrl
        val existingId = _servers.value.find {
            it.id == preset.id || it.name.equals(preset.name, ignoreCase = true)
        }?.id ?: preset.id
        val headers = if (!bearerToken.isNullOrBlank()) {
            oauthManager.saveManualToken(existingId, bearerToken)
            val cleanTok = bearerToken.trim()
            val value = if (cleanTok.startsWith("Bearer ", ignoreCase = true)) cleanTok else "Bearer $cleanTok"
            mapOf("Authorization" to value)
        } else {
            emptyMap()
        }
        return connectAndRegisterServer(
            name = preset.name,
            rawUrl = url,
            existingId = existingId,
            skillPack = preset.skillPack,
            loadingMode = preset.defaultLoadingMode,
            headers = headers,
            stdioCommand = preset.stdioCommandHint
        )
    }

    suspend fun connectPresetSmart(
        preset: EssentialMcpPreset,
        customUrl: String? = null,
        bearerToken: String? = null
    ): McpConnectOutcome {
        val url = customUrl?.trim()?.takeIf { it.isNotEmpty() } ?: preset.defaultUrl
        val existingId = _servers.value.find {
            it.id == preset.id || it.name.equals(preset.name, ignoreCase = true)
        }?.id ?: preset.id
        val headers = if (!bearerToken.isNullOrBlank()) {
            oauthManager.saveManualToken(existingId, bearerToken)
            val cleanTok = bearerToken.trim()
            val value = if (cleanTok.startsWith("Bearer ", ignoreCase = true)) cleanTok else "Bearer $cleanTok"
            mapOf("Authorization" to value)
        } else {
            emptyMap()
        }
        return connectServerSmart(
            name = preset.name,
            rawUrl = url,
            existingId = existingId,
            skillPack = preset.skillPack,
            loadingMode = preset.defaultLoadingMode,
            headers = headers,
            stdioCommand = preset.stdioCommandHint,
            signInAssistUrl = preset.signInAssistUrl
        )
    }

    suspend fun connectServerSmart(
        name: String,
        rawUrl: String,
        existingId: String? = null,
        skillPack: AgentSkillPack? = null,
        loadingMode: McpLoadingMode? = null,
        headers: Map<String, String> = emptyMap(),
        stdioCommand: String = "",
        signInAssistUrl: String? = null
    ): McpConnectOutcome {
        val cleanName = name.trim().take(80).ifBlank { "Custom MCP Server" }
        val resolvedSkill = skillPack ?: AuroraAgentToolRouter.inferSkillPackForName(cleanName, "$rawUrl $stdioCommand")
        val resolvedLoading = loadingMode ?: if (
            resolvedSkill == AgentSkillPack.CORE_DOCS || resolvedSkill == AgentSkillPack.CODING_WORKSPACE
        ) McpLoadingMode.ALWAYS_ON else McpLoadingMode.ON_DEMAND
        val serverId = existingId ?: "mcp_${System.currentTimeMillis()}"

        val validUrl = validateEndpointUrl(rawUrl)
            ?: return McpConnectOutcome.Failed("Use a valid HTTPS MCP endpoint URL (HTTP allowed only for localhost / 10.0.2.2).")

        // Backend-managed OAuth providers (e.g., GitHub): end users only sign in via browser
        val backendProvider = backendProxy.providerKeyForServerId(serverId)
        val hasLocalOverride = headers.keys.any { it.equals("Authorization", ignoreCase = true) } ||
            oauthManager.hasStoredTokens(serverId) ||
            AuroraMcpSecrets.hasConfiguredToken(serverId)
        if (backendProvider != null && !hasLocalOverride) {
            if (!backendProxy.isConfigured()) {
                val preset = EssentialMcpCatalog.findByIdOrName(serverId, cleanName)
                val failedRec = McpServerRecord(
                    id = serverId,
                    name = cleanName,
                    endpointUrl = validUrl,
                    enabled = true,
                    status = McpConnectionState.ERROR,
                    lastError = "GitHub sign-in is not yet enabled on the server.",
                    skillPack = preset?.skillPack ?: resolvedSkill,
                    loadingMode = resolvedLoading,
                    stdioCommand = stdioCommand
                )
                upsertServer(failedRec)
                saveCustomServers()
                return McpConnectOutcome.Failed(
                    message = "GitHub sign-in is not yet enabled on the server. Set MCP_OAUTH_BACKEND_URL in the Secrets panel to activate one-tap GitHub login.",
                    record = failedRec
                )
            }
            val startMs = System.currentTimeMillis()
            val statusList = backendProxy.fetchConnectionStatuses().getOrNull().orEmpty()
            val alreadyConnected = statusList.any { it.provider.equals(backendProvider, ignoreCase = true) && it.connected }
            if (alreadyConnected) {
                val toolsRes = backendProxy.listToolsViaProxy(serverId, backendProvider)
                if (toolsRes.isSuccess) {
                    val rec = McpServerRecord(
                        id = serverId,
                        name = cleanName,
                        endpointUrl = validUrl,
                        enabled = true,
                        status = McpConnectionState.CONNECTED,
                        latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                        tools = toolsRes.getOrThrow(),
                        skillPack = resolvedSkill,
                        loadingMode = resolvedLoading,
                        stdioCommand = stdioCommand
                    )
                    upsertServer(rec)
                    saveCustomServers()
                    return McpConnectOutcome.Connected(rec)
                }
            }
            val authUrlRes = backendProxy.startGithubConnect()
            return authUrlRes.fold(
                onSuccess = { authUrl ->
                    upsertServer(
                        McpServerRecord(
                            id = serverId,
                            name = cleanName,
                            endpointUrl = validUrl,
                            enabled = true,
                            status = McpConnectionState.TESTING,
                            lastError = "Complete GitHub sign-in in your browser...",
                            skillPack = resolvedSkill,
                            loadingMode = resolvedLoading,
                            stdioCommand = stdioCommand
                        )
                    )
                    saveCustomServers()
                    McpConnectOutcome.OAuthBrowserRequired(
                        serverId = serverId,
                        serverName = cleanName,
                        authorizationUrl = authUrl
                    )
                },
                onFailure = { err ->
                    val failedRec = McpServerRecord(
                        id = serverId,
                        name = cleanName,
                        endpointUrl = validUrl,
                        enabled = true,
                        status = McpConnectionState.ERROR,
                        lastError = err.message?.take(140),
                        skillPack = resolvedSkill,
                        loadingMode = resolvedLoading,
                        stdioCommand = stdioCommand
                    )
                    upsertServer(failedRec)
                    saveCustomServers()
                    McpConnectOutcome.Failed(err.message ?: "Unable to start GitHub sign-in.", failedRec)
                }
            )
        }

        // Inject stored OAuth/manual bearer token or optional Secrets panel BuildConfig token
        val mergedHeaders = headers.toMutableMap()
        if (!mergedHeaders.keys.any { it.equals("Authorization", ignoreCase = true) }) {
            val storedBundle = oauthManager.getTokenBundle(serverId)
            if (storedBundle != null && storedBundle.accessToken.isNotBlank()) {
                mergedHeaders["Authorization"] = "${storedBundle.tokenType} ${storedBundle.accessToken}"
            } else {
                AuroraMcpSecrets.resolveTokenForPreset(serverId)?.let { preconfiguredToken ->
                    mergedHeaders["Authorization"] = "Bearer $preconfiguredToken"
                }
            }
        }

        val firstAttempt = connectAndRegisterServer(
            name = cleanName,
            rawUrl = validUrl,
            existingId = serverId,
            skillPack = resolvedSkill,
            loadingMode = resolvedLoading,
            headers = mergedHeaders,
            stdioCommand = stdioCommand
        )
        if (firstAttempt.isSuccess) {
            return McpConnectOutcome.Connected(firstAttempt.getOrThrow())
        }

        val failure = firstAttempt.exceptionOrNull()
        val authErr = generateSequence(failure) { it.cause }
            .filterIsInstance<McpHttpAuthException>()
            .firstOrNull()
        if (authErr == null) {
            val rec = _servers.value.find { it.id == serverId }
            return McpConnectOutcome.Failed(failure?.message ?: "Unable to connect to $cleanName", rec)
        }

        // Try refresh token once if we had one
        val refreshed = oauthManager.refreshAccessToken(serverId).getOrNull()
        if (refreshed != null) {
            mergedHeaders["Authorization"] = "${refreshed.tokenType} ${refreshed.accessToken}"
            val retryResult = connectAndRegisterServer(
                name = cleanName,
                rawUrl = validUrl,
                existingId = serverId,
                skillPack = resolvedSkill,
                loadingMode = resolvedLoading,
                headers = mergedHeaders,
                stdioCommand = stdioCommand
            )
            if (retryResult.isSuccess) {
                return McpConnectOutcome.Connected(retryResult.getOrThrow())
            }
        }

        // Start full MCP OAuth 2.1 Discovery + Dynamic Client Registration + PKCE flow
        val oauthStart = oauthManager.startOAuthFlow(
            serverId = serverId,
            serverName = cleanName,
            mcpEndpointUrl = validUrl,
            skillPack = resolvedSkill,
            loadingMode = resolvedLoading,
            stdioCommand = stdioCommand,
            wwwAuthenticateHeader = authErr.wwwAuthenticate,
            signInAssistUrl = signInAssistUrl
        )
        return when (oauthStart) {
            is McpOAuthStartResult.LaunchBrowser -> {
                upsertServer(
                    McpServerRecord(
                        id = serverId,
                        name = cleanName,
                        endpointUrl = validUrl,
                        enabled = true,
                        status = McpConnectionState.TESTING,
                        lastError = "Complete sign-in in your browser...",
                        skillPack = resolvedSkill,
                        loadingMode = resolvedLoading,
                        headers = mergedHeaders,
                        stdioCommand = stdioCommand
                    )
                )
                saveCustomServers()
                McpConnectOutcome.OAuthBrowserRequired(
                    serverId = serverId,
                    serverName = cleanName,
                    authorizationUrl = oauthStart.authorizationUrl
                )
            }
            is McpOAuthStartResult.NeedsManualTokenAssist -> {
                McpConnectOutcome.ManualAuthRequired(
                    serverId = serverId,
                    serverName = cleanName,
                    endpointUrl = validUrl,
                    skillPack = resolvedSkill,
                    loadingMode = resolvedLoading,
                    stdioCommand = stdioCommand,
                    reason = oauthStart.reason,
                    signInAssistUrl = oauthStart.signInAssistUrl
                )
            }
        }
    }

    suspend fun completeOAuthCallback(callbackUriString: String): McpConnectOutcome {
        val backendCb = AuroraMcpBackendProxyClient.parseBackendCallback(callbackUriString)
        if (backendCb.isBackendCallback) {
            val providerKey = backendCb.provider.orEmpty()
            val serverId = backendProxy.serverIdForProviderKey(providerKey)
            val preset = EssentialMcpCatalog.findByIdOrName(serverId, providerKey)
            val serverName = preset?.name ?: providerKey.replaceFirstChar { it.uppercase() }
            val endpointUrl = preset?.defaultUrl ?: "https://api.githubcopilot.com/mcp/"
            if (!backendCb.error.isNullOrBlank() || backendCb.status != "connected") {
                return McpConnectOutcome.Failed(
                    backendCb.error ?: "$serverName sign-in was cancelled."
                )
            }
            val startMs = System.currentTimeMillis()
            val toolsRes = backendProxy.listToolsViaProxy(serverId, providerKey)
            return toolsRes.fold(
                onSuccess = { tools ->
                    val rec = McpServerRecord(
                        id = serverId,
                        name = serverName,
                        endpointUrl = endpointUrl,
                        enabled = true,
                        status = McpConnectionState.CONNECTED,
                        latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                        tools = tools,
                        skillPack = preset?.skillPack ?: AgentSkillPack.GITHUB_VCS,
                        loadingMode = preset?.defaultLoadingMode ?: McpLoadingMode.ON_DEMAND,
                        stdioCommand = preset?.stdioCommandHint.orEmpty()
                    )
                    upsertServer(rec)
                    saveCustomServers()
                    McpConnectOutcome.Connected(rec)
                },
                onFailure = { err ->
                    val failedRec = McpServerRecord(
                        id = serverId,
                        name = serverName,
                        endpointUrl = endpointUrl,
                        enabled = true,
                        status = McpConnectionState.ERROR,
                        lastError = err.message?.take(140),
                        skillPack = preset?.skillPack ?: AgentSkillPack.GITHUB_VCS,
                        loadingMode = preset?.defaultLoadingMode ?: McpLoadingMode.ON_DEMAND
                    )
                    upsertServer(failedRec)
                    saveCustomServers()
                    McpConnectOutcome.Failed(
                        err.message ?: "Signed in to $serverName, but loading tools failed.",
                        failedRec
                    )
                }
            )
        }

        val completed = oauthManager.completeOAuthCallback(callbackUriString).getOrElse { err ->
            return McpConnectOutcome.Failed(err.message ?: "OAuth sign-in did not complete.")
        }
        val headers = mapOf(
            "Authorization" to "${completed.tokens.tokenType} ${completed.tokens.accessToken}"
        )
        val connResult = connectAndRegisterServer(
            name = completed.serverName,
            rawUrl = completed.mcpEndpointUrl,
            existingId = completed.serverId,
            skillPack = completed.skillPack,
            loadingMode = completed.loadingMode,
            headers = headers,
            stdioCommand = completed.stdioCommand
        )
        return connResult.fold(
            onSuccess = { McpConnectOutcome.Connected(it) },
            onFailure = { err ->
                McpConnectOutcome.Failed(
                    message = err.message ?: "Signed in, but MCP handshake failed.",
                    record = _servers.value.find { it.id == completed.serverId }
                )
            }
        )
    }

    suspend fun syncBackendConnectionStatuses() {
        if (!backendProxy.isConfigured()) return
        val statuses = backendProxy.fetchConnectionStatuses().getOrNull() ?: return
        statuses.forEach { st ->
            if (!st.connected) return@forEach
            val serverId = backendProxy.serverIdForProviderKey(st.provider)
            val existing = _servers.value.find { it.id == serverId }
            if (existing?.status == McpConnectionState.CONNECTED && existing.tools.isNotEmpty()) return@forEach
            val preset = EssentialMcpCatalog.findByIdOrName(serverId, st.provider) ?: return@forEach
            val tools = backendProxy.listToolsViaProxy(serverId, st.provider).getOrNull().orEmpty()
            upsertServer(
                McpServerRecord(
                    id = serverId,
                    name = preset.name,
                    endpointUrl = preset.defaultUrl,
                    enabled = existing?.enabled ?: true,
                    status = McpConnectionState.CONNECTED,
                    tools = tools,
                    skillPack = preset.skillPack,
                    loadingMode = existing?.loadingMode ?: preset.defaultLoadingMode,
                    stdioCommand = preset.stdioCommandHint
                )
            )
            saveCustomServers()
        }
    }

    suspend fun disconnectBackendServerIfNeeded(serverId: String) {
        val provider = backendProxy.providerKeyForServerId(serverId) ?: return
        if (backendProxy.isConfigured()) {
            backendProxy.disconnectProvider(provider)
        }
    }

    suspend fun completeManualTokenSignIn(
        serverId: String,
        serverName: String,
        endpointUrl: String,
        token: String,
        skillPack: AgentSkillPack,
        loadingMode: McpLoadingMode,
        stdioCommand: String = ""
    ): McpConnectOutcome {
        val cleanTok = token.trim()
        if (cleanTok.isEmpty()) {
            return McpConnectOutcome.Failed("Enter a valid access token to connect $serverName.")
        }
        oauthManager.saveManualToken(serverId, cleanTok)
        val authVal = if (cleanTok.startsWith("Bearer ", ignoreCase = true)) cleanTok else "Bearer $cleanTok"
        val res = connectAndRegisterServer(
            name = serverName,
            rawUrl = endpointUrl,
            existingId = serverId,
            skillPack = skillPack,
            loadingMode = loadingMode,
            headers = mapOf("Authorization" to authVal),
            stdioCommand = stdioCommand
        )
        return res.fold(
            onSuccess = { McpConnectOutcome.Connected(it) },
            onFailure = { err ->
                McpConnectOutcome.Failed(
                    message = err.message ?: "Unable to connect to $serverName",
                    record = _servers.value.find { it.id == serverId }
                )
            }
        )
    }

    suspend fun importMcpServersJson(rawJson: String): Result<List<McpServerRecord>> {
        val parsed = McpConfigCodec.parseMcpServersJson(rawJson).getOrElse {
            return Result.failure(it)
        }
        val updated = mutableListOf<McpServerRecord>()
        for (cfg in parsed) {
            val existing = _servers.value.find { it.name.equals(cfg.name, ignoreCase = true) }
            val cmdLine = listOfNotNull(cfg.command, cfg.args.joinToString(" ").takeIf { it.isNotBlank() })
                .joinToString(" ")
            if (!cfg.endpointUrl.isNullOrBlank()) {
                val res = connectAndRegisterServer(
                    name = cfg.name,
                    rawUrl = cfg.endpointUrl,
                    existingId = existing?.id,
                    skillPack = cfg.skillPack,
                    loadingMode = cfg.loadingMode,
                    headers = cfg.headers,
                    stdioCommand = cmdLine
                )
                res.getOrNull()?.let { updated.add(it) }
                    ?: _servers.value.find { it.name.equals(cfg.name, ignoreCase = true) }?.let { updated.add(it) }
            } else {
                val serverId = existing?.id ?: "mcp_${System.currentTimeMillis()}_${cfg.name.hashCode().toUInt()}"
                val bridgeRecord = McpServerRecord(
                    id = serverId,
                    name = cfg.name,
                    endpointUrl = "stdio://${cfg.name}",
                    enabled = true,
                    status = McpConnectionState.ERROR,
                    lastError = "Stdio server ($cmdLine) requires a Streamable HTTP bridge URL on desktop/host.",
                    tools = emptyList(),
                    skillPack = cfg.skillPack,
                    loadingMode = cfg.loadingMode,
                    headers = cfg.headers,
                    stdioCommand = cmdLine
                )
                upsertServer(bridgeRecord)
                saveCustomServers()
                updated.add(bridgeRecord)
            }
        }
        return Result.success(updated)
    }

    fun exportMcpServersJson(): String = McpConfigCodec.exportMcpServersJson(_servers.value)

    suspend fun connectAndRegisterServer(
        name: String,
        rawUrl: String,
        existingId: String? = null,
        skillPack: AgentSkillPack? = null,
        loadingMode: McpLoadingMode? = null,
        headers: Map<String, String> = emptyMap(),
        stdioCommand: String = ""
    ): Result<McpServerRecord> = withContext(Dispatchers.IO) {
        val cleanName = name.trim().take(80).ifBlank { "Custom MCP Server" }
        val resolvedSkill = skillPack ?: AuroraAgentToolRouter.inferSkillPackForName(cleanName, "$rawUrl $stdioCommand")
        val resolvedLoading = loadingMode ?: if (
            resolvedSkill == AgentSkillPack.CORE_DOCS || resolvedSkill == AgentSkillPack.CODING_WORKSPACE
        ) McpLoadingMode.ALWAYS_ON else McpLoadingMode.ON_DEMAND

        val validUrl = validateEndpointUrl(rawUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Use a valid HTTPS MCP endpoint URL (HTTP allowed only for localhost / 10.0.2.2).")
            )

        val serverId = existingId ?: "mcp_${System.currentTimeMillis()}"
        val testingRecord = McpServerRecord(
            id = serverId,
            name = cleanName,
            endpointUrl = validUrl,
            enabled = true,
            status = McpConnectionState.TESTING,
            skillPack = resolvedSkill,
            loadingMode = resolvedLoading,
            headers = headers,
            stdioCommand = stdioCommand
        )
        upsertServer(testingRecord)

        val startMs = System.currentTimeMillis()
        try {
            val initResult = sendJsonRpc(
                url = validUrl,
                sessionId = null,
                headers = headers,
                method = "initialize",
                params = JSONObject().apply {
                    put("protocolVersion", MCP_PROTOCOL_VERSION)
                    put("capabilities", JSONObject())
                    put(
                        "clientInfo",
                        JSONObject().apply {
                            put("name", "AURORA-Android")
                            put("version", "2.1")
                        }
                    )
                }
            )
            val sessionId = initResult.sessionId

            runCatching {
                sendNotification(validUrl, sessionId, headers, "notifications/initialized")
            }

            val toolsResp = sendJsonRpc(
                url = validUrl,
                sessionId = sessionId,
                headers = headers,
                method = "tools/list",
                params = JSONObject()
            )
            val discovered = parseToolsList(serverId, toolsResp.json)
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

            val connected = McpServerRecord(
                id = serverId,
                name = cleanName,
                endpointUrl = validUrl,
                enabled = true,
                status = McpConnectionState.CONNECTED,
                latencyMs = latency,
                lastError = null,
                tools = discovered,
                sessionId = sessionId,
                skillPack = resolvedSkill,
                loadingMode = resolvedLoading,
                headers = headers,
                stdioCommand = stdioCommand
            )
            upsertServer(connected)
            saveCustomServers()
            Result.success(connected)
        } catch (authEx: McpHttpAuthException) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val errMsg = authEx.message ?: "Sign-in required (HTTP ${authEx.httpCode})"
            Log.w(TAG, "MCP server requires authorization ($validUrl): HTTP ${authEx.httpCode}")
            val failed = McpServerRecord(
                id = serverId,
                name = cleanName,
                endpointUrl = validUrl,
                enabled = true,
                status = McpConnectionState.ERROR,
                latencyMs = latency,
                lastError = errMsg,
                tools = emptyList(),
                skillPack = resolvedSkill,
                loadingMode = resolvedLoading,
                headers = headers,
                stdioCommand = stdioCommand
            )
            upsertServer(failed)
            saveCustomServers()
            Result.failure(authEx)
        } catch (e: Exception) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val errMsg = e.message?.take(140) ?: "Unable to reach MCP endpoint"
            Log.w(TAG, "MCP handshake failed for $validUrl: $errMsg")
            val failed = McpServerRecord(
                id = serverId,
                name = cleanName,
                endpointUrl = validUrl,
                enabled = true,
                status = McpConnectionState.ERROR,
                latencyMs = latency,
                lastError = errMsg,
                tools = emptyList(),
                skillPack = resolvedSkill,
                loadingMode = resolvedLoading,
                headers = headers,
                stdioCommand = stdioCommand
            )
            upsertServer(failed)
            saveCustomServers()
            Result.failure(IOException(errMsg, e))
        }
    }

    suspend fun testExistingServer(serverId: String): Result<McpServerRecord> {
        val current = _servers.value.find { it.id == serverId }
            ?: return Result.failure(IllegalArgumentException("Server not found"))
        val preset = EssentialMcpCatalog.findByIdOrName(current.id, current.name)
        return when (val outcome = connectServerSmart(
            name = current.name,
            rawUrl = current.endpointUrl,
            existingId = current.id,
            skillPack = current.skillPack,
            loadingMode = current.loadingMode,
            headers = current.headers,
            stdioCommand = current.stdioCommand,
            signInAssistUrl = preset?.signInAssistUrl
        )) {
            is McpConnectOutcome.Connected -> Result.success(outcome.record)
            is McpConnectOutcome.Failed -> Result.failure(IOException(outcome.message))
            is McpConnectOutcome.OAuthBrowserRequired ->
                Result.failure(IOException("Sign-in required in browser for ${outcome.serverName}"))
            is McpConnectOutcome.ManualAuthRequired ->
                Result.failure(IOException(outcome.reason))
        }
    }

    suspend fun testExistingServerSmart(serverId: String): McpConnectOutcome {
        val current = _servers.value.find { it.id == serverId }
            ?: return McpConnectOutcome.Failed("Server not found")
        val preset = EssentialMcpCatalog.findByIdOrName(current.id, current.name)
        return connectServerSmart(
            name = current.name,
            rawUrl = current.endpointUrl,
            existingId = current.id,
            skillPack = current.skillPack,
            loadingMode = current.loadingMode,
            headers = current.headers,
            stdioCommand = current.stdioCommand,
            signInAssistUrl = preset?.signInAssistUrl
        )
    }

    fun setServerEnabled(serverId: String, enabled: Boolean) {
        _servers.value = _servers.value.map {
            if (it.id == serverId) it.copy(enabled = enabled) else it
        }
        saveCustomServers()
    }

    fun setServerLoadingMode(serverId: String, mode: McpLoadingMode) {
        _servers.value = _servers.value.map {
            if (it.id == serverId) it.copy(loadingMode = mode) else it
        }
        saveCustomServers()
    }

    fun removeServer(serverId: String) {
        oauthManager.clearServerAuth(serverId)
        _servers.value = _servers.value.filterNot { it.id == serverId }
        saveCustomServers()
    }

    /**
     * Hydrates a user's cloud-synced MCP connection metadata and non-secret dynamic
     * client registration from Firestore without overwriting active local encrypted tokens.
     */
    fun restoreSyncedConnection(
        provider: String,
        displayName: String,
        endpointUrl: String,
        clientInfoJson: String?,
        skillPackName: String,
        loadingModeName: String,
        statusName: String
    ) {
        val cleanId = provider.trim()
        val cleanUrl = endpointUrl.trim()
        if (cleanId.isEmpty() || cleanUrl.isEmpty()) return
        oauthManager.restoreClientInfoJson(cleanId, clientInfoJson)

        val current = _servers.value
        val existing = current.find { it.id == cleanId }
        val resolvedSkill = runCatching { AgentSkillPack.valueOf(skillPackName) }
            .getOrElse { AuroraAgentToolRouter.inferSkillPackForName(displayName, cleanUrl) }
        val resolvedMode = runCatching { McpLoadingMode.valueOf(loadingModeName) }
            .getOrDefault(McpLoadingMode.ON_DEMAND)
        if (existing != null) {
            // Keep live local tool list/status, only align loading mode/skill pack if idle
            val updated = existing.copy(
                name = displayName.ifBlank { existing.name },
                endpointUrl = cleanUrl,
                skillPack = resolvedSkill,
                loadingMode = resolvedMode
            )
            if (updated != existing) {
                upsertServer(updated)
                saveCustomServers()
            }
            return
        }
        val restoredStatus = if (oauthManager.hasStoredTokens(cleanId) || AuroraMcpSecrets.hasConfiguredToken(cleanId)) {
            runCatching { McpConnectionState.valueOf(statusName) }.getOrDefault(McpConnectionState.IDLE)
        } else {
            McpConnectionState.IDLE
        }
        upsertServer(
            McpServerRecord(
                id = cleanId,
                name = displayName.ifBlank { cleanId },
                endpointUrl = cleanUrl,
                enabled = true,
                status = restoredStatus,
                skillPack = resolvedSkill,
                loadingMode = resolvedMode
            )
        )
        saveCustomServers()
    }

    suspend fun callRemoteTool(
        serverId: String,
        toolName: String,
        argumentsJson: String
    ): String = withContext(Dispatchers.IO) {
        val server = _servers.value.find { it.id == serverId && it.enabled }
            ?: return@withContext "Error: MCP server '$serverId' is not connected or is disabled."

        val backendProvider = backendProxy.providerKeyForServerId(server.id)
        val hasLocalToken = server.headers.keys.any { it.equals("Authorization", ignoreCase = true) } ||
            oauthManager.hasStoredTokens(server.id) ||
            AuroraMcpSecrets.hasConfiguredToken(server.id)
        if (backendProvider != null && !hasLocalToken && backendProxy.isConfigured()) {
            return@withContext backendProxy.callToolViaProxy(backendProvider, toolName, argumentsJson)
                .getOrElse { err ->
                    "Error calling MCP tool '$toolName': ${err.message?.take(160) ?: "backend proxy error"}"
                }
        }

        val argsObj = runCatching {
            if (argumentsJson.isBlank()) JSONObject() else JSONObject(argumentsJson)
        }.getOrElse {
            return@withContext "Error: Invalid JSON arguments for tool '$toolName'."
        }

        val effectiveHeaders = server.headers.toMutableMap().apply {
            if (!keys.any { it.equals("Authorization", ignoreCase = true) }) {
                oauthManager.getTokenBundle(server.id)?.takeIf { it.accessToken.isNotBlank() }?.let { bundle ->
                    put("Authorization", "${bundle.tokenType} ${bundle.accessToken}")
                } ?: AuroraMcpSecrets.resolveTokenForPreset(server.id)?.let { preconfiguredToken ->
                    put("Authorization", "Bearer $preconfiguredToken")
                }
            }
        }

        return@withContext try {
            val resp = sendJsonRpc(
                url = server.endpointUrl,
                sessionId = server.sessionId,
                headers = effectiveHeaders,
                method = "tools/call",
                params = JSONObject().apply {
                    put("name", toolName)
                    put("arguments", argsObj)
                }
            )
            extractToolCallText(resp.json)
        } catch (authEx: McpHttpAuthException) {
            val refreshed = oauthManager.refreshAccessToken(server.id).getOrNull()
            if (refreshed != null) {
                val updatedHeaders = server.headers.toMutableMap().apply {
                    put("Authorization", "${refreshed.tokenType} ${refreshed.accessToken}")
                }
                upsertServer(server.copy(headers = updatedHeaders))
                saveCustomServers()
                return@withContext runCatching {
                    val retryResp = sendJsonRpc(
                        url = server.endpointUrl,
                        sessionId = server.sessionId,
                        headers = updatedHeaders,
                        method = "tools/call",
                        params = JSONObject().apply {
                            put("name", toolName)
                            put("arguments", argsObj)
                        }
                    )
                    extractToolCallText(retryResp.json)
                }.getOrElse { retryErr ->
                    "Error calling MCP tool '$toolName': ${retryErr.message?.take(160) ?: "request failed"}"
                }
            }
            "Authorization expired for ${server.name}. Open Agent & MCP Studio and tap Connect to sign in again."
        } catch (e: Exception) {
            Log.w(TAG, "MCP tools/call failed ($toolName): ${e.message}")
            "Error calling MCP tool '$toolName': ${e.message?.take(160) ?: "request failed"}"
        }
    }

    // ---- Built-in Real Jarvis Tool Executors ----

    fun executeSystemDiagnostics(): JSONObject {
        val snap = deviceActionController.refreshTelemetry()
        val nowLocal = SimpleDateFormat("EEEE, MMM d, yyyy h:mm:ss a z", Locale.getDefault()).format(Date())
        return JSONObject().apply {
            put("status", "nominal")
            put("localTime", nowLocal)
            put("batteryPercent", snap.batteryPercent)
            put("charging", snap.isCharging)
            put("network", snap.networkLabel)
            put("mediaVolumePercent", snap.mediaVolumePercent)
            put("ringerMode", snap.ringerModeLabel)
            put("flashlightOn", snap.flashlightOn)
            put("freeStorage", snap.freeStorageGb)
            put("androidVersion", "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            put("deviceModel", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("connectedMcpServers", _servers.value.count { it.enabled && it.status == McpConnectionState.CONNECTED })
            put("activeRemoteTools", getAllConnectedRemoteTools().size)
            put("workspaceFilesCount", workspace.listFiles().size)
        }
    }

    suspend fun executeLiveWeather(city: String): JSONObject {
        val cleanCity = city.trim().ifBlank { "Lagos" }
        val w = weatherRepository.fetchCityWeather(cleanCity)
        return JSONObject().apply {
            put("location", w.locationLabel)
            put("temperature", w.temperatureText)
            put("condition", w.conditionText)
            put("humidity", w.humidityText)
            put("wind", w.windText)
            put("airQuality", w.airQualityText)
            put("isLive", w.isLive)
        }
    }

    fun executeWorldTime(timezoneOrCity: String): JSONObject {
        val raw = timezoneOrCity.trim()
        val tzId = when (raw.lowercase(Locale.US)) {
            "", "local", "here" -> TimeZone.getDefault().id
            "lagos", "nigeria", "benin", "benin city", "abuja" -> "Africa/Lagos"
            "london", "uk" -> "Europe/London"
            "paris", "berlin", "cet" -> "Europe/Paris"
            "tokyo", "japan" -> "Asia/Tokyo"
            "dubai", "uae" -> "Asia/Dubai"
            "new york", "nyc", "est", "edt" -> "America/New_York"
            "los angeles", "la", "sf", "san francisco", "pst" -> "America/Los_Angeles"
            "utc", "gmt" -> "UTC"
            else -> TimeZone.getAvailableIDs().firstOrNull {
                it.equals(raw, ignoreCase = true) || it.substringAfterLast('/').replace('_', ' ').equals(raw, ignoreCase = true)
            } ?: TimeZone.getDefault().id
        }
        val tz = TimeZone.getTimeZone(tzId)
        val fmt = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' h:mm a z", Locale.US).apply {
            timeZone = tz
        }
        return JSONObject().apply {
            put("query", raw.ifBlank { "local" })
            put("timezone", tz.id)
            put("formattedTime", fmt.format(Date()))
        }
    }

    suspend fun executeMarketQuote(symbol: String): JSONObject {
        val q = realTimeCardDataRepository.fetchLiveMarketQuote(symbol.trim().ifBlank { "BTC" })
        return JSONObject().apply {
            put("symbol", q.symbol)
            put("name", q.name)
            put("price", q.priceFormatted)
            put("change", q.changePercentFormatted)
            put("isPositive", q.isPositive)
            put("source", q.sourceLabel)
            put("isLive", q.isLive)
        }
    }

    // ---- Low-level JSON-RPC 2.0 Streamable HTTP transport ----

    private data class RpcResponse(val json: JSONObject, val sessionId: String?)

    private fun sendJsonRpc(
        url: String,
        sessionId: String?,
        headers: Map<String, String>,
        method: String,
        params: JSONObject
    ): RpcResponse {
        val bodyJson = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", rpcId.getAndIncrement())
            put("method", method)
            put("params", params)
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json, text/event-stream")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                reqBuilder.header(k, v)
            }
        }
        if (!sessionId.isNullOrBlank()) {
            reqBuilder.addHeader("Mcp-Session-Id", sessionId)
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val nextSessionId = resp.header("Mcp-Session-Id") ?: sessionId
            if (resp.code == 401 || (resp.code == 403 && !resp.header("WWW-Authenticate").isNullOrBlank())) {
                throw McpHttpAuthException(
                    httpCode = resp.code,
                    wwwAuthenticate = resp.header("WWW-Authenticate"),
                    message = "Sign-in required (HTTP ${resp.code})"
                )
            }
            if (!resp.isSuccessful) {
                throw IOException("MCP server returned HTTP ${resp.code}")
            }
            val rawBytes = resp.body?.byteStream()?.use { input ->
                val buf = ByteArray(MAX_RESPONSE_BYTES)
                var total = 0
                while (total < buf.size) {
                    val read = input.read(buf, total, buf.size - total)
                    if (read <= 0) break
                    total += read
                }
                String(buf, 0, total, Charsets.UTF_8)
            }.orEmpty().trim()

            if (rawBytes.isEmpty()) {
                return RpcResponse(JSONObject(), nextSessionId)
            }

            val jsonPayload = if (rawBytes.startsWith("{")) {
                JSONObject(rawBytes)
            } else {
                val dataLine = rawBytes.lineSequence()
                    .map { it.trim() }
                    .lastOrNull { it.startsWith("data:") }
                    ?.removePrefix("data:")
                    ?.trim()
                    ?: throw IOException("Unsupported MCP response format")
                JSONObject(dataLine)
            }

            jsonPayload.optJSONObject("error")?.let { errObj ->
                val msg = errObj.optString("message", "MCP JSON-RPC error")
                throw IOException(msg)
            }
            return RpcResponse(jsonPayload, nextSessionId)
        }
    }

    private fun sendNotification(
        url: String,
        sessionId: String?,
        headers: Map<String, String>,
        method: String
    ) {
        val bodyJson = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("method", method)
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json, text/event-stream")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                reqBuilder.header(k, v)
            }
        }
        if (!sessionId.isNullOrBlank()) {
            reqBuilder.addHeader("Mcp-Session-Id", sessionId)
        }
        httpClient.newCall(reqBuilder.build()).execute().close()
    }

    private fun parseToolsList(serverId: String, json: JSONObject): List<McpToolSpec> {
        val result = json.optJSONObject("result") ?: return emptyList()
        val arr = result.optJSONArray("tools") ?: return emptyList()
        val out = mutableListOf<McpToolSpec>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isEmpty()) continue
            val desc = obj.optString("description").trim().take(180)
            val propsObj = obj.optJSONObject("inputSchema")?.optJSONObject("properties")
            val propNames = mutableListOf<String>()
            if (propsObj != null) {
                val keys = propsObj.keys()
                while (keys.hasNext() && propNames.size < 6) {
                    propNames.add(keys.next())
                }
            }
            out.add(
                McpToolSpec(
                    name = name,
                    description = desc,
                    serverId = serverId,
                    inputSummary = if (propNames.isEmpty()) "" else propNames.joinToString(", ")
                )
            )
        }
        return out
    }

    private fun extractToolCallText(json: JSONObject): String {
        val result = json.optJSONObject("result") ?: return "Tool completed with no output."
        val contentArr = result.optJSONArray("content") ?: return result.toString().take(MAX_TOOL_OUTPUT_CHARS)
        val parts = mutableListOf<String>()
        for (i in 0 until contentArr.length()) {
            val item = contentArr.optJSONObject(i) ?: continue
            val type = item.optString("type")
            if (type == "text" || item.has("text")) {
                parts.add(item.optString("text"))
            } else {
                parts.add(item.toString())
            }
        }
        return parts.joinToString("\n").trim().ifBlank { "Tool completed." }.take(MAX_TOOL_OUTPUT_CHARS)
    }

    private fun upsertServer(record: McpServerRecord) {
        val current = _servers.value.toMutableList()
        val idx = current.indexOfFirst { it.id == record.id }
        if (idx >= 0) current[idx] = record else current.add(record)
        _servers.value = current
    }

    private fun saveCustomServers() {
        runCatching {
            val arr = JSONArray()
            _servers.value.forEach { s ->
                val obj = JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("endpointUrl", s.endpointUrl)
                    put("enabled", s.enabled)
                    put("status", s.status.name)
                    put("latencyMs", s.latencyMs)
                    put("skillPack", s.skillPack.name)
                    put("loadingMode", s.loadingMode.name)
                    if (s.stdioCommand.isNotBlank()) put("stdioCommand", s.stdioCommand)
                    if (s.lastError != null) put("lastError", s.lastError)
                    if (s.headers.isNotEmpty()) {
                        val hdrObj = JSONObject()
                        s.headers.forEach { (k, v) ->
                            val lowerKey = k.lowercase(Locale.US)
                            val isSensitive = lowerKey == "authorization" ||
                                lowerKey == "proxy-authorization" ||
                                lowerKey == "cookie" ||
                                lowerKey.contains("token") ||
                                lowerKey.contains("secret") ||
                                lowerKey.contains("api-key") ||
                                lowerKey.contains("apikey")
                            if (!isSensitive) {
                                hdrObj.put(k, v)
                            }
                        }
                        if (hdrObj.length() > 0) {
                            put("headers", hdrObj)
                        }
                    }
                    val toolsArr = JSONArray()
                    s.tools.forEach { t ->
                        toolsArr.put(
                            JSONObject().apply {
                                put("name", t.name)
                                put("description", t.description)
                                put("serverId", t.serverId)
                                put("inputSummary", t.inputSummary)
                            }
                        )
                    }
                    put("tools", toolsArr)
                }
                arr.put(obj)
            }
            registryFile.writeText(arr.toString())
        }
    }

    private fun loadCustomServers() {
        runCatching {
            if (!registryFile.exists()) return
            val arr = JSONArray(registryFile.readText())
            val out = mutableListOf<McpServerRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val url = obj.optString("endpointUrl")
                if (id.isBlank() || url.isBlank()) continue
                val tools = mutableListOf<McpToolSpec>()
                obj.optJSONArray("tools")?.let { tArr ->
                    for (j in 0 until tArr.length()) {
                        val tObj = tArr.optJSONObject(j) ?: continue
                        tools.add(
                            McpToolSpec(
                                name = tObj.optString("name"),
                                description = tObj.optString("description"),
                                serverId = id,
                                inputSummary = tObj.optString("inputSummary")
                            )
                        )
                    }
                }
                val headersMap = linkedMapOf<String, String>()
                obj.optJSONObject("headers")?.let { hObj ->
                    val keys = hObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = hObj.optString(k)
                        if (k.isNotBlank() && v.isNotBlank()) headersMap[k] = v
                    }
                }
                if (!headersMap.keys.any { it.equals("Authorization", ignoreCase = true) }) {
                    oauthManager.getTokenBundle(id)?.let { bundle ->
                        if (bundle.accessToken.isNotBlank()) {
                            headersMap["Authorization"] = "${bundle.tokenType} ${bundle.accessToken}"
                        }
                    }
                }
                val state = runCatching {
                    McpConnectionState.valueOf(obj.optString("status", "IDLE"))
                }.getOrDefault(McpConnectionState.IDLE)
                val skillPack = runCatching {
                    AgentSkillPack.valueOf(obj.optString("skillPack", "CORE_DOCS"))
                }.getOrElse {
                    AuroraAgentToolRouter.inferSkillPackForName(obj.optString("name"), url)
                }
                val loadingMode = runCatching {
                    McpLoadingMode.valueOf(obj.optString("loadingMode", "ALWAYS_ON"))
                }.getOrDefault(McpLoadingMode.ALWAYS_ON)
                out.add(
                    McpServerRecord(
                        id = id,
                        name = obj.optString("name", "Custom MCP"),
                        endpointUrl = url,
                        enabled = obj.optBoolean("enabled", true),
                        status = state,
                        latencyMs = obj.optLong("latencyMs", 0L),
                        lastError = obj.optString("lastError").takeIf { it.isNotBlank() },
                        tools = tools,
                        skillPack = skillPack,
                        loadingMode = loadingMode,
                        headers = headersMap,
                        stdioCommand = obj.optString("stdioCommand")
                    )
                )
            }
            _servers.value = out
        }
    }
}
