package com.example.data.engines

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "CartesiaVoiceEngine"
private const val OPTIONAL_EMPTY_SENTINEL = "__AURORA_OPTIONAL_EMPTY__"
private const val DEFAULT_PLACEHOLDER = "CARTESIA_API_KEY_DEFAULT_VALUE"
private const val CARTESIA_BYTES_URL = "https://api.cartesia.ai/tts/bytes"
private const val CARTESIA_VERSION = "2024-06-10"
private const val CARTESIA_MODEL_ID = "sonic-3"

sealed interface CloudTtsResult {
    data class Success(val audioFile: File) : CloudTtsResult
    data class Exhausted(val httpCode: Int) : CloudTtsResult
    data class Unavailable(val reason: String) : CloudTtsResult
}

/**
 * Tier 1 Text-to-Speech engine using Cartesia sonic-3 via OkHttp and BuildConfig.CARTESIA_API_KEY.
 * Synthesizes MP3 audio bytes to a temporary cache file for seamless playback inside
 * VoiceAssistantEngine's sentence queue. Never logs API keys or exposes provider names to UI.
 */
class CartesiaVoiceEngine private constructor(context: Context) {

    private val cacheDir: File = context.applicationContext.cacheDir
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    fun isConfigured(): Boolean = readApiKey() != null

    suspend fun synthesize(
        text: String,
        voiceIndex: Int
    ): CloudTtsResult = withContext(Dispatchers.IO) {
        val apiKey = readApiKey() ?: return@withContext CloudTtsResult.Unavailable("Key unset")
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return@withContext CloudTtsResult.Unavailable("Blank text")

        val voiceId = resolveVoiceId(voiceIndex)
        var outFile: File? = null
        try {
            val payload = JSONObject().apply {
                put("model_id", CARTESIA_MODEL_ID)
                put("transcript", cleanText)
                put(
                    "voice",
                    JSONObject().apply {
                        put("mode", "id")
                        put("id", voiceId)
                    }
                )
                put(
                    "output_format",
                    JSONObject().apply {
                        put("container", "mp3")
                        put("bit_rate", 128000)
                        put("sample_rate", 44100)
                    }
                )
            }

            val request = Request.Builder()
                .url(CARTESIA_BYTES_URL)
                .addHeader("X-API-Key", apiKey)
                .addHeader("Cartesia-Version", CARTESIA_VERSION)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                if (code == 401 || code == 402 || code == 403 || code == 429) {
                    Log.w(TAG, "Tier 1 quota/auth status HTTP $code; marking exhausted for session")
                    return@withContext CloudTtsResult.Exhausted(code)
                }
                if (!response.isSuccessful) {
                    Log.w(TAG, "Tier 1 HTTP $code")
                    return@withContext CloudTtsResult.Unavailable("HTTP $code")
                }

                val body = response.body ?: throw IOException("Empty audio body")
                val target = File(cacheDir, "aurora_t1_${System.nanoTime()}.mp3")
                outFile = target
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (!target.exists() || target.length() == 0L) {
                    throw IOException("Empty output file")
                }
                CloudTtsResult.Success(target)
            }
        } catch (e: Exception) {
            runCatching { outFile?.delete() }
            Log.w(TAG, "Tier 1 request failed: ${e.javaClass.simpleName}")
            CloudTtsResult.Unavailable(e.javaClass.simpleName)
        }
    }

    private fun readApiKey(): String? {
        val raw = runCatching { BuildConfig.CARTESIA_API_KEY }.getOrNull().orEmpty().trim()
        if (raw.isEmpty() ||
            raw == OPTIONAL_EMPTY_SENTINEL ||
            raw == DEFAULT_PLACEHOLDER ||
            raw.startsWith("YOUR_")
        ) {
            return null
        }
        return raw
    }

    companion object {
        private val VOICE_IDS = listOf(
            "9626c31c-bec5-4cca-baa8-f8ba9e84c8bc", // Voice 1 (Nova)
            "f786b574-daa5-4673-aa0c-cbe3e8534c02", // Voice 2 (Orion)
            "a0e99841-438c-4a64-b679-ae501e7d6091", // Voice 3 (Lyra)
            "79a125e8-cd45-4c13-8a67-188112f4dd22"  // Voice 4 (Atlas)
        )

        @Volatile private var instance: CartesiaVoiceEngine? = null

        fun getInstance(context: Context): CartesiaVoiceEngine {
            return instance ?: synchronized(this) {
                instance ?: CartesiaVoiceEngine(context).also { instance = it }
            }
        }

        fun resolveVoiceId(voiceIndex: Int): String =
            VOICE_IDS[voiceIndex.coerceIn(0, VOICE_IDS.lastIndex)]
    }
}
