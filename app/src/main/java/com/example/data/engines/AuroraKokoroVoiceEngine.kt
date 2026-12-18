package com.example.data.engines

import android.content.Context
import android.os.StatFs
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

enum class KokoroInstallPhase {
    NOT_INSTALLED,
    DOWNLOADING_ARCHIVE,
    EXTRACTING_MODEL,
    DOWNLOADING_LEXICON,
    INSTALLED,
    ERROR
}

data class KokoroVoiceStatus(
    val phase: KokoroInstallPhase = KokoroInstallPhase.NOT_INSTALLED,
    val isInstalled: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val progress: Float = 0f,
    val installedSizeBytes: Long = 0L,
    val availableFreeBytes: Long = 0L,
    val requiredFreeBytes: Long = AuroraKokoroVoiceEngine.REQUIRED_FREE_BYTES,
    val estimatedDownloadBytes: Long = AuroraKokoroVoiceEngine.ESTIMATED_DOWNLOAD_BYTES,
    val statusMessage: String = "Not installed · ~330 MB download (~700 MB free space needed)",
    val errorMessage: String? = null
) {
    val isBusy: Boolean
        get() = phase == KokoroInstallPhase.DOWNLOADING_ARCHIVE ||
            phase == KokoroInstallPhase.EXTRACTING_MODEL ||
            phase == KokoroInstallPhase.DOWNLOADING_LEXICON
}

