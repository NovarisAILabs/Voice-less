package com.example.data.engines

import android.content.Context
import android.os.StatFs
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.max

/**
 * On-device Kokoro TTS runtime.
 *
 * Model assets are downloaded only when prepareModel() is explicitly called.
 * No cloud TTS endpoint, API key, account, or billing is used.
 */
class AuroraKokoroVoiceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val modelDir = File(appContext.filesDir, "aurora/voice/kokoro-en-v0_19")
    private val archiveFile = File(appContext.cacheDir, "kokoro-en-v0_19.tar.bz2")
    private val modelFile get() = File(modelDir, "model.onnx")
    private val voicesFile get() = File(modelDir, "voices.bin")
    private val tokensFile get() = File(modelDir, "tokens.txt")
    private val lexiconFile get() = File(modelDir, "lexicon-en-us.txt")

    @Volatile private var runtime: OfflineTts? = null

    enum class Style(val speed: Float, val punctuation: String) {
        NATURAL(1.0f, ""),
        CALM(0.94f, ""),
        ENERGETIC(1.04f, "!"),
        STORYTELLING(0.96f, "…")
    }

    data class Voice(val id: Int, val name: String, val label: String)

    companion object {
        private const val MODEL_ARCHIVE_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-en-v0_19.tar.bz2"
        private const val LEXICON_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/lexicon-en-us.txt"
        private const val MAX_ARCHIVE_BYTES = 420L * 1024L * 1024L
        private const val MAX_MODEL_BYTES = 420L * 1024L * 1024L
        private const val MAX_INPUT_CHARS = 6000

        // Kokoro English v0.19 speaker IDs published with the model.
        val voices = listOf(
            Voice(0, "af", "American female"),
            Voice(1, "af_bella", "Bella"),
            Voice(2, "af_nicole", "Nicole"),
            Voice(3, "af_sarah", "Sarah"),
            Voice(4, "af_sky", "Sky"),
            Voice(5, "am_adam", "Adam"),
            Voice(6, "am_michael", "Michael"),
            Voice(7, "bf_emma", "Emma"),
            Voice(8, "bf_isabella", "Isabella"),
            Voice(9, "bm_george", "George"),
            Voice(10, "bm_lewis", "Lewis")
        )
    }

    fun isModelInstalled(): Boolean =
        modelFile.isFile && voicesFile.isFile && tokensFile.isFile && lexiconFile.isFile

    /** Downloads and safely extracts the official sherpa-onnx Kokoro English model. */
    suspend fun prepareModel(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (isModelInstalled()) return@runCatching Unit
            val stat = StatFs(appContext.filesDir.absolutePath)
            val required = 700L * 1024L * 1024L
            check(stat.availableBytes >= required) {
                "Kokoro needs about 700 MB of temporary and installed storage. Free some space and retry."
            }
            modelDir.mkdirs()
            download(MODEL_ARCHIVE_URL, archiveFile, MAX_ARCHIVE_BYTES)
            val wanted = setOf("model.onnx", "voices.bin", "tokens.txt")
            TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archiveFile)))).use { tar ->
                var entry = tar.nextTarEntry
                while (entry != null) {
                    val name = entry.name.replace('\\\\', '/').substringAfterLast('/')
                    if (!entry.isDirectory && name in wanted) {
                        val target = File(modelDir, name).canonicalFile
                        check(target.parentFile == modelDir.canonicalFile) { "Invalid model archive path." }
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val count = tar.read(buffer)
                                if (count < 0) break
                                total += count
                                check(total <= MAX_MODEL_BYTES) { "Model archive entry exceeds its size limit." }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    entry = tar.nextTarEntry
                }
            }
            download(LEXICON_URL, lexiconFile, 8L * 1024L * 1024L)
            check(modelFile.length() > 10L * 1024L * 1024L && voicesFile.length() > 100_000L && tokensFile.length() > 100L) {
                "The downloaded Kokoro model package is incomplete."
            }
            archiveFile.delete()
            Unit
        }.onFailure {
            archiveFile.delete()
            modelDir.deleteRecursively()
        }
    }

    /** Synthesizes expressive, sentence-aware audio and writes a normalized PCM WAV. */
    suspend fun synthesize(
        text: String,
        voiceId: Int = 0,
        style: Style = Style.NATURAL
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = normalizeText(text)
            require(cleaned.isNotBlank()) { "Text to speak is required." }
            require(cleaned.length <= MAX_INPUT_CHARS) { "Voice input is limited to 6,000 characters." }
            require(voices.any { it.id == voiceId }) { "Unknown Kokoro voice ID." }
            check(isModelInstalled()) { "Kokoro model is not installed. Call prepareModel() first; the download is about 330 MB." }

            val tts = runtime ?: createRuntime().also { runtime = it }
            val pieces = splitIntoNaturalChunks(cleaned, 360)
            val generated = ArrayList<Pair<FloatArray, Int>>(pieces.size)
            pieces.forEach { piece ->
                val audio = tts.generate(piece, voiceId, style.speed)
                require(audio.samples.isNotEmpty() && audio.sampleRate > 0) { "Kokoro returned empty audio." }
                generated += audio.samples to audio.sampleRate
            }
            val sampleRate = generated.first().second
            require(generated.all { it.second == sampleRate }) { "Kokoro returned inconsistent sample rates." }
            val silence = FloatArray((sampleRate * 0.12f).toInt())
            val samples = ArrayList<Float>((generated.sumOf { it.first.size } + silence.size * (generated.size - 1)))
            generated.forEachIndexed { index, part ->
                if (index > 0) silence.forEach(samples::add)
                part.first.forEach(samples::add)
            }
            val peak = samples.maxOfOrNull { kotlin.math.abs(it) } ?: 0f
            val gain = if (peak > 0.0001f) minOf(0.89f / peak, 1.8f) else 1f
            val output = File(appContext.cacheDir, "aurora_kokoro_${System.currentTimeMillis()}.wav")
            writeWav(output, samples, sampleRate, gain)
            output
        }
    }

    fun release() {
        runtime?.release()
        runtime = null
    }

    private fun createRuntime(): OfflineTts {
        val kokoro = OfflineTtsKokoroModelConfig.builder()
            .setModel(modelFile.absolutePath)
            .setVoices(voicesFile.absolutePath)
            .setTokens(tokensFile.absolutePath)
            .setLexicon(lexiconFile.absolutePath)
            .setLang("en-us")
            .setLengthScale(1.0f)
            .build()
        val model = OfflineTtsModelConfig.builder()
            .setKokoro(kokoro)
            .setNumThreads(2)
            .setProvider("cpu")
            .setDebug(false)
            .build()
        val config = OfflineTtsConfig.builder()
            .setModel(model)
            .setMaxNumSentences(2)
            .setSilenceScale(0.2f)
            .build()
        return OfflineTts(config)
    }

    private fun normalizeText(input: String): String {
        return input
            .replace(Regex("\\s+"), " ")
            .replace(Regex("([!?.,])\\1{2,}"), "$1$1")
            .replace(Regex("([.!?])([A-Za-z])"), "$1 $2")
            .trim()
    }

    private fun splitIntoNaturalChunks(text: String, limit: Int): List<String> {
        if (text.length <= limit) return listOf(text)
        val sentences = Regex("(?<=[.!?;:])\\s+").split(text)
        val chunks = mutableListOf<String>()
        var current = StringBuilder()
        for (sentence in sentences) {
            var remaining = sentence.trim()
            while (remaining.length > limit) {
                val boundary = remaining.lastIndexOf(' ', limit).takeIf { it > limit / 2 } ?: limit
                val part = remaining.substring(0, boundary).trim()
                if (part.isNotEmpty()) {
                    if (current.isNotEmpty()) { chunks += current.toString(); current = StringBuilder() }
                    chunks += part
                }
                remaining = remaining.substring(boundary).trim()
            }
            if (remaining.isNotEmpty()) {
                if (current.isNotEmpty() && current.length + remaining.length + 1 > limit) {
                    chunks += current.toString()
                    current = StringBuilder()
                }
                if (current.isNotEmpty()) current.append(' ')
                current.append(remaining)
            }
        }
        if (current.isNotEmpty()) chunks += current.toString()
        return chunks
    }

    private fun download(url: String, target: File, maxBytes: Long) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "AURORA-Android/2.0")
        }
        try {
            connection.connect()
            check(connection.responseCode in 200..299) { "Model download failed (HTTP ${connection.responseCode})." }
            val length = connection.contentLengthLong
            check(length <= 0L || length <= maxBytes) { "Download exceeds the configured size limit." }
            BufferedInputStream(connection.inputStream).use { input ->
                BufferedOutputStream(FileOutputStream(target)).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= maxBytes) { "Download exceeded the configured size limit." }
                        output.write(buffer, 0, count)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun writeWav(file: File, samples: List<Float>, sampleRate: Int, gain: Float) {
        val dataBytes = samples.size * 2
        DataOutputStream(BufferedOutputStream(FileOutputStream(file))).use { out ->
            fun writeLeShort(value: Int) { out.writeByte(value and 0xff); out.writeByte((value shr 8) and 0xff) }
            fun writeLeInt(value: Int) {
                out.writeByte(value and 0xff); out.writeByte((value shr 8) and 0xff)
                out.writeByte((value shr 16) and 0xff); out.writeByte((value shr 24) and 0xff)
            }
            out.writeBytes("RIFF"); writeLeInt(36 + dataBytes); out.writeBytes("WAVE")
            out.writeBytes("fmt "); writeLeInt(16); writeLeShort(1); writeLeShort(1)
            writeLeInt(sampleRate); writeLeInt(sampleRate * 2); writeLeShort(2); writeLeShort(16)
            out.writeBytes("data"); writeLeInt(dataBytes)
            samples.forEach { sample ->
                val bounded = (sample * gain).coerceIn(-1f, 1f)
                writeLeShort((bounded * if (bounded < 0f) 32768f else 32767f).toInt())
            }
        }
    }
}
