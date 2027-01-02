package com.example.assistant

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Settings.Secure
import android.service.notification.NotificationListenerService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.example.ui.theme.AuroraTheme

/**
 * User-controlled permission centre. Every action is initiated by a visible button;
 * AURORA never grants special access or enables a service silently.
 */
class AuroraPermissionCenterActivity : ComponentActivity() {
    private val cameraPermission = Manifest.permission.CAMERA
    private val notificationPermission = Manifest.permission.POST_NOTIFICATIONS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var refresh by remember { mutableStateOf(0) }
            var status by remember { mutableStateOf("Choose a capability to review its Android access.") }
            val cameraLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                status = if (granted) "Camera permission granted." else "Camera permission not granted."
                refresh++
            }
            val notificationLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                status = if (granted) "Notification permission granted." else "Notification permission not granted."
                refresh++
            }
            val cameraGranted = remember(refresh) {
                checkSelfPermission(cameraPermission) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            val notificationsGranted = remember(refresh) {
                Build.VERSION.SDK_INT < 33 ||
                    checkSelfPermission(notificationPermission) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            val listenerEnabled = remember(refresh) {
                NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
            }
            val overlayGranted = remember(refresh) {
                Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)
            }
            val accessibilityEnabled = remember(refresh) {
                isAURORAAccessibilityServiceEnabled(this)
            }

            AuroraTheme(themeMode = "dark") {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.fillMaxSize().padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("AURORA · Android permissions", style = MaterialTheme.typography.headlineSmall)
                        Text("Each capability is optional. Android controls the final approval.", style = MaterialTheme.typography.bodyMedium)
                        Text("Camera: " + if (cameraGranted) "Allowed" else "Not allowed")
                        Button(onClick = { cameraLauncher.launch(cameraPermission) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (cameraGranted) "Review camera permission" else "Allow camera for photo capture")
                        }
                        Text("Notifications: " + if (notificationsGranted) "Allowed" else "Not allowed")
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33) notificationLauncher.launch(notificationPermission)
                                else status = "Android 13 notification runtime permission is not required on this version."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Allow AURORA notifications") }
                        Text("Notification listener: " + if (listenerEnabled) "Enabled" else "Disabled")
                        OutlinedButton(
                            onClick = {
                                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                status = "Enable or disable AURORA in Android Notification access. Return here to refresh."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open notification access settings") }
                        Text("Cross-app overlay permission: " + if (overlayGranted) "Allowed" else "Not allowed")
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 23) {
                                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                                    status = "Review AURORA's display-over-other-apps access in Android Settings."
                                } else status = "This Android version does not require special overlay access."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Review display-over-other-apps access") }
                        Text("Android AccessibilityService: " + if (accessibilityEnabled) "Enabled" else "Not installed / disabled")
                        OutlinedButton(
                            onClick = {
                                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                status = "Android Accessibility settings opened. The current AURORA accessibility menu is not an AccessibilityService."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open Android accessibility settings") }
                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        OutlinedButton(onClick = { refresh++ }, modifier = Modifier.fillMaxWidth()) { Text("Refresh access status") }
                        OutlinedButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) { Text("Close") }
                    }
                }
            }
        }
    }
}

/** Returns false unless an actual declared AccessibilityService component is enabled. */
fun isAURORAAccessibilityServiceEnabled(context: Context): Boolean {
    val enabled = Secure.getString(context.contentResolver, Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
    val expected = ComponentName(context, AuroraDeviceAccessibilityService::class.java).flattenToString()
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}

/**
 * Deliberately not an AccessibilityService implementation. AURORA's existing in-app
 * accessibility menu provides display preferences and shortcuts only; no UI automation.
 */
