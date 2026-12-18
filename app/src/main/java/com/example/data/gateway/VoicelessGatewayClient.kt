package com.example.data.gateway

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Authenticated client for the Voiceless Cloudflare Worker.
 *
 * Provider credentials remain in Worker secrets. The Android app sends only the
 * signed-in Firebase user's short-lived ID token.
 */
object VoicelessGatewayClient {
    private const val TAG = "VoicelessGateway"
    private const val JSON_TYPE = "application/json; charset=utf-8"
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(55, TimeUnit.SECONDS)
        .build()

    private fun baseUrl(): String = BuildConfig.VOICELESS_GATEWAY_URL.trim().trimEnd('/')

    private fun firebaseToken(): String {
        val user = Firebase.auth.currentUser ?: error("Sign in to use cloud fallback.")
        return Tasks.await(user.getIdToken(false)).token
            ?.takeIf { it.isNotBlank() }
            ?: error("Could not refresh the secure sign-in token.")
    }

    suspend fun generateText(systemInstruction: String, prompt: String): String =
        withContext(Dispatchers.IO) {
            val base = baseUrl()
            check(base.startsWith("https://")) { "Cloud AI fallback is not configured." }
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", systemInstruction))
                .put(JSONObject().put("role", "user").put("content", prompt))
            val payload = JSONObject()
                .put("messages", messages)
                .put("max_tokens", 1400)
                .put("temperature", 0.65)
            val request = Request.Builder()
                .url("$base/v1/chat")
                .header("Authorization", "Bearer ${firebaseToken()}")
                .post(payload.toString().toRequestBody(JSON_TYPE.toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.w(TAG, "Cloud AI fallback returned HTTP ${response.code}")
                    error("Cloud AI fallback unavailable (HTTP ${response.code}).")
                }
                val content = JSONObject(body).optString("content").trim()
                check(content.isNotEmpty()) { "Cloud AI fallback returned an empty response." }
                content
            }
        }

    suspend fun synthesize(
        context: Context,
        text: String,
        voice: String
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val base = baseUrl()
            check(base.startsWith("https://")) { "Cloud voice fallback is not configured." }
            require(text.isNotBlank() && text.length <= 500) {
                "Cloud Kokoro supports up to 500 characters per anonymous request."
            }
            val payload = JSONObject()
                .put("input", text)
                .put("voice", voice)
                .put("model", "kokoro")
            val request = Request.Builder()
                .url("$base/v1/tts")
                .header("Authorization", "Bearer ${firebaseToken()}")
                .post(payload.toString().toRequestBody(JSON_TYPE.toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Cloud voice fallback returned HTTP ${response.code}")
                    error("Cloud voice service unavailable (HTTP ${response.code}).")
                }
                val body = response.body ?: error("Cloud voice service returned no audio.")
                val contentType = response.header("Content-Type").orEmpty()
                check(contentType.startsWith("audio/")) {
                    "Cloud voice service returned an unexpected response."
                }
                val declaredLength = body.contentLength()
                check(declaredLength <= MAX_AUDIO_BYTES) { "Cloud voice response is too large." }
                val output = File.createTempFile("voiceless_cloud_", ".mp3", context.cacheDir)
                try {
                    body.byteStream().use { input ->
                        output.outputStream().buffered().use { sink ->
                            val buffer = ByteArray(16 * 1024)
                            var total = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                check(total <= MAX_AUDIO_BYTES) { "Cloud voice response exceeded its size limit." }
                                sink.write(buffer, 0, count)
                            }
                        }
                    }
                    check(output.length() > 128L) { "Cloud voice response was empty." }
                    output
                } catch (error: Exception) {
                    output.delete()
                    throw error
                }
            }
            Result.success(output)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private const val MAX_AUDIO_BYTES = 12L * 1024L * 1024L
}
