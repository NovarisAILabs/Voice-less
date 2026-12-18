package com.example.data.engines

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import org.json.JSONObject

/** Delivers alarm-style reminders and restores future schedules after device reboot. */
class AuroraReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            restoreScheduledReminders(context)
            return
        }
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "AURORA reminder" }
        val message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty().ifBlank { title }
        val id = intent.getIntExtra(EXTRA_ID, title.hashCode())
        preferences(context).edit().remove(reminderKey(id)).apply()

        val ringtonePrefs = context.getSharedPreferences("aurora_reminder_audio", Context.MODE_PRIVATE)
        val selectedTone = ringtonePrefs.getString("ringtone_uri", null)
            ?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AURORA voice reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alarm-style reminders with an answer screen and spoken message"
                enableVibration(true)
                setSound(
                    selectedTone,
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }

        val answerIntent = Intent(context, AuroraReminderCallActivity::class.java).apply {
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, message)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val answerPending = PendingIntent.getActivity(
            context,
            id,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText("AURORA is ready to speak your reminder.")
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setPriority(Notification.PRIORITY_MAX)
            .setDefaults(Notification.DEFAULT_VIBRATE)
            .setAutoCancel(false)
            .setOngoing(true)
            .setFullScreenIntent(answerPending, true)
            .setContentIntent(answerPending)
            .build()
        runCatching { manager.notify(id, notification) }
    }

    companion object {
        const val EXTRA_ID = "com.example.aurora.reminder.ID"
        const val EXTRA_TITLE = "com.example.aurora.reminder.TITLE"
        const val EXTRA_MESSAGE = "com.example.aurora.reminder.MESSAGE"
        private const val CHANNEL_ID = "aurora_voice_reminders"
        private const val PREFS_NAME = "aurora_scheduled_reminders"
        private const val KEY_PREFIX = "reminder_"

        private fun preferences(context: Context) =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        private fun reminderKey(id: Int) = KEY_PREFIX + id

        fun schedule(context: Context, id: Int, title: String, message: String, atMillis: Long): Boolean {
            if (atMillis <= System.currentTimeMillis()) return false
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            val saved = JSONObject()
                .put("id", id)
                .put("title", title)
                .put("message", message)
                .put("atMillis", atMillis)
            preferences(context).edit().putString(reminderKey(id), saved.toString()).apply()
            val scheduled = scheduleAlarm(context, alarmManager, id, title, message, atMillis)
            if (!scheduled) preferences(context).edit().remove(reminderKey(id)).apply()
            return scheduled
        }

        private fun scheduleAlarm(
            context: Context,
            alarmManager: AlarmManager,
            id: Int,
            title: String,
            message: String,
            atMillis: Long
        ): Boolean {
            val intent = Intent(context, AuroraReminderReceiver::class.java).apply {
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_MESSAGE, message)
            }
            val pending = PendingIntent.getBroadcast(
                context, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return runCatching {
                val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    alarmManager.canScheduleExactAlarms()
                if (canExact) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
                }
                true
            }.getOrDefault(false)
        }

        private fun restoreScheduledReminders(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val prefs = preferences(context)
            val now = System.currentTimeMillis()
            prefs.all.forEach { (key, raw) ->
                if (!key.startsWith(KEY_PREFIX) || raw !is String) return@forEach
                runCatching {
                    val saved = JSONObject(raw)
                    val id = saved.getInt("id")
                    val atMillis = saved.getLong("atMillis")
                    if (atMillis > now) {
                        scheduleAlarm(
                            context, alarmManager, id,
                            saved.optString("title", "AURORA reminder"),
                            saved.optString("message", ""),
                            atMillis
                        )
                    } else {
                        prefs.edit().remove(key).apply()
                    }
                }.onFailure {
                    prefs.edit().remove(key).apply()
                }
            }
        }

        fun cancel(context: Context, id: Int): Boolean {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            val intent = Intent(context, AuroraReminderReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context, id, intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            preferences(context).edit().remove(reminderKey(id)).apply()
            if (pending == null) return true
            alarmManager.cancel(pending)
            pending.cancel()
            return true
        }
    }
}
