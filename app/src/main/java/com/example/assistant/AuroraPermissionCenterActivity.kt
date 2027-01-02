package com.example.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Settings.Secure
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.example.ui.theme.AuroraTheme

/**
 * User-controlled permission centre. Every request starts from a visible button.
 * Special Android access is never enabled by AURORA without the user's explicit action.
 */
class AuroraPermissionCenterActivity : ComponentActivity() {
    private val cameraPermission = Manifest.permission.CAMERA
    private val microphonePermission = Manifest.permission.RECORD_AUDIO
    private val locationPermission = Manifest.permission.ACCESS_COARSE_LOCATION
    private val notificationPermission = Manifest.permission.POST_NOTIFICATIONS

    private var permissionRefresh by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        // Settings-based grants do not return an ActivityResult. Refresh when the user returns.
        permissionRefresh++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val refresh = permissionRefresh
            var status by remember { mutableStateOf("Choose an optional capability to review its Android access.") }

            val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                status = if (granted) "Camera permission granted." else "Camera permission not granted."
                permissionRefresh++
            }
            val microphoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                status = if (granted) "Microphone permission granted." else "Microphone permission not granted."
                permissionRefresh++
            }
            val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                status = if (granted) "Approximate location permission granted." else "Location permission not granted."
                permissionRefresh++
            }
            val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                status = if (granted) "Notification permission granted." else "Notification permission not granted."
                permissionRefresh++
            }

            val cameraAvailable = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
            val cameraGranted = remember(refresh) {
                checkSelfPermission(cameraPermission) == PackageManager.PERMISSION_GRANTED
            }
            val microphoneGranted = remember(refresh) {
                checkSelfPermission(microphonePermission) == PackageManager.PERMISSION_GRANTED
            }
            val locationGranted = remember(refresh) {
                checkSelfPermission(locationPermission) == PackageManager.PERMISSION_GRANTED
            }
            val notificationsGranted = remember(refresh) {
                Build.VERSION.SDK_INT < 33 ||
                    checkSelfPermission(notificationPermission) == PackageManager.PERMISSION_GRANTED
            }
            val listenerEnabled = remember(refresh) {
                NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
            }

            AuroraTheme(themeMode = "dark") {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.fillMaxSize().padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("AURORA · Android permissions", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Every capability is optional. Android controls the final approval. AURORA asks only when you choose a feature.",
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Text("Camera: " + when {
                            !cameraAvailable -> "Not available on this device"
                            cameraGranted -> "Allowed"
                            else -> "Not allowed"
                        })
                        Button(
                            onClick = { cameraLauncher.launch(cameraPermission) },
                            enabled = cameraAvailable,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (cameraGranted) "Review camera permission" else "Allow camera for photo capture")
                        }

                        Text("Microphone: " + if (microphoneGranted) "Allowed" else "Not allowed")
                        Button(
                            onClick = { microphoneLauncher.launch(microphonePermission) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (microphoneGranted) "Review microphone permission" else "Allow microphone for voice") }

                        Text("Approximate location: " + if (locationGranted) "Allowed" else "Not allowed")
                        OutlinedButton(
                            onClick = { locationLauncher.launch(locationPermission) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (locationGranted) "Review location permission" else "Allow approximate location") }

                        Text("Notifications: " + if (notificationsGranted) "Allowed" else "Not allowed")
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    notificationLauncher.launch(notificationPermission)
                                } else {
                                    status = "Android " + Build.VERSION.SDK_INT + " does not require the Android 13 notification runtime prompt."
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (notificationsGranted) "Review notification permission" else "Allow AURORA notifications") }

                        Text("Notification listener: " + if (listenerEnabled) "Enabled" else "Disabled")
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                    status = "Choose AURORA in Android Notification access. Return here and the status will refresh."
                                }.onFailure {
                                    status = "Android Notification access settings could not be opened on this device."
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open notification access settings") }
                        Text(
                            "AURORA's notification listener currently observes connection lifecycle only. It does not read, save, or forward notification contents.",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Text("Assistant overlay: AURORA currently uses a translucent Android assistant Activity and Quick Settings entry. It does not request display-over-other-apps access.")
                        Text(
                            "Accessibility: the current AURORA accessibility menu contains in-app display controls and shortcuts. A separate Android AccessibilityService is not installed.",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        OutlinedButton(onClick = { permissionRefresh++ }, modifier = Modifier.fillMaxWidth()) {
                            Text("Refresh access status")
                        }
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
    val expected = android.content.ComponentName(
        context.packageName,
        "com.example.assistant.AuroraDeviceAccessibilityService"
    ).flattenToString()
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}
