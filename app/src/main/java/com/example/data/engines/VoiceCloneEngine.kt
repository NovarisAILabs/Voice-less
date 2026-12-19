package com.example.data.engines

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val CLONE_TAG = "VoiceCloneEngine"
private const val SAMPLE_RATE_HZ = 16_000
private const val OPTIONAL_EMPTY_SENTINEL = "__AURORA_OPTIONAL_EMPTY__"

@Serializable
data class ClonedVoiceProfile(
    val id: String,
    val name: String,
    val samplePath: String,
    val createdAtMs: Long,
    val durationSec: Float,
    val estimatedPitchHz: Float,
    val spectralBrightness: Float,
    val baseKokoroSpeakerId: Int,
    val pitchShiftRatio: Float,
    val tempoRatio: Float = 1.0f,
    val elevenLabsVoiceId: String? = null
) {
    val preferenceToken: String get() = "clone:$id"
}

data class VoiceCloneRecorderState(
    val isRecording: Boolean = false,
    val isProcessing: Boolean = false,
    val audioLevel: Float = 0.08f,
    val elapsedSeconds: Float = 0f,
    val statusMessage: String = "Read the calibration sentence naturally for 4–8 seconds.",
    val errorMessage: String? = null
)

data class AcousticVoiceSignature(
    val estimatedPitchHz: Float,
    val spectralBrightness: Float,
    val baseKokoroSpeakerId: Int,
    val pitchShiftRatio: Float,
    val tempoRatio: Float
)

