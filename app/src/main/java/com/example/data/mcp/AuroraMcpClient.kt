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
    val sessionId: String? = null
)

/**
 * Real Model Context Protocol (MCP) Streamable HTTP JSON-RPC 2.0 client plus built-in
 * keyless Jarvis tool connectors (Device Diagnostics, Live Weather, Markets, World Time, Web Search).
 */
class AuroraMcpClient(
    context: Context,
    private val weatherRepository: WeatherRepository,
    private val searchAndMapRepository: RealSearchAndMapRepository,
    private val realTimeCardDataRepository: RealTimeCardDataRepository,
    private val deviceActionController: DeviceActionController
) {
    private val registryFile = File(context.applicationContext.filesDir, "aurora_mcp_servers.json")
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val rpcId = AtomicInteger(1)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    private val _servers = MutableStateFlow<List<McpServerRecord>>(emptyList())
    val servers: StateFlow<List<McpServerRecord>> = _servers.asStateFlow()

    init {
        loadCustomServers()
    }

    fun getBuiltInTools(): List<McpToolSpec> = listOf(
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

    fun hasEnabledRemoteTools(): Boolean = getAllConnectedRemoteTools().isNotEmpty()

    fun buildRemoteToolsContextSummary(): String {
        val activeTools = getAllConnectedRemoteTools()
        if (activeTools.isEmpty()) return ""
        val lines = activeTools.take(24).joinToString("\n") { t ->
            val argsHint = if (t.inputSummary.isNotBlank()) " args: ${t.inputSummary}" else ""
            "- serverId='${t.serverId}' toolName='${t.name}': ${t.description}$argsHint"
        }
        return "\n\n[CONNECTED REMOTE MCP TOOLS — invoke via callMcpTool(serverId, toolName, argumentsJson)]\n$lines"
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

    suspend fun connectAndRegisterServer(
        name: String,
        rawUrl: String,
        existingId: String? = null
    ): Result<McpServerRecord> = withContext(Dispatchers.IO) {
        val cleanName = name.trim().take(80).ifBlank { "Custom MCP Server" }
        val validUrl = validateEndpointUrl(rawUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Use a valid HTTPS MCP endpoint URL (HTTP allowed only for localhost).")
            )

        val serverId = existingId ?: "mcp_${System.currentTimeMillis()}"
        val testingRecord = McpServerRecord(
            id = serverId,
            name = cleanName,
            endpointUrl = validUrl,
            enabled = true,
            status = McpConnectionState.TESTING
        )
        upsertServer(testingRecord)

        val startMs = System.currentTimeMillis()
        try {
            val initResult = sendJsonRpc(
                url = validUrl,
                sessionId = null,
                method = "initialize",
                params = JSONObject().apply {
                    put("protocolVersion", MCP_PROTOCOL_VERSION)
                    put("capabilities", JSONObject())
                    put(
                        "clientInfo",
                        JSONObject().apply {
                            put("name", "AURORA-Android")
                            put("version", "2.0")
                        }
                    )
                }
            )
            val sessionId = initResult.sessionId

            // Send best-effort notifications/initialized (some servers expect it before tools/list)
            runCatching {
                sendNotification(validUrl, sessionId, "notifications/initialized")
            }

            val toolsResp = sendJsonRpc(
                url = validUrl,
                sessionId = sessionId,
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
                sessionId = sessionId
            )
            upsertServer(connected)
            saveCustomServers()
            Result.success(connected)
        } catch (e: Exception) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val errMsg = e.message?.take(120) ?: "Unable to reach MCP endpoint"
            Log.w(TAG, "MCP handshake failed for $validUrl: $errMsg")
            val failed = McpServerRecord(
                id = serverId,
                name = cleanName,
                endpointUrl = validUrl,
                enabled = true,
                status = McpConnectionState.ERROR,
                latencyMs = latency,
                lastError = errMsg,
                tools = emptyList()
            )
            upsertServer(failed)
            saveCustomServers()
            Result.failure(IOException(errMsg, e))
        }
    }

    suspend fun testExistingServer(serverId: String): Result<McpServerRecord> {
        val current = _servers.value.find { it.id == serverId }
            ?: return Result.failure(IllegalArgumentException("Server not found"))
        return connectAndRegisterServer(current.name, current.endpointUrl, existingId = current.id)
    }

    fun setServerEnabled(serverId: String, enabled: Boolean) {
        _servers.value = _servers.value.map {
            if (it.id == serverId) it.copy(enabled = enabled) else it
        }
        saveCustomServers()
    }

    fun removeServer(serverId: String) {
        _servers.value = _servers.value.filterNot { it.id == serverId }
        saveCustomServers()
    }

    suspend fun callRemoteTool(
        serverId: String,
        toolName: String,
        argumentsJson: String
    ): String = withContext(Dispatchers.IO) {
        val server = _servers.value.find { it.id == serverId && it.enabled }
            ?: return@withContext "Error: MCP server '$serverId' is not connected or is disabled."
        val argsObj = runCatching {
            if (argumentsJson.isBlank()) JSONObject() else JSONObject(argumentsJson)
        }.getOrElse {
            return@withContext "Error: Invalid JSON arguments for tool '$toolName'."
        }

        return@withContext try {
            val resp = sendJsonRpc(
                url = server.endpointUrl,
                sessionId = server.sessionId,
                method = "tools/call",
                params = JSONObject().apply {
                    put("name", toolName)
                    put("arguments", argsObj)
                }
            )
            extractToolCallText(resp.json)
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
        if (!sessionId.isNullOrBlank()) {
            reqBuilder.addHeader("Mcp-Session-Id", sessionId)
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val nextSessionId = resp.header("Mcp-Session-Id") ?: sessionId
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

            // Support both plain JSON and SSE (text/event-stream) MCP responses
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

    private fun sendNotification(url: String, sessionId: String?, method: String) {
        val bodyJson = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("method", method)
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json, text/event-stream")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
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
                    if (s.lastError != null) put("lastError", s.lastError)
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
                val state = runCatching {
                    McpConnectionState.valueOf(obj.optString("status", "IDLE"))
                }.getOrDefault(McpConnectionState.IDLE)
                out.add(
                    McpServerRecord(
                        id = id,
                        name = obj.optString("name", "Custom MCP"),
                        endpointUrl = url,
                        enabled = obj.optBoolean("enabled", true),
                        status = state,
                        latencyMs = obj.optLong("latencyMs", 0L),
                        lastError = obj.optString("lastError").takeIf { it.isNotBlank() },
                        tools = tools
                    )
                )
            }
            _servers.value = out
        }
    }
}