/**
 * On-device Kokoro TTS runtime powered by sherpa-onnx.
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
    // sherpa-onnx OfflineTts instances are native resources; serialize generation and release.
    private val synthesisMutex = Mutex()
    private val prepareMutex = Mutex()
    private val releaseScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(KokoroVoiceStatus())
    val status: StateFlow<KokoroVoiceStatus> = _status.asStateFlow()

    enum class Style(val speed: Float, val pauseMillis: Int) {
        NATURAL(1.0f, 120),
        CALM(0.94f, 180),
        ENERGETIC(1.04f, 70),
        STORYTELLING(0.96f, 220)
    }

    data class Voice(val id: Int, val name: String, val label: String)

    companion object {
        const val REQUIRED_FREE_BYTES = 700L * 1024L * 1024L
        const val ESTIMATED_DOWNLOAD_BYTES = 330L * 1024L * 1024L

        private const val VOICE_PREFS_NAME = "aurora_voice_prefs"
        private const val KEY_VOICE_NAME = "selected_voice"
        private const val KEY_SPEECH_SPEED = "speech_speed"

        private const val DEFAULT_HF_MANIFEST_URL =
            "https://huggingface.co/AuroraFoundation/aurora-voice-model/resolve/main/aurora-kokoro-manifest.json"
        private const val MODEL_ARCHIVE_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-en-v0_19.tar.bz2"
        private const val LEXICON_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/lexicon-en-us.txt"
        private const val MAX_ARCHIVE_BYTES = 420L * 1024L * 1024L
        private const val MAX_MODEL_BYTES = 420L * 1024L * 1024L
        private const val MAX_INPUT_CHARS = 6000

        @Volatile
        private var sharedInstance: AuroraKokoroVoiceEngine? = null

        fun getInstance(context: Context): AuroraKokoroVoiceEngine =
            sharedInstance ?: synchronized(this) {
                sharedInstance ?: AuroraKokoroVoiceEngine(context.applicationContext).also {
                    sharedInstance = it
                }
            }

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

        fun resolveVoiceIdForPreference(voiceSetting: String): Int {
            val normalized = voiceSetting.trim().lowercase(Locale.ROOT)
            if (normalized.isEmpty()) return 1
            return when (normalized) {
                "nova" -> 1 // af_bella (Warm)
                "orion" -> 5 // am_adam (Deep)
                "lyra" -> 4 // af_sky (Bright)
                "atlas" -> 9 // bm_george (Neutral/Crisp)
                else -> normalized.toIntOrNull()?.takeIf { id -> voices.any { it.id == id } }
                    ?: voices.firstOrNull {
                        it.name.equals(normalized, ignoreCase = true) ||
                            it.label.equals(normalized, ignoreCase = true)
                    }?.id
                    ?: 0
            }
        }

        fun clampSpeedMultiplier(speed: Float): Float = speed.coerceIn(0.6f, 1.8f)

        fun saveVoicePreferences(context: Context, voiceName: String, speechSpeed: Float) {
            context.applicationContext.getSharedPreferences(VOICE_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_VOICE_NAME, voiceName)
                .putFloat(KEY_SPEECH_SPEED, clampSpeedMultiplier(speechSpeed))
                .apply()
        }

        fun loadVoicePreferences(context: Context): Pair<Int, Float> {
            val prefs = context.applicationContext.getSharedPreferences(VOICE_PREFS_NAME, Context.MODE_PRIVATE)
            val voice = prefs.getString(KEY_VOICE_NAME, "Nova").orEmpty()
            val speed = prefs.getFloat(KEY_SPEECH_SPEED, 1.0f)
            return resolveVoiceIdForPreference(voice) to clampSpeedMultiplier(speed)
        }
    }

    init {
        refreshStatus()
    }

    fun isModelInstalled(): Boolean =
        modelFile.isFile && voicesFile.isFile && tokensFile.isFile && lexiconFile.isFile

    fun availableStorageBytes(): Long = runCatching {
        appContext.filesDir.mkdirs()
        StatFs(appContext.filesDir.absolutePath).availableBytes
    }.getOrDefault(0L)

    fun installedSizeBytes(): Long {
        if (!isModelInstalled()) return 0L
        return listOf(modelFile, voicesFile, tokensFile, lexiconFile).sumOf { file ->
            if (file.isFile) file.length() else 0L
        }
    }

    fun refreshStatus() {
        if (_status.value.isBusy) return
        val freeBytes = availableStorageBytes()
        val installed = isModelInstalled()
        val sizeBytes = if (installed) installedSizeBytes() else 0L
        _status.value = if (installed) {
            KokoroVoiceStatus(
                phase = KokoroInstallPhase.INSTALLED,
                isInstalled = true,
                downloadedBytes = sizeBytes,
                totalBytes = sizeBytes,
                progress = 1f,
                installedSizeBytes = sizeBytes,
                availableFreeBytes = freeBytes,
                statusMessage = "Installed offline (${formatMb(sizeBytes)}) · Primary neural voice active",
                errorMessage = null
            )
        } else {
            KokoroVoiceStatus(
                phase = KokoroInstallPhase.NOT_INSTALLED,
                isInstalled = false,
                downloadedBytes = 0L,
                totalBytes = ESTIMATED_DOWNLOAD_BYTES,
                progress = 0f,
                installedSizeBytes = 0L,
                availableFreeBytes = freeBytes,
                statusMessage = "Not installed · ~330 MB download (~700 MB free space needed)",
                errorMessage = null
            )
        }
    }

    /** Downloads and safely extracts the official sherpa-onnx Kokoro English model with live progress. */
    suspend fun prepareModel(): Result<Unit> = withContext(Dispatchers.IO) {
        prepareMutex.withLock {
            runCatching {
                if (isModelInstalled()) {
                    refreshStatus()
                    return@runCatching Unit
                }
                val freeBytes = availableStorageBytes()
                check(freeBytes >= REQUIRED_FREE_BYTES) {
                    "Kokoro needs about 700 MB of temporary and installed storage (available: ${formatMb(freeBytes)}). Free some space and retry."
                }
                modelDir.mkdirs()

                _status.value = KokoroVoiceStatus(
                    phase = KokoroInstallPhase.DOWNLOADING_ARCHIVE,
                    isInstalled = false,
                    downloadedBytes = 0L,
                    totalBytes = ESTIMATED_DOWNLOAD_BYTES,
                    progress = 0f,
                    availableFreeBytes = freeBytes,
                    statusMessage = "Connecting to Kokoro neural voice mirror..."
                )

                // Hugging Face is primary; the official upstream release remains a fallback mirror.
                val manifest = runCatching { fetchRemoteManifest() }.getOrNull()
                var lastEmitAt = 0L
                downloadWithFallback(
                    manifest?.archiveUrl,
                    archiveFile,
                    MAX_ARCHIVE_BYTES,
                    manifest?.archiveBytes,
                    manifest?.archiveSha256,
                    MODEL_ARCHIVE_URL
                ) { downloaded, total ->
                    val now = System.currentTimeMillis()
                    if (now - lastEmitAt >= 150L || (total > 0L && downloaded >= total)) {
                        lastEmitAt = now
                        val denominator = if (total > 0L) total else ESTIMATED_DOWNLOAD_BYTES
                        val rawProgress = (downloaded.toFloat() / denominator.toFloat()).coerceIn(0f, 1f)
                        _status.value = KokoroVoiceStatus(
                            phase = KokoroInstallPhase.DOWNLOADING_ARCHIVE,
                            isInstalled = false,
                            downloadedBytes = downloaded,
                            totalBytes = denominator,
                            progress = rawProgress * 0.85f,
                            availableFreeBytes = freeBytes,
                            statusMessage = "Downloading Kokoro model (${formatMb(downloaded)} / ${formatMb(denominator)})"
                        )
                    }
                }

                _status.value = KokoroVoiceStatus(
                    phase = KokoroInstallPhase.EXTRACTING_MODEL,
                    isInstalled = false,
                    downloadedBytes = archiveFile.length(),
                    totalBytes = archiveFile.length(),
                    progress = 0.87f,
                    availableFreeBytes = freeBytes,
                    statusMessage = "Extracting neural speech model files..."
                )

                val wanted = setOf("model.onnx", "voices.bin", "tokens.txt")
                var extractedCount = 0
                TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archiveFile)))).use { tar ->
                    var entry = tar.nextTarEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/').substringAfterLast('/')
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
                            extractedCount++
                            _status.value = _status.value.copy(
                                progress = 0.87f + (extractedCount / 3f) * 0.08f,
                                statusMessage = "Extracted $name ($extractedCount/3)..."
                            )
                        }
                        entry = tar.nextTarEntry
                    }
                }

                _status.value = KokoroVoiceStatus(
                    phase = KokoroInstallPhase.DOWNLOADING_LEXICON,
                    isInstalled = false,
                    downloadedBytes = 0L,
                    totalBytes = manifest?.lexiconBytes ?: (2L * 1024L * 1024L),
                    progress = 0.96f,
                    availableFreeBytes = freeBytes,
                    statusMessage = "Downloading US English pronunciation lexicon..."
                )

                downloadWithFallback(
                    manifest?.lexiconUrl,
                    lexiconFile,
                    8L * 1024L * 1024L,
                    manifest?.lexiconBytes,
                    manifest?.lexiconSha256,
                    LEXICON_URL
                ) { downloaded, total ->
                    val denominator = if (total > 0L) total else 1_500_000L
                    val ratio = (downloaded.toFloat() / denominator.toFloat()).coerceIn(0f, 1f)
                    _status.value = _status.value.copy(
                        progress = 0.96f + ratio * 0.04f,
                        statusMessage = "Downloading pronunciation lexicon..."
                    )
                }

                check(modelFile.length() > 10L * 1024L * 1024L && voicesFile.length() > 100_000L && tokensFile.length() > 100L) {
                    "The downloaded Kokoro model package is incomplete."
                }
                archiveFile.delete()

                val sizeBytes = installedSizeBytes()
                val updatedFree = availableStorageBytes()
                _status.value = KokoroVoiceStatus(
                    phase = KokoroInstallPhase.INSTALLED,
                    isInstalled = true,
                    downloadedBytes = sizeBytes,
                    totalBytes = sizeBytes,
                    progress = 1f,
                    installedSizeBytes = sizeBytes,
                    availableFreeBytes = updatedFree,
                    statusMessage = "Installed offline (${formatMb(sizeBytes)}) · Primary neural voice active",
                    errorMessage = null
                )
                Unit
            }.onFailure { error ->
                if (error is CancellationException) throw error
                archiveFile.delete()
                File(archiveFile.parentFile, archiveFile.name + ".part").delete()
                File(lexiconFile.parentFile, lexiconFile.name + ".part").delete()
                modelDir.deleteRecursively()
                val msg = error.message ?: "Kokoro neural voice download failed."
                _status.value = KokoroVoiceStatus(
                    phase = KokoroInstallPhase.ERROR,
                    isInstalled = false,
                    downloadedBytes = 0L,
                    totalBytes = ESTIMATED_DOWNLOAD_BYTES,
                    progress = 0f,
                    installedSizeBytes = 0L,
                    availableFreeBytes = availableStorageBytes(),
                    statusMessage = "Setup failed · Tap Retry to try again",
                    errorMessage = msg
                )
            }
        }
    }

    /** Removes downloaded Kokoro files and frees storage cleanly. */
    suspend fun removeModel(): Result<Unit> = withContext(Dispatchers.IO) {
        prepareMutex.withLock {
            synthesisMutex.withLock {
                runCatching {
                    releaseRuntimeInternal()
                    archiveFile.delete()
                    File(archiveFile.parentFile, archiveFile.name + ".part").delete()
                    File(lexiconFile.parentFile, lexiconFile.name + ".part").delete()
                    modelDir.deleteRecursively()
                    refreshStatus()
                }
            }
        }
    }

    /** Synthesizes expressive, sentence-aware audio and writes a normalized PCM WAV. */
    suspend fun synthesize(
        text: String,
        voiceId: Int = 0,
        style: Style = Style.NATURAL,
        speedMultiplier: Float = 1.0f
    ): Result<File> = withContext(Dispatchers.IO) {
        synthesisMutex.withLock {
            runCatching {
                val cleaned = normalizeText(text)
                require(cleaned.isNotBlank()) { "Text to speak is required." }
                require(cleaned.length <= MAX_INPUT_CHARS) { "Voice input is limited to 6,000 characters." }
                require(voices.any { it.id == voiceId }) { "Unknown Kokoro voice ID." }
                check(isModelInstalled()) { "Kokoro model is not installed. Call prepareModel() first; the download is about 330 MB." }

                val effectiveSpeed = (style.speed * clampSpeedMultiplier(speedMultiplier)).coerceIn(0.6f, 1.8f)
                val tts = runtime ?: createRuntime().also { runtime = it }
                val pieces = splitIntoNaturalChunks(cleaned, 360)
                val generated = ArrayList<Pair<FloatArray, Int>>(pieces.size)
                pieces.forEach { piece ->
                    val audio = tts.generate(piece, voiceId, effectiveSpeed)
                    require(audio.samples.isNotEmpty() && audio.sampleRate > 0) { "Kokoro returned empty audio." }
                    generated += audio.samples to audio.sampleRate
                }
                val sampleRate = generated.first().second
                require(generated.all { it.second == sampleRate }) { "Kokoro returned inconsistent sample rates." }
                val silence = FloatArray((sampleRate * style.pauseMillis / 1000f).toInt())
                val samples = ArrayList<Float>((generated.sumOf { it.first.size } + silence.size * (generated.size - 1)))
                generated.forEachIndexed { index, part ->
                    if (index > 0) silence.forEach(samples::add)
                    part.first.forEach(samples::add)
                }
                val peak = samples.maxOfOrNull { kotlin.math.abs(it) } ?: 0f
                val gain = if (peak > 0.0001f) minOf(0.89f / peak, 1.8f) else 1f
                val output = File(appContext.cacheDir, "aurora_kokoro_${System.currentTimeMillis()}.wav")
                try {
                    writeWav(output, samples, sampleRate, gain)
                    check(VoiceAudioQualityChecks.hasValidPcmWavHeader(output)) {
                        "Kokoro generated an invalid PCM WAV file."
                    }
                    output
                } catch (error: Exception) {
                    output.delete()
                    throw error
                }
            }
        }
    }

    private fun releaseRuntimeInternal() {
        runtime?.release()
        runtime = null
    }

    fun release() {
        if (synthesisMutex.tryLock()) {
            try {
                releaseRuntimeInternal()
            } finally {
                synthesisMutex.unlock()
            }
        } else {
            releaseScope.launch {
                synthesisMutex.withLock {
                    releaseRuntimeInternal()
                }
            }
        }
    }

    private fun createRuntime(): OfflineTts {
        // sherpa-onnx exposes these configuration objects as Kotlin data classes.
        val kokoro = OfflineTtsKokoroModelConfig(
            model = modelFile.absolutePath,
            voices = voicesFile.absolutePath,
            tokens = tokensFile.absolutePath,
            lexicon = lexiconFile.absolutePath,
            lang = "en-us",
            lengthScale = 1.0f
        )
        val model = OfflineTtsModelConfig(
            kokoro = kokoro,
            numThreads = 2,
            debug = false,
            provider = "cpu"
        )
        val config = OfflineTtsConfig(
            model = model,
            maxNumSentences = 2,
            silenceScale = 0.2f
        )
        return OfflineTts(config = config)
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.0f MB", mb)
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

    private data class RemoteManifest(
        val archiveUrl: String,
        val archiveBytes: Long,
        val archiveSha256: String,
        val lexiconUrl: String,
        val lexiconBytes: Long,
        val lexiconSha256: String
    )

    private fun fetchRemoteManifest(): RemoteManifest? {
        val endpoint = DEFAULT_HF_MANIFEST_URL
        require(endpoint.startsWith("https://")) { "AURORA voice manifest must use HTTPS." }
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 20_000; instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "AURORA-Android/2.0")
        }
        try {
            check(connection.responseCode in 200..299) { "AURORA voice manifest unavailable (HTTP " + connection.responseCode + ")." }
            val json = connection.inputStream.bufferedReader().use { it.readText() }
            require(json.length <= 32 * 1024) { "Voice manifest is unexpectedly large." }
            val root = JSONObject(json); val archive = root.getJSONObject("archive"); val lexicon = root.getJSONObject("lexicon")
            fun safeUrl(value: String): String { require(value.startsWith("https://")) { "Voice asset URLs must use HTTPS." }; return value }
            fun safeHash(value: String): String { require(Regex("^[a-fA-F0-9]{64}$").matches(value)) { "Invalid SHA-256 checksum." }; return value.lowercase(Locale.ROOT) }
            val archiveBytes = archive.getLong("bytes"); val lexiconBytes = lexicon.getLong("bytes")
            require(archiveBytes in 1..MAX_ARCHIVE_BYTES) { "Voice archive size is outside the allowed limit." }
            require(lexiconBytes in 1..(8L * 1024L * 1024L)) { "Voice lexicon size is outside the allowed limit." }
            return RemoteManifest(safeUrl(archive.getString("url")), archiveBytes, safeHash(archive.getString("sha256")), safeUrl(lexicon.getString("url")), lexiconBytes, safeHash(lexicon.getString("sha256")))
        } finally { connection.disconnect() }
    }

    private fun downloadWithFallback(
        primaryUrl: String?,
        target: File,
        maxBytes: Long,
        expectedBytes: Long?,
        expectedSha256: String?,
        fallbackUrl: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        if (primaryUrl.isNullOrBlank()) {
            download(fallbackUrl, target, maxBytes, expectedBytes = null, expectedSha256 = null, onProgress = onProgress)
            return
        }
        try {
            download(primaryUrl, target, maxBytes, expectedBytes, expectedSha256, onProgress)
        } catch (primaryFailure: Exception) {
            File(target.parentFile, target.name + ".part").delete()
            target.delete()
            try {
                download(fallbackUrl, target, maxBytes, expectedBytes = null, expectedSha256 = null, onProgress = onProgress)
            } catch (fallbackFailure: Exception) {
                fallbackFailure.addSuppressed(primaryFailure)
                throw fallbackFailure
            }
        }
    }

    /** Streams to a .part file, resumes with HTTP Range, then verifies length and SHA-256. */
    private fun download(
        url: String,
        target: File,
        maxBytes: Long,
        expectedBytes: Long? = null,
        expectedSha256: String? = null,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        require(url.startsWith("https://")) { "Voice asset downloads must use HTTPS." }
        val partial = File(target.parentFile, target.name + ".part")
        var offset = if (partial.isFile) partial.length() else 0L
        if (offset > maxBytes || (expectedBytes != null && offset > expectedBytes)) { partial.delete(); offset = 0L }
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000; readTimeout = 120_000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "AURORA-Android/2.0")
            if (offset > 0L) setRequestProperty("Range", "bytes=" + offset + "-")
        }
        try {
            connection.connect()
            val status = connection.responseCode
            check(status == 200 || status == 206) { "Model download failed (HTTP " + status + ")." }
            val append = offset > 0L && status == 206
            if (offset > 0L && status == 200) { partial.delete(); offset = 0L }
            if (append) check(connection.getHeaderField("Content-Range")?.startsWith("bytes " + offset + "-") == true) { "Invalid model resume range." }
            val contentLength = connection.contentLengthLong
            check(contentLength <= 0L || offset + contentLength <= maxBytes) { "Download exceeds the configured size limit." }
            val knownTotal = expectedBytes ?: if (contentLength > 0L) offset + contentLength else 0L
            BufferedInputStream(connection.inputStream).use { input ->
                BufferedOutputStream(FileOutputStream(partial, append)).use { output ->
                    val buffer = ByteArray(64 * 1024); var total = offset
                    onProgress(total, knownTotal)
                    while (true) {
                        val count = input.read(buffer); if (count < 0) break; total += count
                        check(total <= maxBytes && (expectedBytes == null || total <= expectedBytes)) { "Download exceeded the configured size limit." }
                        output.write(buffer, 0, count)
                        onProgress(total, knownTotal)
                    }
                }
            }
            val actualBytes = partial.length()
            if (expectedBytes != null && actualBytes != expectedBytes) {
                partial.delete()
                error("Downloaded voice asset has an unexpected size; partial data was discarded.")
            }
            if (expectedSha256 != null) {
                val digest = MessageDigest.getInstance("SHA-256")
                FileInputStream(partial).use { input -> val buffer = ByteArray(128 * 1024); while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) } }
                val actual = digest.digest().joinToString("") { String.format(Locale.ROOT, "%02x", it) }
                if (!actual.equals(expectedSha256, ignoreCase = true)) {
                    partial.delete()
                    error("Voice asset checksum verification failed; partial data was discarded.")
                }
            }
            if (target.exists()) target.delete()
            check(partial.renameTo(target)) { "Could not finalize the downloaded voice asset." }
        } finally { connection.disconnect() }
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
