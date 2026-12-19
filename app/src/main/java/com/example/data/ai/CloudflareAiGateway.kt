package com.example.data.ai

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Server-side Gemini-primary/Groq-fallback gateway.
 *
 * Provider credentials deliberately never enter the Android application.
 */
internal class CloudflareAiGateway(
    private val endpoint: String = DEFAULT_ENDPOINT,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(55, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .build()
) {
    data class Reply(
        val text: String,
        val provider: String,
        val model: String,
        val fallbackUsed: Boolean
    )

    suspend fun complete(messages: List<Message>, systemInstruction: String): Reply {
        require(messages.isNotEmpty()) { "A chat request needs at least one message." }
        val payload = JSONObject()
            .put("messages", JSONArray().apply {
                messages.takeLast(20).forEach { message ->
                    put(JSONObject()
                        .put("role", if (message.isAssistant) "assistant" else "user")
                        .put("content", message.content.take(MAX_MESSAGE_CHARS)))
                }
            })
            .put("systemInstruction", systemInstruction.take(6000))

        val request = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()

        val response = client.newCall(request).await()
        response.use {
            val raw = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                    ?.takeIf(String::isNotBlank)
                    ?: "Cloudflare AI gateway returned HTTP ${it.code}."
                throw IOException(detail)
            }
            val json = JSONObject(raw)
            if (!json.optBoolean("ok", false)) {
                throw IOException(json.optString("error").ifBlank { "Cloudflare AI gateway request failed." })
            }
            val text = json.optString("text").trim()
            if (text.isBlank()) throw IOException("Cloudflare AI gateway returned an empty response.")
            return Reply(
                text = text,
                provider = json.optString("provider", "unknown"),
                model = json.optString("model", "unknown"),
                fallbackUsed = json.optBoolean("fallbackUsed", false)
            )
        }
    }

    data class Message(val content: String, val isAssistant: Boolean = false)

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }

            override fun onResponse(call: Call, response: Response) {
                if (continuation.isActive) {
                    continuation.resume(response) { _, value, _ -> value.close() }
                } else {
                    response.close()
                }
            }
        })
    }

    companion object {
        const val DEFAULT_ENDPOINT = "https://voice-less.schoolershubit5.workers.dev/v1/chat"
        private const val MAX_MESSAGE_CHARS = 12_000
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
