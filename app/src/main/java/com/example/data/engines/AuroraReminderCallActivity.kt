package com.example.data.engines

import android.app.Activity
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/**
 * Native answer screen for an AURORA reminder alarm.
 * Speech starts only after the user taps Answer; this is not a phone/VoIP call.
 */
class AuroraReminderCallActivity : Activity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ringtone: Ringtone? = null
    private var shouldSpeak = false
    private var spokenText = ""
    private var reminderId = 0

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

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48)
        }
        val heading = TextView(this).apply {
            text = "AURORA"
            textSize = 30f
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "Reminder is due"
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 12)
        }
        val reminder = TextView(this).apply {
            text = title
            textSize = 23f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 32)
        }
        val answer = Button(this).apply {
            text = "Answer · Speak reminder"
            isAllCaps = false
            setOnClickListener {
                ringtone?.stop()
                shouldSpeak = true
                tts = TextToSpeech(this@AuroraReminderCallActivity, this@AuroraReminderCallActivity)
                getSystemService(NotificationManager::class.java)?.cancel(reminderId)
                it.isEnabled = false
            }
        }
        val dismiss = Button(this).apply {
            text = "Dismiss"
            isAllCaps = false
            setOnClickListener {
                ringtone?.stop()
                tts?.stop()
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

    override fun onInit(status: Int) {
        if (!shouldSpeak || status != TextToSpeech.SUCCESS) return
        val engine = tts ?: return
        val language = engine.setLanguage(Locale.getDefault())
        if (language == TextToSpeech.LANG_MISSING_DATA ||
            language == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            engine.setLanguage(Locale.US)
        }
        engine.speak("AURORA reminder. $spokenText", TextToSpeech.QUEUE_FLUSH, null, "aurora-reminder-$reminderId")
    }

    override fun onDestroy() {
        ringtone?.stop()
        ringtone = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}
