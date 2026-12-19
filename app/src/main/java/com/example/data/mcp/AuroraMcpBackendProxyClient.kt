package com.example.data.mcp

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URI
import java.net.URLDecoder

data class BackendCallbackStatus(
    val isBackendCallback: Boolean,
    val provider: String? = null,
    val status: String? = null,
    val error: String? = null
)

data class BackendConnectionStatus(
    val provider: String,
    val connected: Boolean
)

/**
 * Communicates with the companion backend proxy (backend/mcp-oauth/) using the
 * signed-in user's Firebase Auth ID token so GitHub OAuth credentials and user tokens
 * remain strictly server-side.
 */
class AuroraMcpBackendProxyClient(
    private val httpClient: OkHttpClient,
    private val baseUrlProvider: () -> String? = { AuroraMcpSecrets.backendBaseUrl() }
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val jsonParser = Json { ignoreUnknownKeys = true }

    fun isConfigured(): Boolean = baseUrlProvider() != null

    fun providerKeyForServerId(serverId: String): String? = when (serverId) {
        "preset_github" -> "github"
        else -> null
    }

    fun serverIdForProviderKey(provider: String): String = when (provider.lowercase()) {
        "github" -> "preset_github"
        "notion" -> "preset_notion"
        "linear" -> "preset_linear"
        "vercel" -> "preset_vercel"
        "supabase" -> "preset_supabase"
        "cloudflare" -> "preset_cloudflare_api"
        else -> provider
    }

    suspend fun startGithubConnect(): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider()
            ?: return@withContext Result.failure(
                IllegalStateException("GitHub sign-in server is not configured yet.")
            )
        val idToken = fetchFirebaseIdToken()
            ?: return@withContext Result.failure(
                IllegalStateException("Please sign in with Google first to connect your GitHub account.")
            )
        try {
            val req = Request.Builder()
                .url("$baseUrl/api/mcp/github/connect")
                .addHeader("Accept", "application/json")
                .addHeader("Authorization", "Bearer $idToken")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val err = parseJsonError(raw) ?: "Sign-in request failed (HTTP ${resp.code})"
                    return@withContext Result.failure(IOException(err))
                }
                val obj = jsonParser.parseToJsonElement(raw).jsonObject
                val authUrl = (obj["authorizationUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (authUrl.isEmpty() || !McpOAuthDiscoveryParser.isSafeEndpointUrl(authUrl, allowLocalHttp = false)) {
                    return@withContext Result.failure(IOException("Backend returned an invalid authorization URL."))
                }
                Result.success(authUrl)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IOException(e.message?.take(140) ?: "Unable to reach GitHub sign-in server.", e))
        }
    }

    suspend fun fetchConnectionStatuses(): Result<List<BackendConnectionStatus>> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext Result.success(emptyList())
        val idToken = fetchFirebaseIdToken() ?: return@withContext Result.success(emptyList())
        try {
            val req = Request.Builder()
                .url("$baseUrl/api/mcp/connections/status")
                .addHeader("Accept", "application/json")
                .addHeader("Authorization", "Bearer $idToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("Status check failed (HTTP ${resp.code})"))
                }
                val obj = jsonParser.parseToJsonElement(raw).jsonObject
                val arr = obj["connections"] as? JsonArray ?: JsonArray(emptyList())
                val out = arr.mapNotNull { elem ->
                    val item = elem as? JsonObject ?: return@mapNotNull null
                    val provider = (item["provider"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val connected = (item["connected"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false
                    if (provider.isEmpty()) null else BackendConnectionStatus(provider, connected)
                }
                Result.success(out)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listToolsViaProxy(
        serverId: String,
        provider: String
    ): Result<List<McpToolSpec>> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider()
            ?: return@withContext Result.failure(IllegalStateException("Backend proxy is not configured."))
        val idToken = fetchFirebaseIdToken()
            ?: return@withContext Result.failure(IllegalStateException("Sign in with Google required."))
        val body = buildJsonObject {
            put("provider", provider)
            put("method", "tools/list")
            put("params", buildJsonObject {})
        }.toString()
        try {
            val req = Request.Builder()
                .url("$baseUrl/api/mcp/proxy")
                .addHeader("Accept", "application/json")
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", "Bearer $idToken")
                .post(body.toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 401) {
                    return@withContext Result.failure(IOException("Sign in again to reconnect $provider."))
                }
                if (!resp.isSuccessful) {
                    val err = parseJsonError(raw) ?: "Proxy tools/list failed (HTTP ${resp.code})"
                    return@withContext Result.failure(IOException(err))
                }
                val root = jsonParser.parseToJsonElement(raw).jsonObject
                val resultObj = root["result"] as? JsonObject ?: root
                val toolsArr = resultObj["tools"] as? JsonArray ?: JsonArray(emptyList())
                val specs = toolsArr.mapNotNull { elem ->
                    val t = elem as? JsonObject ?: return@mapNotNull null
                    val name = (t["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    if (name.isEmpty()) return@mapNotNull null
                    val desc = (t["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().take(180)
                    val props = ((t["inputSchema"] as? JsonObject)?.get("properties") as? JsonObject)
                        ?.keys
                        ?.take(6)
                        ?.joinToString(", ")
                        .orEmpty()
                    McpToolSpec(name = name, description = desc, serverId = serverId, inputSummary = props)
                }
                Result.success(specs)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IOException(e.message?.take(140) ?: "Failed to load tools from backend proxy.", e))
        }
    }

    suspend fun callToolViaProxy(
        provider: String,
        toolName: String,
        argumentsJson: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider()
            ?: return@withContext Result.failure(IllegalStateException("Backend proxy is not configured."))
        val idToken = fetchFirebaseIdToken()
            ?: return@withContext Result.failure(IllegalStateException("Sign in with Google required."))
        val argsElement = runCatching {
            if (argumentsJson.isBlank()) buildJsonObject {} else jsonParser.parseToJsonElement(argumentsJson).jsonObject
        }.getOrElse {
            return@withContext Result.failure(IllegalArgumentException("Invalid JSON arguments for tool '$toolName'."))
        }
        val body = buildJsonObject {
            put("provider", provider)
            put("method", "tools/call")
            put(
                "params",
                buildJsonObject {
                    put("name", toolName)
                    put("arguments", argsElement)
                }
            )
        }.toString()
        try {
            val req = Request.Builder()
                .url("$baseUrl/api/mcp/proxy")
                .addHeader("Accept", "application/json")
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", "Bearer $idToken")
                .post(body.toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val err = parseJsonError(raw) ?: "Backend tool call failed (HTTP ${resp.code})"
                    return@withContext Result.failure(IOException(err))
                }
                val root = jsonParser.parseToJsonElement(raw).jsonObject
                val resultObj = root["result"] as? JsonObject ?: return@withContext Result.success("Tool completed.")
                val contentArr = resultObj["content"] as? JsonArray ?: return@withContext Result.success(resultObj.toString().take(3_000))
                val parts = contentArr.mapNotNull { elem ->
                    val item = elem as? JsonObject ?: return@mapNotNull null
                    (item["text"] as? JsonPrimitive)?.contentOrNull ?: item.toString()
                }
                Result.success(parts.joinToString("\n").trim().ifBlank { "Tool completed." }.take(3_000))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IOException(e.message?.take(160) ?: "Backend tool call failed.", e))
        }
    }

    suspend fun disconnectProvider(provider: String): Result<Unit> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider() ?: return@withContext Result.success(Unit)
        val idToken = fetchFirebaseIdToken() ?: return@withContext Result.success(Unit)
        val safeProvider = provider.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "")
        if (safeProvider.isEmpty()) return@withContext Result.success(Unit)
        try {
            val req = Request.Builder()
                .url("$baseUrl/api/mcp/connections/$safeProvider")
                .addHeader("Authorization", "Bearer $idToken")
                .delete()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 404) Result.success(Unit)
                else Result.failure(IOException("Disconnect failed (HTTP ${resp.code})"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun fetchFirebaseIdToken(): String? = try {
        Firebase.auth.currentUser?.getIdToken(false)?.await()?.token?.takeIf { it.isNotBlank() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun parseJsonError(raw: String): String? = runCatching {
        val obj = jsonParser.parseToJsonElement(raw).jsonObject
        (obj["error"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    companion object {
        fun parseBackendCallback(callbackUriString: String): BackendCallbackStatus {
            val uri = runCatching { URI(callbackUriString) }.getOrNull()
                ?: return BackendCallbackStatus(isBackendCallback = false)
            val params = linkedMapOf<String, String>()
            uri.rawQuery.orEmpty().split('&').forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                    val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                    params[key] = value
                }
            }
            if (params.containsKey("code")) {
                return BackendCallbackStatus(isBackendCallback = false)
            }
            val provider = params["provider"]?.takeIf { it.isNotBlank() }
            val status = params["status"]?.takeIf { it.isNotBlank() }
            val error = params["error"]?.takeIf { it.isNotBlank() }
            val isBackend = provider != null && (status != null || error != null)
            return BackendCallbackStatus(
                isBackendCallback = isBackend,
                provider = provider,
                status = status,
                error = error
            )
        }
    }
}
