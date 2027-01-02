package com.example.assistant

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Opt-in notification-listener adapter.
 *
 * This first implementation deliberately records no notification text, titles, package names,
 * or payloads. It only exposes connection lifecycle in logs so provisioning can be verified.
 * Reading/forwarding notification content requires a separate, explicit feature and consent.
 */
class AuroraNotificationListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Notification listener connected; content access remains unused.")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.i(TAG, "Notification listener disconnected.")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Intentionally do not inspect or persist notification content.
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Intentionally do not inspect or persist notification content.
    }

    companion object {
        private const val TAG = "AuroraNotifAdapter"
    }
}
