package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.assistant.requestPinAuroraQuickTile
import com.example.data.preferences.UserSettings
import com.example.domain.model.DeviceTelemetryState
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle

/**
 * Dedicated AURORA Accessibility & Quick-Control Menu.
 * Provides "Hey AURORA" wake-word toggle, large-target screen/system shortcuts,
 * display & voice accessibility toggles, Quick Settings Tile pinning, and Default Assistant setup.
 */
@Composable
fun AuroraAccessibilityMenu(
    settings: UserSettings,
    telemetry: DeviceTelemetryState,
    onExecuteCommand: (String, String) -> Unit,
    onToggleLargeText: (Boolean) -> Unit,
    onToggleHighContrast: (Boolean) -> Unit,
    onToggleAutoRead: (Boolean) -> Unit,
    onToggleWakeHaptics: (Boolean) -> Unit,
    onToggleQuickOverlayNotif: (Boolean) -> Unit,
    onOpenAssistantSettings: () -> Unit,
    onOpenSystemAccessibilitySettings: () -> Unit,
    onTriggerVoiceWake: () -> Unit,
    isWakeWordListening: Boolean = false,
    onToggleWakeWord: ((Boolean, Boolean) -> Unit)? = null,
    onReadScreenAloud: (() -> Unit)? = null,
    onTranslateScreen: (() -> Unit)? = null,
    onAnalyzeScreen: (() -> Unit)? = null,
    onOpenFullStudio: (() -> Unit)? = null,
    onCloseMenu: (() -> Unit)? = null,
    darkGlassStyle: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalAuroraColors.current
    var tileFeedback by remember { mutableStateOf("") }

    val cardColor = if (darkGlassStyle) Color(0xF20D1220) else ext.surfaceContainer
    val borderColor = if (darkGlassStyle) Color(0x5594A3B8) else MaterialTheme.colorScheme.outlineVariant
    val primaryText = if (darkGlassStyle) Color(0xFFF8FAFC) else MaterialTheme.colorScheme.onSurface
    val secondaryText = if (darkGlassStyle) Color(0xFFCBD5E1) else MaterialTheme.colorScheme.onSurfaceVariant

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleQuickOverlayNotif(true)
    }

    val wakeAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleWakeWord?.invoke(granted, granted)
    }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = cardColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("aurora_accessibility_menu")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = AuroraColors.OrbCyan, modifier = Modifier.size(22.dp))
                    Column {
                        Text(
                            text = "Android Accessibility & Shortcuts",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryText
                        )
                        Text(
                            text = "Battery ${telemetry.batteryPercent}% · ${telemetry.networkLabel} · Vol ${telemetry.mediaVolumePercent}%",
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = AuroraColors.OrbEmerald
                        )
                    }
                }
                if (onCloseMenu != null) {
                    IconButton(
                        onClick = onCloseMenu,
                        modifier = Modifier.testTag("close_accessibility_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Accessibility Menu",
                            tint = secondaryText
                        )
                    }
                }
            }

            // "Hey AURORA" Wake-Word Card
            if (onToggleWakeWord != null) {
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (settings.wakeWordEnabled) {
                        AuroraColors.OrbCobalt.copy(alpha = 0.28f)
                    } else if (darkGlassStyle) {
                        Color(0xFF1A2236)
                    } else {
                        ext.surfaceHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (settings.wakeWordEnabled) AuroraColors.OrbCyan.copy(alpha = 0.7f) else borderColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = if (settings.wakeWordEnabled) AuroraColors.OrbCyan else secondaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "\"Hey AURORA\" Wake-Word",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = primaryText
                                    )
                                    Text(
                                        text = "Hands-free hands-on-screen voice trigger",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = secondaryText
                                    )
                                }
                            }
                            Switch(
                                checked = settings.wakeWordEnabled,
                                onCheckedChange = { wantEnable ->
                                    if (wantEnable && !hasMic) {
                                        wakeAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        onToggleWakeWord(wantEnable, hasMic)
                                    }
                                },
                                modifier = Modifier.testTag("wake_word_toggle_switch")
                            )
                        }

                        if (settings.wakeWordEnabled) {
                            Surface(
                                shape = CircleShape,
                                color = AuroraColors.OrbEmerald.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(AuroraColors.OrbEmerald)
                                    )
                                    Text(
                                        text = if (isWakeWordListening) {
                                            "Wake Word: ON — Listening for 'Hey AURORA'"
                                        } else {
                                            "Wake Word: ON — Active in AURORA Overlay"
                                        },
                                        style = MonoTextStyle.copy(fontSize = 10.sp),
                                        color = AuroraColors.OrbEmerald
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Extra-Large Voice Wake CTA (56dp+)
            Button(
                onClick = onTriggerVoiceWake,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AuroraColors.DarkPrimaryContainer, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("accessibility_voice_wake_button")
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Speak Command to AURORA", style = MaterialTheme.typography.titleMedium)
            }

            // 1. One-Tap System & Screen Shortcuts Grid (Large 54dp+ tactile tiles)
            Text("One-Tap System & Screen Shortcuts", style = MaterialTheme.typography.labelLarge, color = secondaryText)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleControlTile(
                        label = "Read Aloud",
                        icon = Icons.Default.RecordVoiceOver,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f).testTag("access_read_screen_btn")
                    ) {
                        if (onReadScreenAloud != null) onReadScreenAloud() else onTriggerVoiceWake()
                    }

                    AccessibleControlTile(
                        label = "Translate",
                        icon = Icons.Default.Translate,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f).testTag("access_translate_btn")
                    ) {
                        if (onTranslateScreen != null) onTranslateScreen() else onTriggerVoiceWake()
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleControlTile(
                        label = if (telemetry.flashlightOn) "Torch: ON" else "Toggle Torch",
                        icon = Icons.Default.FlashlightOn,
                        highlighted = telemetry.flashlightOn,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f).testTag("access_torch_btn")
                    ) { onExecuteCommand("flashlight_toggle", "") }

                    AccessibleControlTile(
                        label = "Start Live View",
                        icon = Icons.Default.Screenshot,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f).testTag("access_analyze_btn")
                    ) {
                        if (onAnalyzeScreen != null) onAnalyzeScreen() else onExecuteCommand("open_display", "")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleControlTile(
                        label = "Volume -",
                        icon = Icons.AutoMirrored.Filled.VolumeOff,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f)
                    ) { onExecuteCommand("volume_down", "") }

                    AccessibleControlTile(
                        label = "Volume +",
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f)
                    ) { onExecuteCommand("volume_up", "") }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleControlTile(
                        label = "Quick Settings",
                        icon = Icons.Default.Settings,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f).testTag("access_wifi_btn")
                    ) { onExecuteCommand("open_wifi", "") }

                    AccessibleControlTile(
                        label = "Full Studio ↗",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f).testTag("access_studio_btn")
                    ) {
                        if (onOpenFullStudio != null) onOpenFullStudio() else onOpenAssistantSettings()
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleControlTile(
                        label = "5m Timer",
                        icon = Icons.Default.Timer,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f)
                    ) { onExecuteCommand("set_timer", "300") }

                    AccessibleControlTile(
                        label = "Camera",
                        icon = Icons.Default.CameraAlt,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f)
                    ) { onExecuteCommand("open_camera", "") }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleControlTile(
                        label = "Bluetooth",
                        icon = Icons.Default.Bluetooth,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f)
                    ) { onExecuteCommand("open_bluetooth", "") }

                    AccessibleControlTile(
                        label = "Battery",
                        icon = Icons.Default.BatteryStd,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f)
                    ) { onExecuteCommand("open_battery", "") }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleControlTile(
                        label = "Incoming Call Demo",
                        icon = Icons.Default.Call,
                        highlighted = true,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f).testTag("simulate_call_btn")
                    ) { onExecuteCommand("simulate_incoming_call", "0|Project Milestones Sync") }

                    AccessibleControlTile(
                        label = "Call in 10s ⏱",
                        icon = Icons.Default.AddAlert,
                        highlighted = false,
                        primaryText = primaryText,
                        borderColor = borderColor,
                        modifier = Modifier.weight(1f)
                    ) { onExecuteCommand("simulate_incoming_call", "10|Standup Meeting Follow-up") }
                }
            }

            HorizontalDivider(color = borderColor.copy(alpha = 0.5f))

            // 2. Display & Voice Accessibility Options
            Text("Display & Voice Accessibility", style = MaterialTheme.typography.labelLarge, color = secondaryText)
            AccessibilityToggleRow("Large Text & Controls", "Scales fonts and button density", settings.largeTextEnabled, primaryText, secondaryText, onToggleLargeText)
            AccessibilityToggleRow("High Contrast Surfaces", "Boosts text and border clarity", settings.highContrastEnabled, primaryText, secondaryText, onToggleHighContrast)
            AccessibilityToggleRow("Spoken Voice Feedback (TTS)", "Reads actions and cards aloud", settings.autoReadResponses, primaryText, secondaryText, onToggleAutoRead)
            AccessibilityToggleRow("Haptic Command Confirmation", "Vibrates on wake & phone actions", settings.wakeHapticsEnabled, primaryText, secondaryText, onToggleWakeHaptics)

            HorizontalDivider(color = borderColor.copy(alpha = 0.5f))

            // 3. Invoke Over Any App
            Text("Invoke Over Any App", style = MaterialTheme.typography.labelLarge, color = secondaryText)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { requestPinAuroraQuickTile(context) { tileFeedback = it } },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraColors.OrbCobalt, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("pin_quick_tile_button")
                ) {
                    Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pin Quick Tile", style = MaterialTheme.typography.labelSmall)
                }

                OutlinedButton(
                    onClick = onOpenAssistantSettings,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                ) {
                    Icon(Icons.Default.AddAlert, contentDescription = null, tint = AuroraColors.OrbCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Default Assistant", style = MaterialTheme.typography.labelSmall, color = primaryText)
                }
            }

            if (tileFeedback.isNotBlank()) {
                Text(tileFeedback, style = MaterialTheme.typography.labelSmall, color = AuroraColors.OrbEmerald)
            }

            AccessibilityToggleRow(
                title = "Quick-Overlay Shade Shortcut",
                subtitle = "Keep a persistent shade shortcut to invoke AURORA over any app",
                checked = settings.quickOverlayNotificationEnabled,
                primaryText = primaryText,
                secondaryText = secondaryText,
                onCheckedChange = { wantEnable ->
                    if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onToggleQuickOverlayNotif(wantEnable)
                    }
                }
            )

            OutlinedButton(
                onClick = onOpenSystemAccessibilitySettings,
                shape = CircleShape,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("open_system_accessibility_button")
            ) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = AuroraColors.OrbCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Android System Accessibility (TalkBack & Switch Access)", style = MaterialTheme.typography.labelSmall, color = primaryText)
            }
        }
    }
}

@Composable
private fun AccessibleControlTile(
    label: String,
    icon: ImageVector,
    highlighted: Boolean,
    primaryText: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) AuroraColors.OrbCyan.copy(alpha = 0.26f) else Color(0xFF1A2236),
        border = BorderStroke(1.dp, if (highlighted) AuroraColors.OrbCyan else borderColor),
        modifier = modifier.heightIn(min = 54.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = label, tint = if (highlighted) AuroraColors.OrbCyan else primaryText, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AccessibilityToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = primaryText)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = secondaryText)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

