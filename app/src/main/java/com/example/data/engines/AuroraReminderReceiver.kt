package com.example.data.engines

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/** Delivers user-created local reminders. Notifications are posted only after the scheduled time. */
class AuroraReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "AURORA reminder" }
        val message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty()
        val id = intent.getIntExtra(EXTRA_ID, title.hashCode())
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "AURORA reminders", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(message.ifBlank { "Your reminder is due." })
                .setAutoCancel(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(message.ifBlank { "Your reminder is due." })
                .setAutoCancel(true)
                .build()
        }
        manager.notify(id, notification)
    }

    companion object {
        const val EXTRA_ID = "com.example.aurora.reminder.ID"
        const val EXTRA_TITLE = "com.example.aurora.reminder.TITLE"
        const val EXTRA_MESSAGE = "com.example.aurora.reminder.MESSAGE"
        private const val CHANNEL_ID = "aurora_reminders"

        fun schedule(context: Context, id: Int, title: String, message: String, atMillis: Long): Boolean {
            if (atMillis <= System.currentTimeMillis()) return false
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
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
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
                true
            }.getOrDefault(false)
        }

        fun cancel(context: Context, id: Int): Boolean {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            val intent = Intent(context, AuroraReminderReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context, id, intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: return false
            alarmManager.cancel(pending)
            pending.cancel()
            return true
        }
    }
}
