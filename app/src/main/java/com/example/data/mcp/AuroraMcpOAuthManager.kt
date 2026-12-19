package com.example.data.mcp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale

const val MCP_OAUTH_REDIRECT_URI = "aurora://mcp-oauth/callback"
private const val PENDING_SESSION_TTL_MS = 15 * 60 * 1000L

data class WwwAuthenticateChallenge(
    val resourceMetadataUrl: String? = null,
    val scope: String? = null,
    val error: String? = null
)

data class McpAuthServerMetadata(
    val issuer: String? = null,
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val registrationEndpoint: String? = null,
    val scopesSupported: List<String> = emptyList(),
    val codeChallengeMethodsSupported: List<String> = emptyList()
)

data class PendingMcpOAuthSession(
    val state: String,
    val serverId: String,
    val serverName: String,
    val mcpEndpointUrl: String,
    val resourceUrl: String,
    val tokenEndpoint: String,
    val clientId: String,
    val codeVerifier: String,
    val skillPackName: String,
    val loadingModeName: String,
    val stdioCommand: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class McpOAuthTokenBundle(
    val accessToken: String,
    val refreshToken: String? = null,
    val tokenType: String = "Bearer",
    val expiresAtMillis: Long? = null,
    val tokenEndpoint: String = "",
    val clientId: String = "",
    val resourceUrl: String = ""
)

private data class PersistedOAuthStore(
    val pending: PendingMcpOAuthSession? = null,
    val registeredClients: Map<String, String> = emptyMap(),
    val providerClientInfo: Map<String, String> = emptyMap(),
    val serverTokens: Map<String, McpOAuthTokenBundle> = emptyMap()
)

sealed interface McpOAuthStartResult {
    data class LaunchBrowser(
        val authorizationUrl: String,
        val pendingSession: PendingMcpOAuthSession
    ) : McpOAuthStartResult

    data class NeedsManualTokenAssist(
        val reason: String,
        val signInAssistUrl: String? = null
    ) : McpOAuthStartResult
}

data class McpOAuthCompleted(
    val serverId: String,
    val serverName: String,
    val mcpEndpointUrl: String,
    val skillPack: AgentSkillPack,
    val loadingMode: McpLoadingMode,
    val stdioCommand: String,
    val tokens: McpOAuthTokenBundle
)

object McpOAuthCrypto {
    private val secureRandom = SecureRandom()
    private val urlEncoder = Base64.getUrlEncoder().withoutPadding()

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(48)
        secureRandom.nextBytes(bytes)
        return urlEncoder.encodeToString(bytes)
    }

    fun generateState(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return urlEncoder.encodeToString(bytes)
    }

    fun computeS256Challenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return urlEncoder.encodeToString(digest)
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.toByteArray(Charsets.UTF_8)
        val bBytes = b.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(aBytes, bBytes)
    }
}

object McpOAuthDiscoveryParser {

    fun parseWwwAuthenticate(headerValue: String?): WwwAuthenticateChallenge {
        if (headerValue.isNullOrBlank()) return WwwAuthenticateChallenge()
        val paramRegex = Regex("""([a-zA-Z0-9_]+)\s*=\s*(?:"([^"]*)"|([^\s,]+))""")
        var resourceMeta: String? = null
        var scope: String? = null
        var error: String? = null
        paramRegex.findAll(headerValue).forEach { match ->
            val key = match.groupValues[1].lowercase(Locale.US)
            val valQuoted = match.groupValues[2]
            val valPlain = match.groupValues[3]
            val rawVal = valQuoted.ifEmpty { valPlain }.trim()
            if (rawVal.isEmpty()) return@forEach
            when (key) {
                "resource_metadata" -> if (resourceMeta == null) resourceMeta = rawVal
                "scope" -> if (scope == null) scope = rawVal
                "error" -> if (error == null) error = rawVal
            }
        }
        return WwwAuthenticateChallenge(
            resourceMetadataUrl = resourceMeta,
            scope = scope,
            error = error
        )
    }

