package com.example.assistant

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.SearchManager
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.OverlayWidgetKind

const val EXTRA_OVERLAY_WIDGET = "extra_overlay_widget"
const val EXTRA_OPEN_ACCESSIBILITY = "extra_open_accessibility"
private const val QUICK_OVERLAY_CHANNEL_ID = "aurora_quick_overlay"
private const val QUICK_OVERLAY_NOTIF_ID = 4091

/**
 * Canonical launcher so EVERY overlay trigger across AURORA invokes the real
 * translucent system-overlay Activity ([AssistOverlayActivity]) rather than an in-app screen.
 */
fun launchAuroraSystemOverlay(
    context: Context,
    query: String? = null,
    widgetKind: OverlayWidgetKind? = null,
    openAccessibilityMenu: Boolean = false
) {
    val intent = Intent(context, AssistOverlayActivity::class.java).apply {
        addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        )
        if (!query.isNullOrBlank()) {
            putExtra(SearchManager.QUERY, query)
        }
        if (widgetKind != null) {
            putExtra(EXTRA_OVERLAY_WIDGET, widgetKind.name)
        }
        if (openAccessibilityMenu) {
            putExtra(EXTRA_OPEN_ACCESSIBILITY, true)
        }
    }
    context.startActivity(intent)
}

/**
 * Requests Android 13+ Quick Settings Tile pinning directly from the Accessibility Menu.
 */
fun requestPinAuroraQuickTile(context: Context, onResult: (String) -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
        if (statusBarManager != null) {
            val component = ComponentName(context, AuroraQuickSettingsTileService::class.java)
            statusBarManager.requestAddTileService(
                component,
                "AURORA",
                Icon.createWithResource(context, R.drawable.ic_aurora_tile),
                ContextCompat.getMainExecutor(context)
            ) { resultCode ->
                val msg = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "AURORA Quick Settings Tile pinned! Swipe down from any app to invoke AURORA."
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "AURORA Quick Settings Tile is already pinned."
                    else ->
                        "You can add the AURORA tile from your Quick Settings edit menu."
                }
                onResult(msg)
            }
            return
        }
    }
    onResult("Swipe down Android Quick Settings, tap Edit, and drag AURORA to summon it over any app.")
}

/**
 * Manages the optional persistent quick-launch notification so users can invoke AURORA Overlay
 * or the Accessibility Menu from Android's shade over any foreground app.
 */
object AuroraQuickOverlayNotifier {
    fun show(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                QUICK_OVERLAY_CHANNEL_ID,
                "AURORA Quick Overlay",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Summon AURORA Voice Overlay or Accessibility Menu over any app"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        val overlayIntent = Intent(context, AssistOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val overlayPending = PendingIntent.getActivity(
            context,
            101,
            overlayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accessIntent = Intent(context, AssistOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_OPEN_ACCESSIBILITY, true)
        }
        val accessPending = PendingIntent.getActivity(
            context,
            102,
            accessIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, QUICK_OVERLAY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_aurora_tile)
            .setContentTitle("AURORA Quick Overlay Ready")
            .setContentText("Tap to invoke AURORA over any app or open Accessibility controls.")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(overlayPending)
            .addAction(R.drawable.ic_aurora_tile, "Ask AURORA", overlayPending)
            .addAction(R.drawable.ic_aurora_tile, "Accessibility", accessPending)
            .build()

        nm.notify(QUICK_OVERLAY_NOTIF_ID, notification)
    }

    fun dismiss(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(QUICK_OVERLAY_NOTIF_ID)
    }
}

/**
 * Android Quick Settings Tile allowing the user to invoke AURORA's translucent overlay
 * over any foreground app with a single swipe and tap.
 */
class AuroraQuickSettingsTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = "AURORA"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = "Voice Overlay"
            }
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, AssistOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                201,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
