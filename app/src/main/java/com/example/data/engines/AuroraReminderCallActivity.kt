package com.example.data.engines

import android.app.Activity
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Native answer screen for an AURORA reminder alarm.
 * Speech starts only after the user taps Answer; this is not a phone/VoIP call.
 * Uses Kokoro offline neural voice whenever installed and falls back strictly to
 * Android TextToSpeech if neural synthesis is unavailable or fails.
 */
class AuroraReminderCallActivity : Activity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ringtone: Ringtone? = null
    private var mediaPlayer: MediaPlayer? = null
    private var neuralAudioFile: File? = null
    private var activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusView: TextView? = null
    private var shouldSpeak = false
    private var isDismissed = false
    private var spokenText = ""
    private var reminderId = 0
    private var preferredSpeed = 1.0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
        )
        reminderId = intent.getIntExtra(AuroraReminderReceiver.EXTRA_ID, 0)
        val title = intent.getStringExtra(AuroraReminderReceiver.EXTRA_TITLE)
            .orEmpty().ifBlank { "AURORA reminder" }
        spokenText = intent.getStringExtra(AuroraReminderReceiver.EXTRA_MESSAGE)
            .orEmpty().ifBlank { title }

        val ringtonePrefs = getSharedPreferences("aurora_reminder_audio", MODE_PRIVATE)
        val selectedTone = ringtonePrefs.getString("ringtone_uri", null)
            ?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ringtone = RingtoneManager.getRingtone(
            this,
            selectedTone
        )?.apply {
            audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
            play()
        }

        val kokoro = AuroraKokoroVoiceEngine.getInstance(applicationContext)
        val (voiceId, speechSpeed) = AuroraKokoroVoiceEngine.loadVoicePreferences(applicationContext)
        preferredSpeed = speechSpeed

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0A0F1D"))
            setPadding((28 * dp).toInt(), (48 * dp).toInt(), (28 * dp).toInt(), (48 * dp).toInt())
        }
        val heading = TextView(this).apply {
            text = "AURORA"
            textSize = 30f
            setTextColor(Color.parseColor("#F8FAFC"))
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = if (kokoro.isModelInstalled()) {
                "Reminder is due · Kokoro neural voice ready"
            } else {
                "Reminder is due · Device voice fallback ready"
            }
            textSize = 15f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, (16 * dp).toInt(), 0, (12 * dp).toInt())
        }.also { statusView = it }
        val reminder = TextView(this).apply {
            text = title
            textSize = 23f
            setTextColor(Color.parseColor("#FFFFFF"))
            gravity = Gravity.CENTER
            setPadding(0, (12 * dp).toInt(), 0, (36 * dp).toInt())
        }
        val answer = Button(this).apply {
            text = "Answer · Speak reminder"
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 16f
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#059669"))
                cornerRadius = 28 * dp
            }
            setPadding((24 * dp).toInt(), (14 * dp).toInt(), (24 * dp).toInt(), (14 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (14 * dp).toInt()
            }
            setOnClickListener {
                ringtone?.stop()
                shouldSpeak = true
                getSystemService(NotificationManager::class.java)?.cancel(reminderId)
                isEnabled = false
                speakReminder(kokoro, voiceId, speechSpeed)
            }
        }
        val dismiss = Button(this).apply {
            text = "Dismiss"
            isAllCaps = false
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 15f
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#334155"))
                cornerRadius = 28 * dp
            }
            setPadding((24 * dp).toInt(), (12 * dp).toInt(), (24 * dp).toInt(), (12 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                isDismissed = true
                cleanupAudio()
                getSystemService(NotificationManager::class.java)?.cancel(reminderId)
                finish()
            }
        }
        root.addView(heading)
        root.addView(subtitle)
        root.addView(reminder)
        root.addView(answer)
        root.addView(dismiss)
        setContentView(root)
    }

    private fun speakReminder(
        kokoro: AuroraKokoroVoiceEngine,
        voiceId: Int,
        speechSpeed: Float
    ) {
        val narration = "AURORA reminder. $spokenText"
        if (!kokoro.isModelInstalled()) {
            startAndroidTtsFallback()
            return
        }
        statusView?.text = "Generating Kokoro neural reminder voice..."
        activityScope.launch {
            val result = kokoro.synthesize(
                text = narration,
                voiceId = voiceId,
                style = AuroraKokoroVoiceEngine.Style.CALM,
                speedMultiplier = speechSpeed
            )
            if (isDismissed || isFinishing || isDestroyed) {
                result.getOrNull()?.delete()
                return@launch
            }
            result.fold(
                onSuccess = { wavFile -> playKokoroAudio(wavFile) },
                onFailure = { startAndroidTtsFallback() }
            )
        }
    }

    private fun playKokoroAudio(wavFile: File) {
        runCatching {
            mediaPlayer?.release()
            neuralAudioFile?.delete()
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(wavFile.absolutePath)
                setOnPreparedListener { media ->
                    if (isDismissed || isFinishing || isDestroyed) {
                        runCatching { media.release() }
                        wavFile.delete()
                        return@setOnPreparedListener
                    }
                    statusView?.text = "Speaking via Kokoro offline neural voice"
                    media.start()
                }
                setOnCompletionListener { media ->
                    runCatching { media.release() }
                    if (mediaPlayer === media) mediaPlayer = null
                    wavFile.delete()
                    if (neuralAudioFile === wavFile) neuralAudioFile = null
                    statusView?.text = "Reminder spoken via Kokoro neural voice"
                }
                setOnErrorListener { media, _, _ ->
                    runCatching { media.release() }
                    if (mediaPlayer === media) mediaPlayer = null
                    wavFile.delete()
                    if (neuralAudioFile === wavFile) neuralAudioFile = null
                    startAndroidTtsFallback()
                    true
                }
            }
            mediaPlayer = player
            neuralAudioFile = wavFile
            player.prepareAsync()
        }.onFailure {
            wavFile.delete()
            startAndroidTtsFallback()
        }
    }

    private fun startAndroidTtsFallback() {
        if (!shouldSpeak || isDismissed || isFinishing || isDestroyed) return
        statusView?.text = "Speaking via device TextToSpeech fallback"
        runCatching {
            tts?.stop()
            tts?.shutdown()
            tts = TextToSpeech(this, this)
        }
    }

    override fun onInit(status: Int) {
        if (!shouldSpeak || isDismissed || status != TextToSpeech.SUCCESS) return
        val engine = tts ?: return
        val language = engine.setLanguage(Locale.getDefault())
        if (language == TextToSpeech.LANG_MISSING_DATA ||
            language == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            engine.setLanguage(Locale.US)
        }
        engine.setSpeechRate(preferredSpeed.coerceIn(0.6f, 2.0f))
        engine.speak("AURORA reminder. $spokenText", TextToSpeech.QUEUE_FLUSH, null, "aurora-reminder-$reminderId")
    }

    private fun cleanupAudio() {
        activityScope.cancel()
        ringtone?.stop()
        ringtone = null
        mediaPlayer?.let { player ->
            runCatching {
                player.setOnCompletionListener(null)
                player.setOnErrorListener(null)
                player.release()
            }
        }
        mediaPlayer = null
        neuralAudioFile?.delete()
        neuralAudioFile = null
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    override fun onDestroy() {
        isDismissed = true
        cleanupAudio()
        super.onDestroy()
    }
}