    fun isSafeEndpointUrl(rawUrl: String, allowLocalHttp: Boolean = true): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        if (scheme == "https") {
            return !isPrivateOrLinkLocalHost(host)
        }
        if (allowLocalHttp && scheme == "http") {
            return host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
        }
        return false
    }

    private fun isPrivateOrLinkLocalHost(host: String): Boolean {
        val lower = host.lowercase(Locale.US)
        if (lower == "localhost" || lower == "0.0.0.0" || lower.endsWith(".local") || lower.endsWith(".internal")) {
            return true
        }
        if (lower.startsWith("169.254.") || lower.startsWith("127.")) return true
        val parts = lower.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            if (a == 10) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
        }
        return false
    }

    fun buildProtectedResourceCandidates(
        mcpEndpointUrl: String,
        challenge: WwwAuthenticateChallenge?
    ): List<String> {
        val out = linkedSetOf<String>()
        val allowLocal = mcpEndpointUrl.startsWith("http://", ignoreCase = true)
        challenge?.resourceMetadataUrl
            ?.takeIf { isSafeEndpointUrl(it, allowLocalHttp = allowLocal) }
            ?.let { out.add(it) }

        val uri = runCatching { URI(mcpEndpointUrl.trim()) }.getOrNull() ?: return out.toList()
        val authority = buildString {
            append(uri.scheme.lowercase(Locale.US))
            append("://")
            append(uri.host)
            if (uri.port != -1) append(":${uri.port}")
        }
        val cleanPath = uri.rawPath.orEmpty().trimEnd('/')
        if (cleanPath.isNotEmpty() && cleanPath != "/") {
            out.add("$authority/.well-known/oauth-protected-resource$cleanPath")
        }
        out.add("$authority/.well-known/oauth-protected-resource")
        return out.toList()
    }

    fun buildAuthServerMetadataCandidates(issuerOrEndpointUrl: String): List<String> {
        val uri = runCatching { URI(issuerOrEndpointUrl.trim()) }.getOrNull() ?: return emptyList()
        val authority = buildString {
            append(uri.scheme.lowercase(Locale.US))
            append("://")
            append(uri.host)
            if (uri.port != -1) append(":${uri.port}")
        }
        val path = uri.rawPath.orEmpty().trim('/')
        val out = linkedSetOf<String>()
        if (path.isNotEmpty()) {
            out.add("$authority/.well-known/oauth-authorization-server/$path")
            out.add("$authority/.well-known/openid-configuration/$path")
            out.add("$authority/$path/.well-known/openid-configuration")
        }
        out.add("$authority/.well-known/oauth-authorization-server")
        out.add("$authority/.well-known/openid-configuration")
        return out.toList()
    }

    fun parseAuthorizationServerMetadata(
        rawJson: String,
        allowLocalHttp: Boolean
    ): McpAuthServerMetadata? = runCatching {
        val obj = Json.parseToJsonElement(rawJson).jsonObject
        val authEndpoint = (obj["authorization_endpoint"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val tokenEndpoint = (obj["token_endpoint"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (!isSafeEndpointUrl(authEndpoint, allowLocalHttp) || !isSafeEndpointUrl(tokenEndpoint, allowLocalHttp)) {
            return@runCatching null
        }
        val issuer = (obj["issuer"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()
        val regEndpoint = (obj["registration_endpoint"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            ?.trim()
            ?.takeIf { isSafeEndpointUrl(it, allowLocalHttp) }
        val scopes = (obj["scopes_supported"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            .orEmpty()
        val methods = (obj["code_challenge_methods_supported"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            .orEmpty()
        McpAuthServerMetadata(
            issuer = issuer,
            authorizationEndpoint = authEndpoint,
            tokenEndpoint = tokenEndpoint,
            registrationEndpoint = regEndpoint,
            scopesSupported = scopes,
            codeChallengeMethodsSupported = methods
        )
    }.getOrNull()

    fun parseProtectedResourceAuthServers(
        rawJson: String,
        allowLocalHttp: Boolean
    ): Pair<List<String>, List<String>> = runCatching {
        val obj = Json.parseToJsonElement(rawJson).jsonObject
        val servers = (obj["authorization_servers"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull?.trim() }.getOrNull() }
            ?.filter { isSafeEndpointUrl(it, allowLocalHttp) }
            .orEmpty()
        val scopes = (obj["scopes_supported"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull?.trim() }.getOrNull() }
            .orEmpty()
        servers to scopes
    }.getOrDefault(emptyList<String>() to emptyList())
}

/**
 * Handles MCP Authorization (OAuth 2.1 + Protected Resource Metadata + Dynamic Client Registration + PKCE)
 * for one-tap "Connect & Sign In" across cloud MCP servers (Cloudflare, Linear, Notion, Vercel, Supabase, etc.).
 */
class AuroraMcpOAuthManager(
    storeFile: File,
    private val httpClient: OkHttpClient,
    private val secretCipher: McpSecretCipher = AndroidKeystoreMcpCipher()
) {
    private val oauthStoreFile = storeFile
    private val storeJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val lock = Any()

    private var store: PersistedOAuthStore = loadStore()

    fun getTokenBundle(serverId: String): McpOAuthTokenBundle? = synchronized(lock) {
        store.serverTokens[serverId]
    }

    fun getAccessToken(serverId: String): String? = synchronized(lock) {
        store.serverTokens[serverId]?.accessToken
    }

    fun hasStoredTokens(serverId: String): Boolean = synchronized(lock) {
        store.serverTokens[serverId]?.accessToken?.isNotBlank() == true
    }

    fun getTokenExpiryMillis(serverId: String): Long? = synchronized(lock) {
        store.serverTokens[serverId]?.expiresAtMillis
    }

    fun getClientInfoJson(serverId: String): String? = synchronized(lock) {
        store.providerClientInfo[serverId]
    }

    fun restoreClientInfoJson(serverId: String, clientInfoJson: String?) {
        val clean = clientInfoJson?.trim().orEmpty()
        if (clean.isEmpty() || clean.length > 4096) return
        synchronized(lock) {
            val parsed = runCatching { Json.parseToJsonElement(clean).jsonObject }.getOrNull() ?: return
            val regEndpoint = (parsed["registration_endpoint"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val clientId = (parsed["client_id"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (clientId.isEmpty()) return
            var changed = false
            val nextInfo = store.providerClientInfo.toMutableMap()
            if (nextInfo[serverId] != clean) {
                nextInfo[serverId] = clean
                changed = true
            }
            val nextClients = store.registeredClients.toMutableMap()
            if (regEndpoint.isNotEmpty()) {
                val cacheKey = "${regEndpoint}|$MCP_OAUTH_REDIRECT_URI"
                if (nextClients[cacheKey] != clientId) {
                    nextClients[cacheKey] = clientId
                    changed = true
                }
            }
            if (changed) {
                store = store.copy(registeredClients = nextClients, providerClientInfo = nextInfo)
                persistStore()
            }
        }
    }

    fun saveManualToken(serverId: String, token: String) {
        synchronized(lock) {
            val clean = token.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
            if (clean.isEmpty()) return
            val next = store.serverTokens.toMutableMap()
            next[serverId] = McpOAuthTokenBundle(accessToken = clean)
            store = store.copy(serverTokens = next)
            persistStore()
        }
    }

    fun clearServerAuth(serverId: String) = synchronized(lock) {
        val nextTokens = store.serverTokens.toMutableMap().apply { remove(serverId) }
        val nextInfo = store.providerClientInfo.toMutableMap().apply { remove(serverId) }
        val nextPending = if (store.pending?.serverId == serverId) null else store.pending
        store = store.copy(serverTokens = nextTokens, providerClientInfo = nextInfo, pending = nextPending)
        persistStore()
    }

    fun hasPendingOAuthSession(): Boolean = synchronized(lock) {
        val p = store.pending ?: return false
        System.currentTimeMillis() - p.createdAtMillis <= PENDING_SESSION_TTL_MS
    }

    suspend fun startOAuthFlow(
        serverId: String,
        serverName: String,
        mcpEndpointUrl: String,
        skillPack: AgentSkillPack,
        loadingMode: McpLoadingMode,
        stdioCommand: String,
        wwwAuthenticateHeader: String?,
        signInAssistUrl: String? = null
    ): McpOAuthStartResult = withContext(Dispatchers.IO) {
        val allowLocal = mcpEndpointUrl.startsWith("http://", ignoreCase = true)
        val challenge = McpOAuthDiscoveryParser.parseWwwAuthenticate(wwwAuthenticateHeader)

        // 1. Discover protected resource metadata (RFC 9728) -> authorization_servers
        var discoveredAuthServers = emptyList<String>()
        var discoveredScopes = emptyList<String>()
        for (prmUrl in McpOAuthDiscoveryParser.buildProtectedResourceCandidates(mcpEndpointUrl, challenge)) {
            val body = httpGetText(prmUrl) ?: continue
            val (servers, scopes) = McpOAuthDiscoveryParser.parseProtectedResourceAuthServers(body, allowLocal)
            if (servers.isNotEmpty()) {
                discoveredAuthServers = servers
                discoveredScopes = scopes
                break
            }
        }

        // 2. Discover Authorization Server metadata (RFC 8414 / OIDC)
        val authServerTargets = discoveredAuthServers.ifEmpty { listOf(mcpEndpointUrl) }
        var authMeta: McpAuthServerMetadata? = null
        for (target in authServerTargets) {
            for (asUrl in McpOAuthDiscoveryParser.buildAuthServerMetadataCandidates(target)) {
                val body = httpGetText(asUrl) ?: continue
                val parsed = McpOAuthDiscoveryParser.parseAuthorizationServerMetadata(body, allowLocal)
                if (parsed != null) {
                    authMeta = parsed
                    break
                }
            }
            if (authMeta != null) break
        }

        if (authMeta == null) {
            return@withContext McpOAuthStartResult.NeedsManualTokenAssist(
                reason = "$serverName uses token authentication rather than browser MCP OAuth discovery. Sign in on $serverName to generate an access token, or paste your token below.",
                signInAssistUrl = signInAssistUrl
            )
        }

        // 3. Dynamic Client Registration (RFC 7591) or cached client_id for this registration endpoint
        val regEndpoint = authMeta.registrationEndpoint
        if (regEndpoint.isNullOrBlank()) {
            return@withContext McpOAuthStartResult.NeedsManualTokenAssist(
                reason = "$serverName requires a pre-registered OAuth client or personal access token. Open $serverName in your browser to create a token and paste it below.",
                signInAssistUrl = signInAssistUrl ?: authMeta.authorizationEndpoint
            )
        }

        val clientId = resolveOrRegisterClient(serverId, regEndpoint, mcpEndpointUrl)
            ?: return@withContext McpOAuthStartResult.NeedsManualTokenAssist(
                reason = "$serverName did not accept automatic app registration. You can sign in via browser to create a token and paste it here.",
                signInAssistUrl = signInAssistUrl
            )

        // 4. Generate PKCE (S256) + CSRF state and build authorization URL
        val codeVerifier = McpOAuthCrypto.generateCodeVerifier()
        val codeChallenge = McpOAuthCrypto.computeS256Challenge(codeVerifier)
        val state = McpOAuthCrypto.generateState()
        val scopeStr = challenge.scope
            ?.takeIf { it.isNotBlank() }
            ?: discoveredScopes.ifEmpty { authMeta.scopesSupported }.take(8).joinToString(" ").takeIf { it.isNotBlank() }

        val authUrl = buildAuthorizationUrl(
            authorizationEndpoint = authMeta.authorizationEndpoint,
            clientId = clientId,
            codeChallenge = codeChallenge,
            state = state,
            resourceUrl = mcpEndpointUrl,
            scope = scopeStr
        )

        val pending = PendingMcpOAuthSession(
            state = state,
            serverId = serverId,
            serverName = serverName,
            mcpEndpointUrl = mcpEndpointUrl,
            resourceUrl = mcpEndpointUrl,
            tokenEndpoint = authMeta.tokenEndpoint,
            clientId = clientId,
            codeVerifier = codeVerifier,
            skillPackName = skillPack.name,
            loadingModeName = loadingMode.name,
            stdioCommand = stdioCommand,
            createdAtMillis = System.currentTimeMillis()
        )
        synchronized(lock) {
            store = store.copy(pending = pending)
            persistStore()
        }

        McpOAuthStartResult.LaunchBrowser(
            authorizationUrl = authUrl,
            pendingSession = pending
        )
    }

    suspend fun completeOAuthCallback(callbackUriString: String): Result<McpOAuthCompleted> = withContext(Dispatchers.IO) {
        val parsedUri = runCatching { URI(callbackUriString) }.getOrElse {
            return@withContext Result.failure(IllegalArgumentException("Malformed OAuth callback."))
        }
        val params = parseQueryParams(parsedUri.rawQuery.orEmpty())
        val errorCode = params["error"]?.takeIf { it.isNotBlank() }
        if (errorCode != null) {
            val desc = params["error_description"]?.takeIf { it.isNotBlank() } ?: errorCode
            synchronized(lock) {
                store = store.copy(pending = null)
                persistStore()
            }
            return@withContext Result.failure(IOException("Sign-in cancelled or denied: $desc"))
        }

        val code = params["code"]?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalArgumentException("Authorization code missing in callback."))
        val returnedState = params["state"]?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(SecurityException("Missing OAuth state parameter."))

        val pending = synchronized(lock) { store.pending }
            ?: return@withContext Result.failure(IllegalStateException("No active MCP sign-in session found. Tap Connect again."))

        if (System.currentTimeMillis() - pending.createdAtMillis > PENDING_SESSION_TTL_MS) {
            synchronized(lock) {
                store = store.copy(pending = null)
                persistStore()
            }
            return@withContext Result.failure(IllegalStateException("Sign-in session expired. Please tap Connect again."))
        }

        if (!McpOAuthCrypto.constantTimeEquals(returnedState, pending.state)) {
            return@withContext Result.failure(SecurityException("OAuth state verification failed."))
        }

        val tokenResult = exchangeAuthorizationCode(pending, code)
        if (tokenResult.isFailure) {
            return@withContext Result.failure(tokenResult.exceptionOrNull() ?: IOException("Token exchange failed"))
        }
        val tokens = tokenResult.getOrThrow()

        synchronized(lock) {
            val nextTokens = store.serverTokens.toMutableMap()
            nextTokens[pending.serverId] = tokens
            store = store.copy(pending = null, serverTokens = nextTokens)
            persistStore()
        }

        val skillPack = runCatching { AgentSkillPack.valueOf(pending.skillPackName) }.getOrDefault(AgentSkillPack.CORE_DOCS)
        val loadingMode = runCatching { McpLoadingMode.valueOf(pending.loadingModeName) }.getOrDefault(McpLoadingMode.ON_DEMAND)

        Result.success(
            McpOAuthCompleted(
                serverId = pending.serverId,
                serverName = pending.serverName,
                mcpEndpointUrl = pending.mcpEndpointUrl,
                skillPack = skillPack,
                loadingMode = loadingMode,
                stdioCommand = pending.stdioCommand,
                tokens = tokens
            )
        )
    }

    suspend fun refreshAccessToken(serverId: String): Result<McpOAuthTokenBundle> = withContext(Dispatchers.IO) {
        val current = synchronized(lock) { store.serverTokens[serverId] }
            ?: return@withContext Result.failure(IllegalStateException("No token bundle stored"))
        val refresh = current.refreshToken?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("No refresh token available"))
        if (current.tokenEndpoint.isBlank() || current.clientId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing OAuth token endpoint metadata"))
        }

        val formBuilder = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refresh)
            .add("client_id", current.clientId)
        if (current.resourceUrl.isNotBlank()) {
            formBuilder.add("resource", current.resourceUrl)
        }

        val req = Request.Builder()
            .url(current.tokenEndpoint)
            .addHeader("Accept", "application/json")
            .post(formBuilder.build())
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException("Token refresh rejected (${resp.code})")
                }
                val obj = Json.parseToJsonElement(raw).jsonObject
                val accessToken = (obj["access_token"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (accessToken.isEmpty()) throw IOException("Missing access_token in refresh response")
                val nextRefresh = (obj["refresh_token"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim() ?: refresh
                val expiresIn = (obj["expires_in"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toLongOrNull()
                val updated = current.copy(
                    accessToken = accessToken,
                    refreshToken = nextRefresh,
                    expiresAtMillis = expiresIn?.let { System.currentTimeMillis() + it * 1000L }
                )
                synchronized(lock) {
                    val nextMap = store.serverTokens.toMutableMap()
                    nextMap[serverId] = updated
                    store = store.copy(serverTokens = nextMap)
                    persistStore()
                }
                updated
            }
        }
    }

    private fun resolveOrRegisterClient(
        serverId: String,
        registrationEndpoint: String,
        mcpEndpointUrl: String
    ): String? {
        val cacheKey = "${registrationEndpoint}|$MCP_OAUTH_REDIRECT_URI"
        synchronized(lock) {
            store.registeredClients[cacheKey]?.takeIf { it.isNotBlank() }?.let { cachedId ->
                if (!store.providerClientInfo.containsKey(serverId)) {
                    val infoJson = buildClientInfoSnapshot(cachedId, registrationEndpoint, mcpEndpointUrl)
                    val nextInfo = store.providerClientInfo.toMutableMap().apply { put(serverId, infoJson) }
                    store = store.copy(providerClientInfo = nextInfo)
                    persistStore()
                }
                return cachedId
            }
        }
        val payload = buildJsonObject {
            put("client_name", "AURORA Assistant")
            put("redirect_uris", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(MCP_OAUTH_REDIRECT_URI)) })
            put("grant_types", buildJsonArray {
                add(kotlinx.serialization.json.JsonPrimitive("authorization_code"))
                add(kotlinx.serialization.json.JsonPrimitive("refresh_token"))
            })
            put("response_types", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("code")) })
            put("token_endpoint_auth_method", "none")
            put("scope", "")
        }.toString()

        val req = Request.Builder()
            .url(registrationEndpoint)
            .addHeader("Accept", "application/json")
            .addHeader("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                val obj = Json.parseToJsonElement(raw).jsonObject
                val clientId = (obj["client_id"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (clientId.isEmpty()) return@use null
                val infoSnapshot = buildClientInfoSnapshot(clientId, registrationEndpoint, mcpEndpointUrl)
                synchronized(lock) {
                    val nextClients = store.registeredClients.toMutableMap()
                    nextClients[cacheKey] = clientId
                    val nextInfo = store.providerClientInfo.toMutableMap()
                    nextInfo[serverId] = infoSnapshot
                    store = store.copy(registeredClients = nextClients, providerClientInfo = nextInfo)
                    persistStore()
                }
                clientId
            }
        }.getOrNull()
    }

    private fun buildClientInfoSnapshot(
        clientId: String,
        registrationEndpoint: String,
        mcpEndpointUrl: String
    ): String = buildJsonObject {
        put("client_id", clientId)
        put("registration_endpoint", registrationEndpoint)
        put("resource_url", mcpEndpointUrl)
        put("redirect_uris", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(MCP_OAUTH_REDIRECT_URI)) })
        put("token_endpoint_auth_method", "none")
    }.toString()

    private fun exchangeAuthorizationCode(pending: PendingMcpOAuthSession, code: String): Result<McpOAuthTokenBundle> {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", MCP_OAUTH_REDIRECT_URI)
            .add("client_id", pending.clientId)
            .add("code_verifier", pending.codeVerifier)
            .add("resource", pending.resourceUrl)
            .build()

        val req = Request.Builder()
            .url(pending.tokenEndpoint)
            .addHeader("Accept", "application/json")
            .post(form)
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errDetail = runCatching {
                        val obj = Json.parseToJsonElement(raw).jsonObject
                        (obj["error_description"] ?: obj["error"])?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    throw IOException(errDetail ?: "Authorization failed (HTTP ${resp.code})")
                }
                val obj = Json.parseToJsonElement(raw).jsonObject
                val accessToken = (obj["access_token"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (accessToken.isEmpty()) throw IOException("Server did not return an access_token.")
                val refreshToken = (obj["refresh_token"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()
                val tokenType = (obj["token_type"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim().orEmpty().ifBlank { "Bearer" }
                val expiresIn = (obj["expires_in"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toLongOrNull()
                McpOAuthTokenBundle(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    tokenType = tokenType,
                    expiresAtMillis = expiresIn?.let { System.currentTimeMillis() + it * 1000L },
                    tokenEndpoint = pending.tokenEndpoint,
                    clientId = pending.clientId,
                    resourceUrl = pending.resourceUrl
                )
            }
        }
    }

    private fun buildAuthorizationUrl(
        authorizationEndpoint: String,
        clientId: String,
        codeChallenge: String,
        state: String,
        resourceUrl: String,
        scope: String?
    ): String {
        val params = linkedMapOf(
            "response_type" to "code",
            "client_id" to clientId,
            "redirect_uri" to MCP_OAUTH_REDIRECT_URI,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
            "state" to state,
            "resource" to resourceUrl
        )
        if (!scope.isNullOrBlank()) {
            params["scope"] = scope
        }
        val query = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val separator = if (authorizationEndpoint.contains('?')) '&' else '?'
        return "$authorizationEndpoint$separator$query"
    }

    private fun httpGetText(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val out = linkedMapOf<String, String>()
        rawQuery.split('&').forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = java.net.URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val value = java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                out[key] = value
            }
        }
        return out
    }

    private fun loadStore(): PersistedOAuthStore = runCatching {
        if (!oauthStoreFile.exists()) return PersistedOAuthStore()
        val raw = oauthStoreFile.readText(Charsets.UTF_8)
        val decrypted = secretCipher.decrypt(raw) ?: return PersistedOAuthStore()
        val parsed = decodeStore(decrypted)
        if (!raw.startsWith(AndroidKeystoreMcpCipher.ENVELOPE_PREFIX)) {
            // Re-encrypt legacy plaintext store immediately on first read
            runCatching {
                val sealed = secretCipher.encrypt(decrypted)
                if (sealed != decrypted) {
                    oauthStoreFile.writeText(sealed, Charsets.UTF_8)
                }
            }
        }
        parsed
    }.getOrDefault(PersistedOAuthStore())

    private fun persistStore() {
        runCatching {
            oauthStoreFile.parentFile?.mkdirs()
            val encoded = encodeStore(store)
            oauthStoreFile.writeText(secretCipher.encrypt(encoded), Charsets.UTF_8)
        }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.longOrNull(key: String): Long? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

    private fun encodeStore(data: PersistedOAuthStore): String = buildJsonObject {
        data.pending?.let { p ->
            put(
                "pending",
                buildJsonObject {
                    put("state", p.state)
                    put("serverId", p.serverId)
                    put("serverName", p.serverName)
                    put("mcpEndpointUrl", p.mcpEndpointUrl)
                    put("resourceUrl", p.resourceUrl)
                    put("tokenEndpoint", p.tokenEndpoint)
                    put("clientId", p.clientId)
                    put("codeVerifier", p.codeVerifier)
                    put("skillPackName", p.skillPackName)
                    put("loadingModeName", p.loadingModeName)
                    put("stdioCommand", p.stdioCommand)
                    put("createdAtMillis", p.createdAtMillis)
                }
            )
        }
        put(
            "registeredClients",
            buildJsonObject {
                data.registeredClients.forEach { (k, v) -> put(k, v) }
            }
        )
        put(
            "providerClientInfo",
            buildJsonObject {
                data.providerClientInfo.forEach { (k, v) -> put(k, v) }
            }
        )
        put(
            "serverTokens",
            buildJsonObject {
                data.serverTokens.forEach { (serverId, tok) ->
                    put(
                        serverId,
                        buildJsonObject {
                            put("accessToken", tok.accessToken)
                            tok.refreshToken?.let { put("refreshToken", it) }
                            put("tokenType", tok.tokenType)
                            tok.expiresAtMillis?.let { put("expiresAtMillis", it) }
                            put("tokenEndpoint", tok.tokenEndpoint)
                            put("clientId", tok.clientId)
                            put("resourceUrl", tok.resourceUrl)
                        }
                    )
                }
            }
        )
    }.toString()

    private fun decodeStore(rawJson: String): PersistedOAuthStore {
        val root = storeJson.parseToJsonElement(rawJson).jsonObject
        val pending = (root["pending"] as? JsonObject)?.let { p ->
            val state = p.str("state") ?: return@let null
            val serverId = p.str("serverId") ?: return@let null
            PendingMcpOAuthSession(
                state = state,
                serverId = serverId,
                serverName = p.str("serverName").orEmpty(),
                mcpEndpointUrl = p.str("mcpEndpointUrl").orEmpty(),
                resourceUrl = p.str("resourceUrl").orEmpty(),
                tokenEndpoint = p.str("tokenEndpoint").orEmpty(),
                clientId = p.str("clientId").orEmpty(),
                codeVerifier = p.str("codeVerifier").orEmpty(),
                skillPackName = p.str("skillPackName") ?: AgentSkillPack.CORE_DOCS.name,
                loadingModeName = p.str("loadingModeName") ?: McpLoadingMode.ON_DEMAND.name,
                stdioCommand = p.str("stdioCommand").orEmpty(),
                createdAtMillis = p.longOrNull("createdAtMillis") ?: System.currentTimeMillis()
            )
        }
        val registeredClients = (root["registeredClients"] as? JsonObject)
            ?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }
            ?.toMap()
            .orEmpty()
        val providerClientInfo = (root["providerClientInfo"] as? JsonObject)
            ?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }
            ?.toMap()
            .orEmpty()
        val serverTokens = (root["serverTokens"] as? JsonObject)
            ?.mapNotNull { (serverId, v) ->
                val t = v as? JsonObject ?: return@mapNotNull null
                val access = t.str("accessToken")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                serverId to McpOAuthTokenBundle(
                    accessToken = access,
                    refreshToken = t.str("refreshToken"),
                    tokenType = t.str("tokenType")?.ifBlank { "Bearer" } ?: "Bearer",
                    expiresAtMillis = t.longOrNull("expiresAtMillis"),
                    tokenEndpoint = t.str("tokenEndpoint").orEmpty(),
                    clientId = t.str("clientId").orEmpty(),
                    resourceUrl = t.str("resourceUrl").orEmpty()
                )
            }
            ?.toMap()
            .orEmpty()
        return PersistedOAuthStore(
            pending = pending,
            registeredClients = registeredClients,
            providerClientInfo = providerClientInfo,
            serverTokens = serverTokens
        )
    }
}
