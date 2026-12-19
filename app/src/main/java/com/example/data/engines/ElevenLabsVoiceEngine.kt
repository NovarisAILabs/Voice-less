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

private const val TAG = "ElevenLabsVoiceEngine"
private const val OPTIONAL_EMPTY_SENTINEL = "__AURORA_OPTIONAL_EMPTY__"
private const val DEFAULT_PLACEHOLDER = "ELEVENLABS_API_KEY_DEFAULT_VALUE"
private const val BASE_URL = "https://api.elevenlabs.io/v1/text-to-speech"
private const val MODEL_ID = "eleven_flash_v2_5"

/**
 * Tier 2 Text-to-Speech engine using ElevenLabs eleven_flash_v2_5 streaming endpoint
 * backed by OkHttp and BuildConfig.ELEVENLABS_API_KEY. Never logs keys or exposes provider names.
 */
class ElevenLabsVoiceEngine private constructor(context: Context) {

    private val cacheDir: File = context.applicationContext.cacheDir
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    fun isConfigured(): Boolean = readApiKey() != null

    suspend fun synthesizeStream(
        text: String,
        voiceIndex: Int,
        mood: String = "neutral"
    ): CloudTtsResult = withContext(Dispatchers.IO) {
        val apiKey = readApiKey() ?: return@withContext CloudTtsResult.Unavailable("Key unset")
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return@withContext CloudTtsResult.Unavailable("Blank text")

        val voiceId = resolveVoiceId(voiceIndex)
        var outFile: File? = null
        try {
            val payload = JSONObject().apply {
                put("text", cleanText)
                put("model_id", MODEL_ID)
                put(
                    "voice_settings",
                    JSONObject().apply {
                        val expressive = mood in setOf("laughing", "surprised", "celebratory", "curious")
                        put("stability", if (mood == "empathetic") 0.72 else if (expressive) 0.42 else 0.55)
                        put("similarity_boost", 0.75)
                        // ElevenLabs style is a supported 0..1 expressiveness control.
                        put("style", when (mood) {
                            "laughing", "celebratory" -> 0.55
                            "surprised", "curious" -> 0.40
                            "empathetic" -> 0.20
                            else -> 0.0
                        })
                    }
                )
            }

            val url = "$BASE_URL/$voiceId/stream"
            val request = Request.Builder()
                .url(url)
                .addHeader("xi-api-key", apiKey)
                .addHeader("Accept", "audio/mpeg")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                if (code == 401 || code == 402 || code == 403 || code == 429) {
                    Log.w(TAG, "Tier 2 quota/auth status HTTP $code; marking exhausted for session")
                    return@withContext CloudTtsResult.Exhausted(code)
                }
                if (!response.isSuccessful) {
                    Log.w(TAG, "Tier 2 HTTP $code")
                    return@withContext CloudTtsResult.Unavailable("HTTP $code")
                }

                val body = response.body ?: throw IOException("Empty audio stream")
                val target = File(cacheDir, "aurora_t2_${System.nanoTime()}.mp3")
                outFile = target
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (!target.exists() || target.length() == 0L) {
                    throw IOException("Empty output stream file")
                }
                CloudTtsResult.Success(target)
            }
        } catch (e: Exception) {
            runCatching { outFile?.delete() }
            Log.w(TAG, "Tier 2 request failed: ${e.javaClass.simpleName}")
            CloudTtsResult.Unavailable(e.javaClass.simpleName)
        }
    }

    private fun readApiKey(): String? {
        val raw = runCatching { BuildConfig.ELEVENLABS_API_KEY }.getOrNull().orEmpty().trim()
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
            "21m00Tcm4TlvDq8ikWAM", // Voice 1 (Nova)
            "EXAVITQu4vr4xnSDxMaL", // Voice 2 (Orion)
            "TxGEqnHWrfWFTfGW9XjX", // Voice 3 (Lyra)
            "pNInz6obpgDQGcFmaJgB"  // Voice 4 (Atlas)
        )

        @Volatile private var instance: ElevenLabsVoiceEngine? = null

        fun getInstance(context: Context): ElevenLabsVoiceEngine {
            return instance ?: synchronized(this) {
                instance ?: ElevenLabsVoiceEngine(context).also { instance = it }
            }
        }

        fun resolveVoiceId(voiceIndex: Int): String =
            VOICE_IDS[voiceIndex.coerceIn(0, VOICE_IDS.lastIndex)]
    }
}
