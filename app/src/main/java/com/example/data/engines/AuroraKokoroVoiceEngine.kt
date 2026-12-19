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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    private val stagingDir = File(appContext.filesDir, "aurora/voice/kokoro-en-v0_19.staging")
    private val archiveFile = File(appContext.cacheDir, "kokoro-en-v0_19.tar.bz2")
    private val modelFile get() = File(modelDir, "model.onnx")
    private val voicesFile get() = File(modelDir, "voices.bin")
    private val tokensFile get() = File(modelDir, "tokens.txt")
    private val lexiconFile get() = File(modelDir, "lexicon-en-us.txt")
    private val espeakNgDataDir get() = File(modelDir, "espeak-ng-data")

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

        private const val MODEL_ARCHIVE_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-en-v0_19.tar.bz2"
        private const val LEXICON_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/lexicon-en-us.txt"
        private const val MAX_ARCHIVE_BYTES = 420L * 1024L * 1024L
        private const val MAX_MODEL_BYTES = 420L * 1024L * 1024L
        private const val MAX_TOTAL_EXTRACTED_BYTES = 600L * 1024L * 1024L
        private const val MAX_ARCHIVE_ENTRIES = 2_500
        private const val MAX_REDIRECT_HOPS = 5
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
                "jarvis" -> 10 // bm_lewis (Refined British AI)
                "bella" -> 3 // af_sarah (Expressive Radiant)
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

    private fun isValidInstallDir(dir: File): Boolean {
        val model = File(dir, "model.onnx")
        val voices = File(dir, "voices.bin")
        val tokens = File(dir, "tokens.txt")
        val espeakPhontab = File(dir, "espeak-ng-data/phontab")
        return model.isFile && model.length() > 10L * 1024L * 1024L &&
            voices.isFile && voices.length() > 100_000L &&
            tokens.isFile && tokens.length() > 100L &&
            espeakPhontab.isFile && espeakPhontab.length() > 0L
    }

    fun isModelInstalled(): Boolean = isValidInstallDir(modelDir)

    fun availableStorageBytes(): Long = runCatching {
        appContext.filesDir.mkdirs()
        appContext.cacheDir.mkdirs()
        val filesFree = StatFs(appContext.filesDir.absolutePath).availableBytes
        val cacheFree = StatFs(appContext.cacheDir.absolutePath).availableBytes
        minOf(filesFree, cacheFree)
    }.getOrDefault(0L)

    fun installedSizeBytes(): Long {
        if (!isModelInstalled()) return 0L
        return runCatching {
            modelDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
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
            val partialArchive = File(archiveFile.parentFile, archiveFile.name + ".part")
            val partialBytes = if (partialArchive.isFile) partialArchive.length() else 0L
            val hasPartial = partialBytes > 0L
            val resumeProgress = if (hasPartial) {
                (partialBytes.toFloat() / ESTIMATED_DOWNLOAD_BYTES.toFloat()).coerceIn(0f, 1f) * 0.85f
            } else {
                0f
            }
            KokoroVoiceStatus(
                phase = KokoroInstallPhase.NOT_INSTALLED,
                isInstalled = false,
                downloadedBytes = partialBytes,
                totalBytes = ESTIMATED_DOWNLOAD_BYTES,
                progress = resumeProgress,
                installedSizeBytes = 0L,
                availableFreeBytes = freeBytes,
                statusMessage = if (hasPartial) {
                    "Paused · ${formatMb(partialBytes)} / ${formatMb(ESTIMATED_DOWNLOAD_BYTES)} downloaded"
                } else {
                    "Not installed · ~330 MB download (~700 MB free space needed)"
                },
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
                modelDir.parentFile?.mkdirs()

                _status.value = KokoroVoiceStatus(
                    phase = KokoroInstallPhase.DOWNLOADING_ARCHIVE,
                    isInstalled = false,
                    downloadedBytes = 0L,
                    totalBytes = ESTIMATED_DOWNLOAD_BYTES,
                    progress = 0f,
                    availableFreeBytes = freeBytes,
                    statusMessage = "Connecting to Kokoro neural voice mirror..."
                )

                // Download directly from the official upstream sherpa-onnx release mirror with Range resume.
                var lastEmitAt = 0L
                val coroutineCtx = currentCoroutineContext()
                downloadWithFallback(
                    primaryUrl = null,
                    target = archiveFile,
                    maxBytes = MAX_ARCHIVE_BYTES,
                    expectedBytes = null,
                    expectedSha256 = null,
                    fallbackUrl = MODEL_ARCHIVE_URL,
                    checkActive = { coroutineCtx.ensureActive() }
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

                coroutineCtx.ensureActive()
                _status.value = KokoroVoiceStatus(
                    phase = KokoroInstallPhase.EXTRACTING_MODEL,
                    isInstalled = false,
                    downloadedBytes = archiveFile.length(),
                    totalBytes = archiveFile.length(),
                    progress = 0.87f,
                    availableFreeBytes = freeBytes,
                    statusMessage = "Extracting neural speech model files..."
                )

                // Extract into a staging directory so synthesis can never observe half-written files.
                stagingDir.deleteRecursively()
                check(stagingDir.mkdirs()) { "Could not prepare model staging directory." }
                val canonicalStaging = stagingDir.canonicalFile
                val wantedTopLevel = setOf("model.onnx", "voices.bin", "tokens.txt")
                var extractedCoreCount = 0
                var extractedEntries = 0
                var totalExtractedBytes = 0L

                TarArchiveInputStream(
                    BZip2CompressorInputStream(
                        BufferedInputStream(FileInputStream(archiveFile), 128 * 1024),
                        false
                    )
                ).use { tar ->
                    var entry = tar.nextEntry
                    while (entry != null) {
                        coroutineCtx.ensureActive()
                        extractedEntries++
                        check(extractedEntries <= MAX_ARCHIVE_ENTRIES) {
                            "Model archive contains too many entries."
                        }
                        val normalized = entry.name.replace('\\', '/').trimStart('/')
                        val espeakIndex = normalized.indexOf("espeak-ng-data/")
                        val targetRelativePath = when {
                            entry.isDirectory -> null
                            espeakIndex >= 0 -> normalized.substring(espeakIndex)
                            normalized.substringAfterLast('/') in wantedTopLevel -> normalized.substringAfterLast('/')
                            else -> null
                        }
                        if (targetRelativePath != null) {
                            val target = File(stagingDir, targetRelativePath).canonicalFile
                            check(
                                target.path.startsWith(canonicalStaging.path + File.separator)
                            ) { "Invalid model archive path." }
                            target.parentFile?.mkdirs()
                            var entryBytes = 0L
                            BufferedOutputStream(FileOutputStream(target), 64 * 1024).use { output ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    coroutineCtx.ensureActive()
                                    val count = tar.read(buffer)
                                    if (count < 0) break
                                    entryBytes += count
                                    totalExtractedBytes += count
                                    check(entryBytes <= MAX_MODEL_BYTES) {
                                        "Model archive entry exceeds its size limit."
                                    }
                                    check(totalExtractedBytes <= MAX_TOTAL_EXTRACTED_BYTES) {
                                        "Extracted model exceeds its total size limit."
                                    }
                                    output.write(buffer, 0, count)
                                }
                            }
                            if (targetRelativePath in wantedTopLevel) {
                                extractedCoreCount++
                                _status.value = _status.value.copy(
                                    progress = 0.87f + (extractedCoreCount / 3f) * 0.08f,
                                    statusMessage = "Extracted $targetRelativePath ($extractedCoreCount/3)..."
                                )
                            }
                        }
                        entry = tar.nextEntry
                    }
                }

                check(isValidInstallDir(stagingDir)) {
                    "The downloaded Kokoro model package is incomplete or missing espeak-ng-data."
                }

                coroutineCtx.ensureActive()
                _status.value = KokoroVoiceStatus(
                    phase = KokoroInstallPhase.DOWNLOADING_LEXICON,
                    isInstalled = false,
                    downloadedBytes = 0L,
                    totalBytes = 2L * 1024L * 1024L,
                    progress = 0.96f,
                    availableFreeBytes = freeBytes,
                    statusMessage = "Downloading US English pronunciation lexicon..."
                )

                // Best-effort supplemental lexicon: espeak-ng-data covers phonemization if unavailable.
                val stagedLexicon = File(stagingDir, "lexicon-en-us.txt")
                runCatching {
                    downloadWithFallback(
                        primaryUrl = null,
                        target = stagedLexicon,
                        maxBytes = 8L * 1024L * 1024L,
                        expectedBytes = null,
                        expectedSha256 = null,
                        fallbackUrl = LEXICON_URL,
                        checkActive = { coroutineCtx.ensureActive() }
                    ) { downloaded, total ->
                        val denominator = if (total > 0L) total else 1_500_000L
                        val ratio = (downloaded.toFloat() / denominator.toFloat()).coerceIn(0f, 1f)
                        _status.value = _status.value.copy(
                            progress = 0.96f + ratio * 0.03f,
                            statusMessage = "Downloading pronunciation lexicon..."
                        )
                    }
                }.onFailure { lexError ->
                    if (lexError is CancellationException) throw lexError
                    stagedLexicon.delete()
                    File(stagedLexicon.parentFile, stagedLexicon.name + ".part").delete()
                }

                // Atomically swap verified staging folder into place under synthesisMutex.
                synthesisMutex.withLock {
                    releaseRuntimeInternal()
                    if (modelDir.exists()) {
                        modelDir.deleteRecursively()
                    }
                    check(stagingDir.renameTo(modelDir)) {
                        "Could not finalize the extracted Kokoro model directory."
                    }
                }
                archiveFile.delete()
                File(archiveFile.parentFile, archiveFile.name + ".part").delete()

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
                stagingDir.deleteRecursively()
                val msg = error.message?.takeIf { it.isNotBlank() }
                    ?: error::class.java.simpleName
                    ?: "Kokoro neural voice download failed."
                val isCorrupt = msg.contains("incomplete", ignoreCase = true) ||
                    msg.contains("invalid", ignoreCase = true) ||
                    msg.contains("checksum", ignoreCase = true) ||
                    msg.contains("unexpected", ignoreCase = true) ||
                    msg.contains("exceeds", ignoreCase = true) ||
                    msg.contains("416", ignoreCase = true) ||
                    msg.contains("range", ignoreCase = true) ||
                    msg.contains("corrupt", ignoreCase = true) ||
                    msg.contains("bz2", ignoreCase = true) ||
                    msg.contains("bzip", ignoreCase = true)
                if (isCorrupt) {
                    archiveFile.delete()
                    File(archiveFile.parentFile, archiveFile.name + ".part").delete()
                    File(lexiconFile.parentFile, lexiconFile.name + ".part").delete()
                }
                val partialArchive = File(archiveFile.parentFile, archiveFile.name + ".part")
                val retainedBytes = when {
                    isCorrupt -> 0L
                    archiveFile.isFile -> archiveFile.length()
                    partialArchive.isFile -> partialArchive.length()
                    else -> 0L
                }
                val retainedProgress = (retainedBytes.toFloat() / ESTIMATED_DOWNLOAD_BYTES.toFloat()).coerceIn(0f, 1f) * 0.85f
                _status.value = KokoroVoiceStatus(
                    phase = KokoroInstallPhase.ERROR,
                    isInstalled = false,
                    downloadedBytes = retainedBytes,
                    totalBytes = ESTIMATED_DOWNLOAD_BYTES,
                    progress = retainedProgress,
                    installedSizeBytes = 0L,
                    availableFreeBytes = availableStorageBytes(),
                    statusMessage = if (retainedBytes > 0L) {
                        "Download interrupted · Tap Resume Download (${formatMb(retainedBytes)} saved)"
                    } else {
                        "Setup failed · Tap Retry to try again"
                    },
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
                    stagingDir.deleteRecursively()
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
        speedMultiplier: Float = 1.0f,
        pitchMultiplier: Float = 1.0f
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
                val silenceSamples = (sampleRate * style.pauseMillis / 1000f).toInt().coerceAtLeast(0)
                val totalSampleCount = generated.sumOf { it.first.size } + silenceSamples * (generated.size - 1).coerceAtLeast(0)
                val samples = FloatArray(totalSampleCount)
                var writeIdx = 0
                var peak = 0f
                generated.forEachIndexed { index, part ->
                    if (index > 0) writeIdx += silenceSamples
                    val chunk = part.first
                    System.arraycopy(chunk, 0, samples, writeIdx, chunk.size)
                    writeIdx += chunk.size
                    for (s in chunk) {
                        val abs = kotlin.math.abs(s)
                        if (abs > peak) peak = abs
                    }
                }
                val gain = if (peak > 0.0001f) minOf(0.89f / peak, 1.8f) else 1f
                val output = File(appContext.cacheDir, "aurora_kokoro_${System.currentTimeMillis()}.wav")
                try {
                    writeWav(output, samples, sampleRate, gain)
                    if (kotlin.math.abs(pitchMultiplier - 1.0f) >= 0.03f) {
                        VoiceCloneEngine.pitchShiftWavFileInPlace(output, pitchMultiplier)
                    }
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
        runCatching {
            runtime?.release()
        }
        runtime = null
    }

    fun release() {
        releaseScope.launch {
            synthesisMutex.withLock {
                releaseRuntimeInternal()
            }
        }
    }

    private fun createRuntime(): OfflineTts {
        // sherpa-onnx requires espeak-ng-data for kokoro-en-v0_19 and assetManager = null for disk files.
        val resolvedLexicon = if (lexiconFile.isFile && lexiconFile.length() > 0L) {
            lexiconFile.absolutePath
        } else {
            ""
        }
        val kokoro = OfflineTtsKokoroModelConfig(
            model = modelFile.absolutePath,
            voices = voicesFile.absolutePath,
            tokens = tokensFile.absolutePath,
            dataDir = espeakNgDataDir.absolutePath,
            lexicon = resolvedLexicon,
            lang = "en-us",
            lengthScale = 1.0f
        )
        val model = OfflineTtsModelConfig(
            kokoro = kokoro,
            numThreads = 1,
            debug = false,
            provider = "cpu"
        )
        val config = OfflineTtsConfig(
            model = model,
            maxNumSentences = 1,
            silenceScale = 0.2f
        )
        return OfflineTts(assetManager = null, config = config)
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


    private fun downloadWithFallback(
        primaryUrl: String?,
        target: File,
        maxBytes: Long,
        expectedBytes: Long?,
        expectedSha256: String?,
        fallbackUrl: String,
        checkActive: () -> Unit = {},
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        if (primaryUrl.isNullOrBlank()) {
            download(fallbackUrl, target, maxBytes, expectedBytes = null, expectedSha256 = null, checkActive = checkActive, onProgress = onProgress)
            return
        }
        try {
            download(primaryUrl, target, maxBytes, expectedBytes, expectedSha256, checkActive = checkActive, onProgress = onProgress)
        } catch (primaryFailure: Exception) {
            if (primaryFailure is CancellationException) throw primaryFailure
            File(target.parentFile, target.name + ".part").delete()
            target.delete()
            try {
                download(fallbackUrl, target, maxBytes, expectedBytes = null, expectedSha256 = null, checkActive = checkActive, onProgress = onProgress)
            } catch (fallbackFailure: Exception) {
                fallbackFailure.addSuppressed(primaryFailure)
                throw fallbackFailure
            }
        }
    }

    /** Streams to a .part file, handles HTTPS redirects & HTTP 416 cleanly, resumes with Range, then verifies length/SHA-256. */
    private fun download(
        url: String,
        target: File,
        maxBytes: Long,
        expectedBytes: Long? = null,
        expectedSha256: String? = null,
        checkActive: () -> Unit = {},
        retryFreshOnRangeError: Boolean = true,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        require(url.startsWith("https://")) { "Voice asset downloads must use HTTPS." }
        target.parentFile?.mkdirs()
        val partial = File(target.parentFile, target.name + ".part")
        var offset = if (partial.isFile) partial.length() else 0L
        if (offset > maxBytes || (expectedBytes != null && offset > expectedBytes)) {
            partial.delete()
            offset = 0L
        }

        var currentUrl = url
        var connection: HttpURLConnection? = null
        try {
            var status = -1
            for (hop in 0..MAX_REDIRECT_HOPS) {
                checkActive()
                require(currentUrl.startsWith("https://")) { "Voice asset downloads must use HTTPS." }
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 120_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "AURORA-Android/2.0")
                    if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
                }
                connection = conn
                conn.connect()
                status = conn.responseCode
                if (status in setOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                        ?: error("Download redirect was missing a target URL.")
                    val nextUrl = URL(URL(currentUrl), location).toString()
                    conn.disconnect()
                    connection = null
                    currentUrl = nextUrl
                    if (hop == MAX_REDIRECT_HOPS) error("Too many redirects while downloading voice model.")
                    continue
                }
                break
            }
            val activeConn = connection ?: error("Could not establish download connection.")
            if (status == 416 && offset > 0L && retryFreshOnRangeError) {
                activeConn.disconnect()
                connection = null
                partial.delete()
                download(url, target, maxBytes, expectedBytes, expectedSha256, checkActive, retryFreshOnRangeError = false, onProgress = onProgress)
                return
            }
            check(status == 200 || status == 206) { "Model download failed (HTTP $status)." }
            val append = offset > 0L && status == 206
            if (offset > 0L && status == 200) {
                partial.delete()
                offset = 0L
            }
            if (append) {
                val rangeHeader = activeConn.getHeaderField("Content-Range")
                if (rangeHeader?.startsWith("bytes $offset-") != true) {
                    if (retryFreshOnRangeError) {
                        activeConn.disconnect()
                        connection = null
                        partial.delete()
                        download(url, target, maxBytes, expectedBytes, expectedSha256, checkActive, retryFreshOnRangeError = false, onProgress = onProgress)
                        return
                    }
                    error("Invalid model resume range.")
                }
            }
            val contentLength = activeConn.contentLengthLong
            check(contentLength <= 0L || offset + contentLength <= maxBytes) { "Download exceeds the configured size limit." }
            val knownTotal = expectedBytes ?: if (contentLength > 0L) offset + contentLength else 0L
            BufferedInputStream(activeConn.inputStream, 64 * 1024).use { input ->
                BufferedOutputStream(FileOutputStream(partial, append), 64 * 1024).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = offset
                    onProgress(total, knownTotal)
                    while (true) {
                        checkActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= maxBytes && (expectedBytes == null || total <= expectedBytes)) {
                            "Download exceeded the configured size limit."
                        }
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
                FileInputStream(partial).use { input ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                    }
                }
                val actual = digest.digest().joinToString("") { String.format(Locale.ROOT, "%02x", it) }
                if (!actual.equals(expectedSha256, ignoreCase = true)) {
                    partial.delete()
                    error("Voice asset checksum verification failed; partial data was discarded.")
                }
            }
            if (target.exists()) target.delete()
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
        } finally {
            connection?.disconnect()
        }
    }

    private fun writeWav(file: File, samples: FloatArray, sampleRate: Int, gain: Float) {
        val dataBytes = samples.size * 2
        DataOutputStream(BufferedOutputStream(FileOutputStream(file), 64 * 1024)).use { out ->
            fun writeLeShort(value: Int) { out.writeByte(value and 0xff); out.writeByte((value shr 8) and 0xff) }
            fun writeLeInt(value: Int) {
                out.writeByte(value and 0xff); out.writeByte((value shr 8) and 0xff)
                out.writeByte((value shr 16) and 0xff); out.writeByte((value shr 24) and 0xff)
            }
            out.writeBytes("RIFF"); writeLeInt(36 + dataBytes); out.writeBytes("WAVE")
            out.writeBytes("fmt "); writeLeInt(16); writeLeShort(1); writeLeShort(1)
            writeLeInt(sampleRate); writeLeInt(sampleRate * 2); writeLeShort(2); writeLeShort(16)
            out.writeBytes("data"); writeLeInt(dataBytes)
            for (sample in samples) {
                val bounded = (sample * gain).coerceIn(-1f, 1f)
                writeLeShort((bounded * if (bounded < 0f) 32768f else 32767f).toInt())
            }
        }
    }
}
