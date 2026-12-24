package com.example.assistant

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.engines.AuroraKokoroVoiceEngine
import com.example.data.engines.AuroraVoiceProfiles
import com.example.data.engines.CartesiaVoiceEngine
import com.example.data.engines.ClonedVoiceProfile
import com.example.data.engines.CloudTtsResult
import com.example.data.engines.ElevenLabsVoiceEngine
import com.example.data.engines.VoiceCloneEngine
import com.example.data.engines.VoiceExpressionSegment
import com.example.domain.model.OrbState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceAssistantEngine"

class VoiceAssistantEngine(
    context: Context,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext

    private val _orbState = MutableStateFlow(OrbState.IDLE)
    val orbState: StateFlow<OrbState> = _orbState.asStateFlow()

    private val _liveTranscript = MutableStateFlow("")
    val liveTranscript: StateFlow<String> = _liveTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0.15f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _statusMessage = MutableStateFlow("AURORA Ambient · Tap orb or speak")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _finalTranscripts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val finalTranscripts: SharedFlow<String> = _finalTranscripts.asSharedFlow()

    private val _isWakeWordListening = MutableStateFlow(false)
    val isWakeWordListening: StateFlow<Boolean> = _isWakeWordListening.asStateFlow()

    private val _wakeWordDetected = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val wakeWordDetected: SharedFlow<String> = _wakeWordDetected.asSharedFlow()

    private val _speechFinished = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val speechFinished: SharedFlow<Unit> = _speechFinished.asSharedFlow()

    private data class QueuedSentence(
        val text: String,
        val speed: Float,
        val pitchMultiplier: Float,
        val kokoroStyle: AuroraKokoroVoiceEngine.Style,
        val voiceId: Int,
        val voiceName: String,
        val clonedProfile: ClonedVoiceProfile? = null,
        val pauseAfterMs: Int = 90
    )

    private val speechQueueLock = Any()
    private val speechQueue = ArrayDeque<QueuedSentence>()
    @Volatile private var isDrainingQueue = false
    @Volatile private var streamSpeechOpen = false
    @Volatile private var speechGeneration = 0L

    // In-memory session exhaustion flags (reset automatically on next app session)
    @Volatile private var tier1CartesiaExhausted = false
    @Volatile private var tier2ElevenLabsExhausted = false

    private var speechRecognizer: SpeechRecognizer? = null
    private var wakeRecognizer: SpeechRecognizer? = null
    private var wakeRestartJob: Job? = null
    private var wakeLanguageTag: String = "en-US"
    private var wakeLoopDesired = false
    private var commandListeningActive = false
    @Volatile private var liveConversationEnabled = false
    private var liveLanguageTag = "en-US"
    private var liveHapticsEnabled = true
    private var liveRestartJob: Job? = null
    private var liveRetryAttempt = 0
    private val liveRetryBaseMs = 650L
    private val liveRetryMaxMs = 6_000L
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pulseJob: Job? = null
    private val cartesiaVoice by lazy { CartesiaVoiceEngine.getInstance(appContext) }
    private val elevenLabsVoice by lazy { ElevenLabsVoiceEngine.getInstance(appContext) }
    private val kokoroVoice by lazy { AuroraKokoroVoiceEngine.getInstance(appContext) }
    private val voiceCloneEngine by lazy { VoiceCloneEngine.getInstance(appContext) }
    val kokoroStatus get() = kokoroVoice.status
    @Volatile var preferredVoiceName: String = "Nova"
    private var neuralSpeechJob: Job? = null
    private var neuralPlayer: MediaPlayer? = null
    private var neuralAudioFile: File? = null

    init {
        initTts()
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.US
                    ttsReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _orbState.value = OrbState.SPEAKING
                            startAmbientPulse(isSpeaking = true)
                        }

                        override fun onDone(utteranceId: String?) {
                            onCurrentUtteranceFinished()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            onCurrentUtteranceFinished()
                        }
                    })
                }
            }
        }.onFailure {
            Log.w(TAG, "TextToSpeech unavailable on device", it)
        }
    }

    fun triggerWakeHaptic(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(28L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(28L)
                }
            }
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startWakeWordListener(languageTag: String = "en-US") {
        wakeLanguageTag = languageTag
        wakeLoopDesired = true
        if (commandListeningActive || !SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _isWakeWordListening.value = SpeechRecognizer.isRecognitionAvailable(appContext)
            return
        }
        launchWakeRecognizerPass()
    }

    fun stopWakeWordListener() {
        wakeLoopDesired = false
        wakeRestartJob?.cancel()
        _isWakeWordListening.value = false
        scope.launch(Dispatchers.Main) {
            runCatching { wakeRecognizer?.destroy() }
            wakeRecognizer = null
        }
    }

    private fun launchWakeRecognizerPass() {
        if (!wakeLoopDesired || commandListeningActive || !SpeechRecognizer.isRecognitionAvailable(appContext)) {
            return
        }
        wakeRestartJob?.cancel()
        scope.launch(Dispatchers.Main) {
            runCatching {
                wakeRecognizer?.destroy()
                // Use Android's on-device recognizer only. Do not silently fall back
                // to a cloud-backed recognizer for an always-listening wake phrase.
                val recognizer = if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
                ) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
                } else {
                    _isWakeWordListening.value = false
                    wakeLoopDesired = false
                    _statusMessage.value =
                        "Offline wake phrase unavailable · Install an offline speech pack or use the assistant button"
                    return@runCatching
                }
                wakeRecognizer = recognizer
                _isWakeWordListening.value = true
                _statusMessage.value = "AURORA · On-device wake phrase listening"

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit

                    override fun onError(error: Int) {
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            _isWakeWordListening.value = false
                            wakeLoopDesired = false
                            return
                        }
                        if (wakeLoopDesired && !commandListeningActive) {
                            wakeRestartJob?.cancel()
                            wakeRestartJob = scope.launch {
                                delay(950)
                                launchWakeRecognizerPass()
                            }
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (containsWakePhrase(partial)) {
                            handleWakeMatch(partial)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val best = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (containsWakePhrase(best)) {
                            handleWakeMatch(best)
                        } else if (wakeLoopDesired && !commandListeningActive) {
                            wakeRestartJob?.cancel()
                            wakeRestartJob = scope.launch {
                                delay(700)
                                launchWakeRecognizerPass()
                            }
                        }
                    }
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, wakeLanguageTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
                recognizer.startListening(intent)
            }.onFailure { err ->
                Log.w(TAG, "Wake-word recognizer pass failed", err)
                _isWakeWordListening.value = false
            }
        }
    }

    private fun containsWakePhrase(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase(Locale.US)
        return lower.contains("hey aurora") || lower.contains("ok aurora") || lower == "aurora"
    }

    private fun handleWakeMatch(fullHeard: String) {
        wakeRestartJob?.cancel()
        scope.launch(Dispatchers.Main) {
            runCatching { wakeRecognizer?.destroy() }
            wakeRecognizer = null
        }
        val remainder = fullHeard
            .replace(Regex("^(hey|ok)\\s+aurora[,\\s]*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^aurora[,\\s]*", RegexOption.IGNORE_CASE), "")
            .trim()
        _wakeWordDetected.tryEmit(remainder)
    }

    /**
     * Starts a hands-free turn-taking session. Android's recognizer listens for one utterance
     * at a time; after the response is spoken, listening resumes automatically.
     */
    fun startLiveConversation(languageTag: String = "en-US", hapticsEnabled: Boolean = true) {
        liveLanguageTag = languageTag
        liveHapticsEnabled = hapticsEnabled
        liveConversationEnabled = true
        liveRetryAttempt = 0
        liveRestartJob?.cancel()
        stopWakeWordListener()
        startListening(liveLanguageTag, liveHapticsEnabled)
    }

    /** Ends the live session and releases any active recognition/speech playback. */
    fun stopLiveConversation() {
        liveConversationEnabled = false
        liveRetryAttempt = 0
        liveRestartJob?.cancel()
        liveRestartJob = null
        stopListening()
        stopSpeaking()
        _orbState.value = OrbState.IDLE
        _statusMessage.value = "AURORA Ambient · Live conversation stopped"
    }

    fun isLiveConversationActive(): Boolean = liveConversationEnabled

    private fun resumeLiveListening(delayMs: Long = 450L) {
        if (!liveConversationEnabled) return
        liveRestartJob?.cancel()
        liveRestartJob = scope.launch {
            delay(delayMs.coerceIn(0L, liveRetryMaxMs))
            if (liveConversationEnabled && !commandListeningActive &&
                _orbState.value != OrbState.SPEAKING
            ) {
                startListening(liveLanguageTag, liveHapticsEnabled)
            }
        }
    }

    private fun scheduleLiveListeningRetry() {
        if (!liveConversationEnabled) return
        val exponent = liveRetryAttempt.coerceAtMost(4)
        val delayMs = (liveRetryBaseMs * (1L shl exponent)).coerceAtMost(liveRetryMaxMs)
        liveRetryAttempt = (liveRetryAttempt + 1).coerceAtMost(5)
        resumeLiveListening(delayMs)
    }

    fun startListening(languageTag: String = "en-US", hapticsEnabled: Boolean = true) {
        triggerWakeHaptic(hapticsEnabled)
        stopSpeaking()
        commandListeningActive = true
        wakeRestartJob?.cancel()
        _liveTranscript.value = ""

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _orbState.value = OrbState.LISTENING
            _statusMessage.value = "Speech recognizer unavailable · Type or tap a command"
            startAmbientPulse(isSpeaking = false)
            commandListeningActive = false
            return
        }

        scope.launch(Dispatchers.Main) {
            runCatching {
                wakeRecognizer?.destroy()
                wakeRecognizer = null
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                speechRecognizer = recognizer

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _orbState.value = OrbState.LISTENING
                        _statusMessage.value = "AURORA Ambient · Listening..."
                    }

                    override fun onBeginningOfSpeech() {
                        _orbState.value = OrbState.LISTENING
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.12f, 1.0f)
                        _audioLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _orbState.value = OrbState.THINKING
                        _statusMessage.value = "AURORA Ambient · Thinking..."
                    }

                    override fun onError(error: Int) {
                        Log.w(TAG, "SpeechRecognizer error code: $error")
                        commandListeningActive = false
                        pulseJob?.cancel()
                        _audioLevel.value = 0.15f
                        _orbState.value = OrbState.IDLE
                        _statusMessage.value = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that · Tap orb or type below"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required for voice"
                            else -> "Voice paused · Tap orb or type below"
                        }
                        if (wakeLoopDesired && !liveConversationEnabled) {
                            launchWakeRecognizerPass()
                        } else if (liveConversationEnabled &&
                            error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                        ) {
                            scheduleLiveListeningRetry()
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        commandListeningActive = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull()?.trim().orEmpty()
                        if (best.isNotEmpty()) {
                            liveRetryAttempt = 0
                            _liveTranscript.value = best
                            _orbState.value = OrbState.THINKING
                            _statusMessage.value = "AURORA Ambient · Processing \"$best\""
                            _finalTranscripts.tryEmit(best)
                        } else {
                            _orbState.value = OrbState.IDLE
                            _statusMessage.value = "AURORA Ambient · Idle"
                        }
                        if (wakeLoopDesired && !liveConversationEnabled) {
                            wakeRestartJob = scope.launch {
                                delay(1200)
                                launchWakeRecognizerPass()
                            }
                        } else if (liveConversationEnabled && best.isEmpty()) {
                            resumeLiveListening(700L)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotEmpty()) {
                            _liveTranscript.value = partial
                            _statusMessage.value = "Listening: \"$partial\""
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                recognizer.startListening(intent)
            }.onFailure { err ->
                Log.e(TAG, "Failed to start SpeechRecognizer", err)
                commandListeningActive = false
                _orbState.value = OrbState.IDLE
                _statusMessage.value = "Voice ready via quick-ask · Tap orb to retry"
                if (liveConversationEnabled) resumeLiveListening(1200L)
            }
        }
    }

    fun stopListening() {
        commandListeningActive = false
        pulseJob?.cancel()
        scope.launch(Dispatchers.Main) {
            runCatching { speechRecognizer?.stopListening() }
        }
        if (_orbState.value == OrbState.LISTENING) {
            _orbState.value = OrbState.IDLE
            _statusMessage.value = "AURORA Ambient · Idle (Tap orb or ask below)"
        }
        if (wakeLoopDesired) {
            launchWakeRecognizerPass()
        }
    }

    fun setOrbStateManual(state: OrbState, status: String? = null) {
        _orbState.value = state
        status?.let { _statusMessage.value = it }
        when (state) {
            OrbState.IDLE -> {
                pulseJob?.cancel()
                _audioLevel.value = 0.15f
                _statusMessage.value = status ?: "AURORA Ambient · Idle (Tap orb or ask below)"
            }
            OrbState.LISTENING -> {
                _statusMessage.value = status ?: "AURORA Ambient · Listening (Tap orb to cycle states)"
                startAmbientPulse(isSpeaking = false)
            }
            OrbState.THINKING -> {
                _statusMessage.value = status ?: "AURORA Ambient · Thinking across models..."
                startAmbientPulse(isSpeaking = false)
            }
            OrbState.SPEAKING -> {
                _statusMessage.value = status ?: "AURORA Ambient · Speaking response"
                startAmbientPulse(isSpeaking = true)
            }
        }
    }

    fun beginStreamingSpeech() {
        stopSpeaking()
        streamSpeechOpen = true
    }

    fun enqueueSpeechSentence(
        sentence: String,
        speed: Float = 1.0f,
        voiceName: String = preferredVoiceName
    ) {
        val clonedProfile = voiceCloneEngine.getProfileByToken(voiceName)
        val basePersonaName = if (clonedProfile != null) "Nova" else voiceName
        val expressiveSegments: List<VoiceExpressionSegment> =
            AuroraVoiceProfiles.analyzeVoiceExpressionSegments(
                rawText = sentence,
                voiceName = basePersonaName,
                userSpeed = speed
            )
        if (expressiveSegments.isEmpty()) return

        val resolvedVoiceId = clonedProfile?.baseKokoroSpeakerId
            ?: AuroraKokoroVoiceEngine.resolveVoiceIdForPreference(voiceName)

        val shouldStart = synchronized(speechQueueLock) {
            expressiveSegments.forEach { seg ->
                val effectivePitch = if (clonedProfile != null) {
                    val emotionDelta = seg.pitchMultiplier / AuroraVoiceProfiles.findBuiltIn(basePersonaName).basePitch
                    (clonedProfile.pitchShiftRatio * emotionDelta).coerceIn(0.76f, 1.32f)
                } else {
                    seg.pitchMultiplier
                }
                val effectiveSpeed = if (clonedProfile != null) {
                    (seg.speedMultiplier * clonedProfile.tempoRatio).coerceIn(0.65f, 1.75f)
                } else {
                    seg.speedMultiplier
                }
                speechQueue.addLast(
                    QueuedSentence(
                        text = seg.spokenText,
                        speed = effectiveSpeed,
                        pitchMultiplier = effectivePitch,
                        kokoroStyle = seg.kokoroStyle,
                        voiceId = resolvedVoiceId,
                        voiceName = voiceName,
                        clonedProfile = clonedProfile,
                        pauseAfterMs = seg.pauseAfterMs
                    )
                )
            }
            if (!isDrainingQueue) {
                isDrainingQueue = true
                true
            } else {
                false
            }
        }
        if (shouldStart) {
            playNextQueuedSentence(speechGeneration)
        }
    }

    fun markSpeechStreamComplete() {
        streamSpeechOpen = false
        val queueEmpty = synchronized(speechQueueLock) { speechQueue.isEmpty() && !isDrainingQueue }
        if (queueEmpty) {
            finishSpeakingCycle()
        }
    }

    private fun playNextQueuedSentence(generation: Long) {
        if (generation != speechGeneration) return
        val next = synchronized(speechQueueLock) {
            if (speechQueue.isEmpty()) {
                isDrainingQueue = false
                null
            } else {
                speechQueue.removeFirst()
            }
        }
        if (next == null) {
            if (!streamSpeechOpen) {
                finishSpeakingCycle()
            }
            return
        }

        _orbState.value = OrbState.SPEAKING
        startAmbientPulse(isSpeaking = true)
        neuralSpeechJob?.cancel()
        neuralSpeechJob = scope.launch {
            val generated = withContext(Dispatchers.IO) {
                generateWithVoiceFallbacks(next)
            }
            if (generation != speechGeneration) {
                generated?.delete()
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (generation != speechGeneration) {
                    generated?.delete()
                    return@withContext
                }
                if (generated != null) {
                    playNeuralAudio(
                        file = generated,
                        fallbackText = next.text,
                        speed = next.speed,
                        pitchMultiplier = next.pitchMultiplier,
                        pauseAfterMs = next.pauseAfterMs,
                        generation = generation
                    )
                } else {
                    speakWithAndroid(
                        text = next.text,
                        speed = next.speed,
                        pitchMultiplier = next.pitchMultiplier,
                        generation = generation
                    )
                }
            }
        }
    }

    private fun onCurrentUtteranceFinished(pauseAfterMs: Int = 0) {
        val gen = speechGeneration
        val hasMore = synchronized(speechQueueLock) { speechQueue.isNotEmpty() }
        if (hasMore) {
            if (pauseAfterMs > 20) {
                scope.launch {
                    delay(pauseAfterMs.toLong().coerceAtMost(320L))
                    if (gen == speechGeneration) playNextQueuedSentence(gen)
                }
            } else {
                playNextQueuedSentence(gen)
            }
        } else {
            synchronized(speechQueueLock) { isDrainingQueue = false }
            if (!streamSpeechOpen) {
                finishSpeakingCycle()
            }
        }
    }

    private fun finishSpeakingCycle() {
        pulseJob?.cancel()
        _audioLevel.value = 0.15f
        if (_orbState.value == OrbState.SPEAKING) {
            _orbState.value = OrbState.IDLE
            _statusMessage.value = if (liveConversationEnabled) {
                "AURORA Live · Listening next..."
            } else {
                "AURORA Ambient · Idle (Tap orb or ask below)"
            }
        }
        _speechFinished.tryEmit(Unit)
        resumeLiveListening()
    }

    fun speak(
        text: String,
        speed: Float = 1.0f,
        autoRead: Boolean = true,
        voiceName: String = preferredVoiceName
    ) {
        if (!autoRead || text.isBlank()) {
            setOrbStateManual(OrbState.SPEAKING)
            scope.launch {
                delay(1800)
                if (_orbState.value == OrbState.SPEAKING) {
                    setOrbStateManual(OrbState.IDLE)
                }
            }
            return
        }
        stopSpeaking()
        if (text.isBlank()) return
        streamSpeechOpen = false
        enqueueSpeechSentence(text, speed, voiceName)
    }

    /**
     * Unified 4-tier automatic TTS waterfall entry point using the selected front-end voice index (0..5).
     * Tier 1: Cartesia (sonic-3) -> Tier 2: ElevenLabs (eleven_flash_v2_5) ->
     * Tier 3: Existing offline neural voice -> Tier 4: Android TextToSpeech.
     */
    fun speakWithWaterfall(
        text: String,
        selectedVoiceIndex: Int,
        speed: Float = 1.0f
    ) {
        val voiceName = resolveVoiceName(selectedVoiceIndex)
        speak(text = text, speed = speed, autoRead = true, voiceName = voiceName)
    }

    private fun resolveVoiceIndex(voiceName: String): Int =
        AuroraVoiceProfiles.resolveVoiceIndex(voiceName)

    private fun resolveVoiceName(selectedVoiceIndex: Int): String =
        AuroraVoiceProfiles.resolveVoiceNameByIndex(selectedVoiceIndex)

    private suspend fun generateWithVoiceFallbacks(next: QueuedSentence): File? {
        val cloned = next.clonedProfile
        val voiceIndex = resolveVoiceIndex(next.voiceName)

        // When a cloned profile has an ElevenLabs instant clone ID, prioritize Tier 2 directly for authentic cloud cloning.
        if (cloned?.elevenLabsVoiceId != null && !tier2ElevenLabsExhausted && elevenLabsVoice.isConfigured()) {
            val stability = when (next.kokoroStyle) {
                AuroraKokoroVoiceEngine.Style.ENERGETIC -> 0.36
                AuroraKokoroVoiceEngine.Style.CALM -> 0.68
                else -> 0.50
            }
            when (val res = elevenLabsVoice.synthesizeStream(
                text = next.text,
                voiceIndex = voiceIndex,
                overrideVoiceId = cloned.elevenLabsVoiceId,
                stability = stability
            )) {
                is CloudTtsResult.Success -> return res.audioFile
                is CloudTtsResult.Exhausted -> tier2ElevenLabsExhausted = true
                is CloudTtsResult.Unavailable -> Unit
            }
        }

        // Tier 1: Cartesia (sonic-3) — for built-in voices when API key is configured
        if (cloned == null && !tier1CartesiaExhausted && cartesiaVoice.isConfigured()) {
            when (val res = cartesiaVoice.synthesize(text = next.text, voiceIndex = voiceIndex)) {
                is CloudTtsResult.Success -> return res.audioFile
                is CloudTtsResult.Exhausted -> tier1CartesiaExhausted = true
                is CloudTtsResult.Unavailable -> Unit
            }
        }

        // Tier 2: ElevenLabs (eleven_flash_v2_5 stream)
        if (cloned == null && !tier2ElevenLabsExhausted && elevenLabsVoice.isConfigured()) {
            val stability = when (next.kokoroStyle) {
                AuroraKokoroVoiceEngine.Style.ENERGETIC -> 0.35
                AuroraKokoroVoiceEngine.Style.CALM -> 0.72
                else -> 0.50
            }
            when (val res = elevenLabsVoice.synthesizeStream(
                text = next.text,
                voiceIndex = voiceIndex,
                stability = stability
            )) {
                is CloudTtsResult.Success -> return res.audioFile
                is CloudTtsResult.Exhausted -> tier2ElevenLabsExhausted = true
                is CloudTtsResult.Unavailable -> Unit
            }
        }

        // Tier 3: Offline neural Kokoro / Sherpa-ONNX with expressive style + pitch adaptation (supports Cloned & Built-in voices!)
        if (kokoroVoice.isModelInstalled()) {
            val baseProfile = AuroraVoiceProfiles.findBuiltIn(next.voiceName)
            // Apply emoji prosody pitch modulation relative to natural voice pitch (or full clone pitch ratio)
            val pitchRatio = if (cloned != null) {
                next.pitchMultiplier
            } else {
                (next.pitchMultiplier / baseProfile.basePitch).coerceIn(0.86f, 1.16f)
            }
            val audio = runCatching {
                kokoroVoice.synthesize(
                    text = next.text,
                    voiceId = next.voiceId,
                    style = next.kokoroStyle,
                    speedMultiplier = next.speed,
                    pitchMultiplier = pitchRatio
                ).getOrThrow()
            }.getOrNull()
            if (audio != null) return audio
        }

        // Tier 4 fallback handled by caller via Android TextToSpeech
        return null
    }

    private fun speakWithAndroid(
        text: String,
        speed: Float,
        pitchMultiplier: Float = 1.0f,
        generation: Long = speechGeneration
    ) {
        if (generation != speechGeneration) return
        if (ttsReady && tts != null) {
            tts?.setPitch(pitchMultiplier.coerceIn(0.75f, 1.35f))
            tts?.setSpeechRate(speed.coerceIn(0.6f, 2.0f))
            _orbState.value = OrbState.SPEAKING
            _statusMessage.value = "AURORA · Speaking"
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        } else {
            scope.launch {
                delay(1200)
                if (generation == speechGeneration) {
                    onCurrentUtteranceFinished()
                }
            }
        }
    }

    private fun playNeuralAudio(
        file: File,
        fallbackText: String,
        speed: Float,
        pitchMultiplier: Float = 1.0f,
        pauseAfterMs: Int = 90,
        generation: Long = speechGeneration
    ) {
        if (generation != speechGeneration) {
            file.delete()
            return
        }
        runCatching {
            neuralPlayer?.release()
            neuralAudioFile?.delete()
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            }
            player.setDataSource(file.absolutePath)
            player.setOnPreparedListener { media ->
                if (generation != speechGeneration) {
                    runCatching { media.release() }
                    file.delete()
                    return@setOnPreparedListener
                }
                _statusMessage.value = "AURORA · Speaking"
                media.start()
            }
            player.setOnCompletionListener { media ->
                runCatching { media.release() }
                if (neuralPlayer === media) neuralPlayer = null
                file.delete()
                if (neuralAudioFile === file) neuralAudioFile = null
                if (generation == speechGeneration) {
                    onCurrentUtteranceFinished(pauseAfterMs)
                }
            }
            player.setOnErrorListener { media, _, _ ->
                runCatching { media.release() }
                if (neuralPlayer === media) neuralPlayer = null
                file.delete()
                if (neuralAudioFile === file) neuralAudioFile = null
                if (generation == speechGeneration) {
                    speakWithAndroid(fallbackText, speed, pitchMultiplier, generation)
                }
                true
            }
            neuralPlayer = player
            neuralAudioFile = file
            player.prepareAsync()
        }.onFailure {
            file.delete()
            neuralAudioFile = null
            if (generation == speechGeneration) {
                speakWithAndroid(fallbackText, speed, pitchMultiplier, generation)
            }
        }
    }

    fun stopSpeaking() {
        speechGeneration += 1L
        streamSpeechOpen = false
        synchronized(speechQueueLock) {
            speechQueue.clear()
            isDrainingQueue = false
        }
        neuralSpeechJob?.cancel()
        neuralSpeechJob = null
        neuralPlayer?.let { player ->
            runCatching {
                player.setOnCompletionListener(null)
                player.setOnPreparedListener(null)
                player.setOnErrorListener(null)
                player.release()
            }
        }
        neuralPlayer = null
        neuralAudioFile?.delete()
        neuralAudioFile = null
        pulseJob?.cancel()
        _audioLevel.value = 0.15f
        runCatching { tts?.stop() }
        if (_orbState.value == OrbState.SPEAKING) {
            _orbState.value = OrbState.IDLE
            _statusMessage.value = "AURORA Ambient · Idle (Tap orb or ask below)"
        }
    }

    private fun startAmbientPulse(isSpeaking: Boolean) {
        pulseJob?.cancel()
        pulseJob = scope.launch {
            var phase = 0f
            while (isActive) {
                phase += if (isSpeaking) 0.45f else 0.28f
                val wave = ((kotlin.math.sin(phase.toDouble()) + 1.0) * 0.35 + 0.25).toFloat()
                _audioLevel.value = wave
                delay(70)
            }
        }
    }

    fun release() {
        wakeLoopDesired = false
        liveConversationEnabled = false
        liveRestartJob?.cancel()
        liveRestartJob = null
        neuralSpeechJob?.cancel()
        neuralSpeechJob = null
        neuralPlayer?.let { player ->
            runCatching {
                player.setOnCompletionListener(null)
                player.release()
            }
        }
        neuralPlayer = null
        neuralAudioFile?.delete()
        neuralAudioFile = null
        wakeRestartJob?.cancel()
        pulseJob?.cancel()
        scope.launch(Dispatchers.Main) {
            runCatching { wakeRecognizer?.destroy() }
            wakeRecognizer = null
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
        }
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