class VoiceCloneEngine private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val clonesDir = File(appContext.filesDir, "aurora/voice_clones").apply { mkdirs() }
    private val indexFile = File(clonesDir, "profiles.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _profiles = MutableStateFlow<List<ClonedVoiceProfile>>(emptyList())
    val profiles: StateFlow<List<ClonedVoiceProfile>> = _profiles.asStateFlow()

    private val _recorderState = MutableStateFlow(VoiceCloneRecorderState())
    val recorderState: StateFlow<VoiceCloneRecorderState> = _recorderState.asStateFlow()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile private var activeRecorder: AudioRecord? = null
    private var recordingJob: Job? = null
    private val recordedPcmBuffer = ByteArrayOutputStream()
    private var previewPlayer: MediaPlayer? = null

    init {
        loadProfilesFromDisk()
    }

    fun getProfileByToken(voiceSetting: String): ClonedVoiceProfile? {
        val trimmed = voiceSetting.trim()
        if (!trimmed.startsWith("clone:", ignoreCase = true)) return null
        val id = trimmed.substringAfter(':').trim()
        return _profiles.value.firstOrNull { it.id == id }
    }

    @SuppressLint("MissingPermission")
    fun startRecordingSample(): Boolean {
        if (_recorderState.value.isRecording || _recorderState.value.isProcessing) return false
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrNull()

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder?.release() }
            _recorderState.value = VoiceCloneRecorderState(
                errorMessage = "Microphone unavailable on this device."
            )
            return false
        }

        synchronized(recordedPcmBuffer) {
            recordedPcmBuffer.reset()
        }
        activeRecorder = recorder
        _recorderState.value = VoiceCloneRecorderState(
            isRecording = true,
            audioLevel = 0.14f,
            elapsedSeconds = 0f,
            statusMessage = "Listening... Speak clearly into the mic.",
            errorMessage = null
        )

        recordingJob = scope.launch {
            val shortBuf = ShortArray(1024)
            val byteBuf = ByteArray(shortBuf.size * 2)
            val startedMs = System.currentTimeMillis()
            runCatching {
                recorder.startRecording()
                while (isActive && _recorderState.value.isRecording) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val s = shortBuf[i].toInt()
                            sumSq += s * s
                            byteBuf[i * 2] = (s and 0xFF).toByte()
                            byteBuf[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                        }
                        synchronized(recordedPcmBuffer) {
                            recordedPcmBuffer.write(byteBuf, 0, read * 2)
                        }
                        val rms = sqrt(sumSq / read) / 32768.0
                        val level = (rms * 5.2).toFloat().coerceIn(0.08f, 1.0f)
                        val elapsed = (System.currentTimeMillis() - startedMs) / 1000f
                        _recorderState.value = _recorderState.value.copy(
                            audioLevel = level,
                            elapsedSeconds = elapsed
                        )
                    }
                }
            }.onFailure { err ->
                Log.w(CLONE_TAG, "Voice clone capture failed", err)
                _recorderState.value = VoiceCloneRecorderState(
                    errorMessage = "Recording interrupted. Please try again."
                )
            }
        }
        return true
    }

    suspend fun stopRecordingAndSave(profileName: String): Result<ClonedVoiceProfile> = withContext(Dispatchers.IO) {
        _recorderState.value = _recorderState.value.copy(
            isRecording = false,
            isProcessing = true,
            statusMessage = "Analyzing vocal pitch, warmth & cadence..."
        )
        runCatching { activeRecorder?.stop() }
        runCatching { activeRecorder?.release() }
        activeRecorder = null
        recordingJob?.cancel()
        recordingJob = null

        val rawBytes = synchronized(recordedPcmBuffer) { recordedPcmBuffer.toByteArray() }
        val durationSec = rawBytes.size.toFloat() / (SAMPLE_RATE_HZ * 2f)
        if (durationSec < 1.2f) {
            _recorderState.value = VoiceCloneRecorderState(
                errorMessage = "Sample too short (${String.format("%.1f", durationSec)}s). Speak at least 2 seconds."
            )
            return@withContext Result.failure(IllegalArgumentException("Voice sample too short."))
        }

        val floatSamples = pcm16ToFloats(rawBytes)
        val signature = analyzePcmSignature(floatSamples, SAMPLE_RATE_HZ)
        val cleanName = profileName.trim().ifBlank { "My Voice ${_profiles.value.size + 1}" }
        val id = UUID.randomUUID().toString().take(8)
        val wavFile = File(clonesDir, "clone_$id.wav")

        return@withContext runCatching {
            writeNormalizedPcm16Wav(wavFile, floatSamples, SAMPLE_RATE_HZ)
            val elevenLabsId = tryUploadElevenLabsInstantClone(cleanName, wavFile)
            val profile = ClonedVoiceProfile(
                id = id,
                name = cleanName,
                samplePath = wavFile.absolutePath,
                createdAtMs = System.currentTimeMillis(),
                durationSec = durationSec,
                estimatedPitchHz = signature.estimatedPitchHz,
                spectralBrightness = signature.spectralBrightness,
                baseKokoroSpeakerId = signature.baseKokoroSpeakerId,
                pitchShiftRatio = signature.pitchShiftRatio,
                tempoRatio = signature.tempoRatio,
                elevenLabsVoiceId = elevenLabsId
            )
            val updated = listOf(profile) + _profiles.value
            _profiles.value = updated
            saveProfilesToDisk(updated)
            _recorderState.value = VoiceCloneRecorderState(
                statusMessage = "Saved \"$cleanName\" (${signature.estimatedPitchHz.roundToInt()} Hz profile ready)"
            )
            profile
        }.onFailure { err ->
            wavFile.delete()
            _recorderState.value = VoiceCloneRecorderState(
                errorMessage = err.localizedMessage ?: "Failed to save cloned voice."
            )
        }
    }

    fun cancelRecording() {
        _recorderState.value = _recorderState.value.copy(isRecording = false)
        runCatching { activeRecorder?.stop() }
        runCatching { activeRecorder?.release() }
        activeRecorder = null
        recordingJob?.cancel()
        recordingJob = null
        synchronized(recordedPcmBuffer) { recordedPcmBuffer.reset() }
        _recorderState.value = VoiceCloneRecorderState()
    }

    fun deleteProfile(id: String) {
        val target = _profiles.value.firstOrNull { it.id == id } ?: return
        runCatching { File(target.samplePath).delete() }
        val updated = _profiles.value.filterNot { it.id == id }
        _profiles.value = updated
        saveProfilesToDisk(updated)
    }

    fun playRecordedSample(profile: ClonedVoiceProfile) {
        val file = File(profile.samplePath)
        if (!file.exists()) return
        runCatching {
            previewPlayer?.release()
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnPreparedListener { it.start() }
                setOnCompletionListener {
                    runCatching { it.release() }
                    if (previewPlayer === it) previewPlayer = null
                }
                prepareAsync()
            }
            previewPlayer = player
        }
    }

    private fun tryUploadElevenLabsInstantClone(name: String, wavFile: File): String? {
        val key = runCatching { BuildConfig.ELEVENLABS_API_KEY }.getOrNull().orEmpty().trim()
        if (key.isEmpty() || key == OPTIONAL_EMPTY_SENTINEL || key.startsWith("ELEVENLABS_API_KEY_DEFAULT") || key.startsWith("YOUR_")) {
            return null
        }
        return runCatching {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("name", "Aurora-$name")
                .addFormDataPart("description", "AURORA user cloned voice profile")
                .addFormDataPart(
                    "files",
                    wavFile.name,
                    wavFile.asRequestBody("audio/wav".toMediaType())
                )
                .build()
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/voices/add")
                .addHeader("xi-api-key", key)
                .post(body)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val jsonObj = JSONObject(resp.body?.string().orEmpty())
                jsonObj.optString("voice_id").takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun loadProfilesFromDisk() {
        runCatching {
            if (!indexFile.exists()) return
            val raw = indexFile.readText()
            if (raw.isBlank()) return
            val loaded = json.decodeFromString<List<ClonedVoiceProfile>>(raw)
                .filter { File(it.samplePath).exists() }
            _profiles.value = loaded
        }.onFailure {
            Log.w(CLONE_TAG, "Failed to read voice clone index", it)
        }
    }

    private fun saveProfilesToDisk(list: List<ClonedVoiceProfile>) {
        runCatching {
            clonesDir.mkdirs()
            indexFile.writeText(json.encodeToString(list))
        }
    }

    companion object {
        const val CALIBRATION_PHRASE =
            "Hello Aurora, I love exploring bright new ideas and places with you today!"

        @Volatile private var instance: VoiceCloneEngine? = null

        fun getInstance(context: Context): VoiceCloneEngine =
            instance ?: synchronized(this) {
                instance ?: VoiceCloneEngine(context.applicationContext).also { instance = it }
            }

        internal fun pcm16ToFloats(bytes: ByteArray): FloatArray {
            val count = bytes.size / 2
            val out = FloatArray(count)
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until count) {
                out[i] = bb.short / 32768f
            }
            return out
        }

        /**
         * Estimates fundamental speaking pitch (F0 Hz) via frame autocorrelation and selects
         * the closest neural speaker + pitch/cadence adaptation parameters.
         */
        fun analyzePcmSignature(samples: FloatArray, sampleRate: Int = SAMPLE_RATE_HZ): AcousticVoiceSignature {
            if (samples.size < sampleRate / 4) {
                return AcousticVoiceSignature(165f, 0.5f, 1, 1.0f, 1.0f)
            }
            val frameLen = (sampleRate * 0.04).toInt().coerceAtLeast(256) // 40ms window
            val hop = frameLen / 2
            val minLag = (sampleRate / 340f).toInt().coerceAtLeast(20)
            val maxLag = (sampleRate / 75f).toInt().coerceAtMost(frameLen - 2)

            val pitches = mutableListOf<Float>()
            var zeroCrossings = 0
            var activeSamples = 0
            var voicedFrames = 0
            var totalFrames = 0

            var offset = 0
            while (offset + frameLen <= samples.size) {
                totalFrames++
                var energy = 0f
                for (i in 0 until frameLen) {
                    val v = samples[offset + i]
                    energy += v * v
                    if (i > 0 && ((v >= 0f) != (samples[offset + i - 1] >= 0f))) {
                        zeroCrossings++
                    }
                }
                activeSamples += frameLen
                val rms = sqrt(energy / frameLen)
                if (rms > 0.018f) {
                    voicedFrames++
                    var bestLag = -1
                    var bestCorr = 0f
                    for (lag in minLag..maxLag) {
                        var corr = 0f
                        var normA = 0f
                        var normB = 0f
                        val limit = frameLen - lag
                        for (i in 0 until limit) {
                            val a = samples[offset + i]
                            val b = samples[offset + i + lag]
                            corr += a * b
                            normA += a * a
                            normB += b * b
                        }
                        val denom = sqrt(normA * normB)
                        val normCorr = if (denom > 1e-6f) corr / denom else 0f
                        if (normCorr > bestCorr) {
                            bestCorr = normCorr
                            bestLag = lag
                        }
                    }
                    if (bestLag > 0 && bestCorr > 0.42f) {
                        pitches.add(sampleRate.toFloat() / bestLag.toFloat())
                    }
                }
                offset += hop
            }

            val medianF0 = if (pitches.isNotEmpty()) {
                val sorted = pitches.sorted()
                sorted[sorted.size / 2].coerceIn(80f, 320f)
            } else {
                165f
            }

            val brightness = if (activeSamples > 0) {
                (zeroCrossings.toFloat() / activeSamples.toFloat() * 6f).coerceIn(0.15f, 1.0f)
            } else {
                0.5f
            }

            // Pick closest Kokoro base speaker and compute exact residual pitch ratio
            val (baseSpeaker, speakerTypicalF0) = when {
                medianF0 < 128f -> 5 to 112f   // am_adam (deep male)
                medianF0 < 155f -> 9 to 138f   // bm_george (warm baritone)
                medianF0 < 185f -> 10 to 165f  // bm_lewis (mid-register)
                medianF0 < 220f -> 1 to 202f   // af_bella (warm alto)
                else -> 4 to 235f              // af_sky (bright soprano)
            }

            val pitchShiftRatio = (medianF0 / speakerTypicalF0).coerceIn(0.80f, 1.26f)
            val voicedDensity = if (totalFrames > 0) voicedFrames.toFloat() / totalFrames else 0.5f
            val tempoRatio = (0.94f + voicedDensity * 0.14f).coerceIn(0.90f, 1.08f)

            return AcousticVoiceSignature(
                estimatedPitchHz = medianF0,
                spectralBrightness = brightness,
                baseKokoroSpeakerId = baseSpeaker,
                pitchShiftRatio = pitchShiftRatio,
                tempoRatio = tempoRatio
            )
        }

        /**
         * Phase-preserving pitch shifter for 16-bit mono PCM WAV files:
         * Applies Overlap-Add time stretch followed by linear resampling to shift vocal pitch
         * smoothly without altering spoken duration.
         */
        fun pitchShiftWavFileInPlace(wavFile: File, pitchFactor: Float): Boolean {
            if (!wavFile.exists() || abs(pitchFactor - 1.0f) < 0.025f) return false
            val factor = pitchFactor.coerceIn(0.76f, 1.32f)
            return runCatching {
                val (sampleRate, samples) = readMonoPcm16Wav(wavFile) ?: return false
                val shifted = shiftPitchSamples(samples, factor)
                writeNormalizedPcm16Wav(wavFile, shifted, sampleRate)
                true
            }.getOrDefault(false)
        }

        internal fun shiftPitchSamples(samples: FloatArray, pitchFactor: Float): FloatArray {
            if (samples.size < 512 || abs(pitchFactor - 1.0f) < 0.02f) return samples
            // Step 1: OLA time-stretch by pitchFactor so after resampling by pitchFactor duration stays 1.0x
            val winSize = 1024
            val analysisHop = 256
            val synthesisHop = (analysisHop * pitchFactor).roundToInt().coerceIn(128, 512)
            val hann = FloatArray(winSize) { i ->
                (0.5 * (1.0 - cos(2.0 * PI * i / (winSize - 1)))).toFloat()
            }
            val expectedStretchedLen = ((samples.size.toFloat() / analysisHop) * synthesisHop + winSize).toInt()
            val stretched = FloatArray(expectedStretchedLen)
            val norm = FloatArray(expectedStretchedLen)

            var readPos = 0
            var writePos = 0
            while (readPos + winSize <= samples.size && writePos + winSize <= stretched.size) {
                for (i in 0 until winSize) {
                    val w = hann[i]
                    stretched[writePos + i] += samples[readPos + i] * w
                    norm[writePos + i] += w
                }
                readPos += analysisHop
                writePos += synthesisHop
            }
            val validLen = (writePos + winSize / 2).coerceAtMost(stretched.size)
            for (i in 0 until validLen) {
                if (norm[i] > 1e-4f) stretched[i] /= norm[i]
            }

            // Step 2: Resample stretched signal at rate pitchFactor -> shifts pitch cleanly while preserving length
            val outLen = (validLen / pitchFactor).roundToInt().coerceAtLeast(1)
            val output = FloatArray(outLen)
            for (i in 0 until outLen) {
                val srcIdx = i * pitchFactor
                val i0 = srcIdx.toInt().coerceIn(0, validLen - 1)
                val i1 = (i0 + 1).coerceAtMost(validLen - 1)
                val frac = srcIdx - i0
                output[i] = stretched[i0] * (1f - frac) + stretched[i1] * frac
            }
            return output
        }

        private fun readMonoPcm16Wav(file: File): Pair<Int, FloatArray>? {
            val bytes = file.readBytes()
            if (bytes.size < 44) return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val sampleRate = bb.getInt(24).coerceIn(8_000, 48_000)
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val chunkId = String(bytes, pos, 4)
                val chunkSize = bb.getInt(pos + 4)
                if (chunkId == "data") {
                    val start = pos + 8
                    val avail = (bytes.size - start).coerceAtMost(chunkSize).coerceAtLeast(0)
                    val count = avail / 2
                    val floats = FloatArray(count)
                    for (i in 0 until count) {
                        floats[i] = bb.getShort(start + i * 2) / 32768f
                    }
                    return sampleRate to floats
                }
                pos += 8 + chunkSize.coerceAtLeast(0)
            }
            return null
        }

        internal fun writeNormalizedPcm16Wav(file: File, samples: FloatArray, sampleRate: Int) {
            var peak = 0f
            for (s in samples) {
                val a = abs(s)
                if (a > peak) peak = a
            }
            val gain = if (peak > 0.001f) minOf(0.89f / peak, 2.0f) else 1.0f
            val dataBytes = samples.size * 2
            file.parentFile?.mkdirs()
            DataOutputStream(FileOutputStream(file)).use { out ->
                out.writeBytes("RIFF")
                out.writeInt(Integer.reverseBytes(36 + dataBytes))
                out.writeBytes("WAVE")
                out.writeBytes("fmt ")
                out.writeInt(Integer.reverseBytes(16))
                out.writeShort(java.lang.Short.reverseBytes(1.toShort()).toInt())
                out.writeShort(java.lang.Short.reverseBytes(1.toShort()).toInt())
                out.writeInt(Integer.reverseBytes(sampleRate))
                out.writeInt(Integer.reverseBytes(sampleRate * 2))
                out.writeShort(java.lang.Short.reverseBytes(2.toShort()).toInt())
                out.writeShort(java.lang.Short.reverseBytes(16.toShort()).toInt())
                out.writeBytes("data")
                out.writeInt(Integer.reverseBytes(dataBytes))
                val buf = ByteBuffer.allocate(minOf(dataBytes, 16_384)).order(ByteOrder.LITTLE_ENDIAN)
                for (s in samples) {
                    val v = (s * gain).coerceIn(-1f, 1f)
                    buf.putShort((v * 32767f).roundToInt().toShort())
                    if (!buf.hasRemaining()) {
                        out.write(buf.array(), 0, buf.position())
                        buf.clear()
                    }
                }
                if (buf.position() > 0) {
                    out.write(buf.array(), 0, buf.position())
                }
            }
        }
    }
}
