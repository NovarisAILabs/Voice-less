package com.example.assistant

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import com.example.domain.model.DeviceTelemetryState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "DeviceActionController"

/**
 * Executes native Android device actions using Creator-Program-compliant system APIs & Intents,
 * and exposes live real-time DeviceTelemetryState (battery, network, torch, volume, storage).
 */
class DeviceActionController(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    @Volatile
    private var torchEnabledState: Boolean = false

    @Volatile
    private var released: Boolean = false

    private val _telemetry = MutableStateFlow(readTelemetrySnapshot())
    val telemetry: StateFlow<DeviceTelemetryState> = _telemetry.asStateFlow()

    private val knownPackages = mapOf(
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "spotify" to "com.spotify.music",
        "whatsapp" to "com.whatsapp",
        "calculator" to "com.google.android.calculator",
        "clock" to "com.google.android.deskclock",
        "calendar" to "com.google.android.calendar",
        "contacts" to "com.google.android.contacts",
        "messages" to "com.google.android.apps.messaging",
        "photos" to "com.google.android.apps.photos",
        "play store" to "com.android.vending",
        "settings" to "__SETTINGS__"
    )

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchEnabledState = enabled
            refreshTelemetry()
        }
    }

    init {
        runCatching {
            cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        }.onFailure { Log.w(TAG, "Torch telemetry callback unavailable", it) }
    }

    fun refreshTelemetry(): DeviceTelemetryState {
        val snapshot = readTelemetrySnapshot()
        _telemetry.value = snapshot
        return snapshot
    }

    private fun readTelemetrySnapshot(): DeviceTelemetryState {
        val batteryIntent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val batteryPct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val (isOnline, netLabel) = readNetworkStatus()
        val mediaPct = readMediaVolumePercent()
        val ringerLabel = when (audioManager?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Ring"
        }
        val freeGb = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val bytes = stat.availableBlocksLong * stat.blockSizeLong
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            String.format(Locale.US, "%.1f GB", gb)
        }.getOrDefault("--")

        return DeviceTelemetryState(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            networkLabel = netLabel,
            isOnline = isOnline,
            flashlightOn = torchEnabledState,
            mediaVolumePercent = mediaPct,
            ringerModeLabel = ringerLabel,
            freeStorageGb = freeGb,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    private fun readNetworkStatus(): Pair<Boolean, String> {
        val cm = connectivityManager ?: return true to "Online"
        return runCatching {
            val network = cm.activeNetwork ?: return false to "Offline"
            val caps = cm.getNetworkCapabilities(network) ?: return false to "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> true to "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> true to "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> true to "Ethernet"
                else -> true to "Connected"
            }
        }.getOrDefault(false to "Unknown")
    }

    private fun readMediaVolumePercent(): Int {
        val am = audioManager ?: return 50
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return ((current * 100f) / max).toInt().coerceIn(0, 100)
    }

    fun execute(request: PhoneActionRequest): PhoneActionOutcome {
        val outcome = when (request.type) {
            PhoneActionType.NONE -> PhoneActionOutcome(false, "", "")
            PhoneActionType.FLASHLIGHT_ON -> setTorch(true)
            PhoneActionType.FLASHLIGHT_OFF -> setTorch(false)
            PhoneActionType.FLASHLIGHT_TOGGLE -> setTorch(!torchEnabledState)
            PhoneActionType.VOLUME_UP -> adjustMediaVolume(AudioManager.ADJUST_RAISE, "Increased media volume")
            PhoneActionType.VOLUME_DOWN -> adjustMediaVolume(AudioManager.ADJUST_LOWER, "Lowered media volume")
            PhoneActionType.VOLUME_MUTE -> adjustMediaVolume(AudioManager.ADJUST_MUTE, "Muted media audio")
            PhoneActionType.VOLUME_UNMUTE -> adjustMediaVolume(AudioManager.ADJUST_UNMUTE, "Unmuted media audio")
            PhoneActionType.VOLUME_SET_PERCENT -> setMediaVolumePercent(request.intParam)
            PhoneActionType.MEDIA_PLAY_PAUSE -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Toggled media playback")
            PhoneActionType.MEDIA_NEXT -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Skipped to next track")
            PhoneActionType.MEDIA_PREVIOUS -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Returned to previous track")
            PhoneActionType.OPEN_WIFI_PANEL -> openSettingsPanel(
                panelAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS,
                fallbackAction = Settings.ACTION_WIFI_SETTINGS,
                title = "Wi-Fi Panel"
            )
            PhoneActionType.OPEN_INTERNET_PANEL -> openSettingsPanel(
                panelAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS,
                fallbackAction = Settings.ACTION_WIFI_SETTINGS,
                title = "Internet Panel"
            )
            PhoneActionType.OPEN_VOLUME_PANEL -> openSettingsPanel(
                panelAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_VOLUME else Settings.ACTION_SOUND_SETTINGS,
                fallbackAction = Settings.ACTION_SOUND_SETTINGS,
                title = "Volume Panel"
            )
            PhoneActionType.OPEN_BLUETOOTH_SETTINGS -> launchSimpleSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings")
            PhoneActionType.OPEN_DISPLAY_SETTINGS -> launchSimpleSettings(Settings.ACTION_DISPLAY_SETTINGS, "Display Settings")
            PhoneActionType.OPEN_LOCATION_SETTINGS -> launchSimpleSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location Settings")
            PhoneActionType.OPEN_SOUND_SETTINGS -> launchSimpleSettings(Settings.ACTION_SOUND_SETTINGS, "Sound Settings")
            PhoneActionType.OPEN_BATTERY_SETTINGS -> launchSimpleSettings(Intent.ACTION_POWER_USAGE_SUMMARY, "Battery Settings", Settings.ACTION_SETTINGS)
            PhoneActionType.OPEN_ACCESSIBILITY_SETTINGS -> launchSimpleSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS, "Android Accessibility Settings")
            PhoneActionType.OPEN_ASSISTANT_SETTINGS -> launchSimpleSettings(Settings.ACTION_VOICE_INPUT_SETTINGS, "Default Assistant Settings")
            PhoneActionType.OPEN_CAMERA -> openCamera()
            PhoneActionType.SET_TIMER -> startSystemTimer(request.intParam.coerceAtLeast(10), request.stringParam.ifBlank { "AURORA Timer" })
            PhoneActionType.SET_ALARM -> startSystemAlarm(request.intParam, request.secondIntParam, request.stringParam.ifBlank { "AURORA Alarm" })
            PhoneActionType.DIAL_NUMBER -> openDialer(request.stringParam)
            PhoneActionType.COMPOSE_SMS -> composeSms(request.stringParam)
            PhoneActionType.CREATE_CALENDAR_EVENT -> createCalendarEvent(request.stringParam)
            PhoneActionType.LAUNCH_APP -> launchAppByName(request.stringParam)
            PhoneActionType.OPEN_URL -> openWebUrl(request.stringParam)
            PhoneActionType.SHOW_DEVICE_STATUS -> {
                val snap = refreshTelemetry()
                PhoneActionOutcome(
                    executed = true,
                    summary = "Battery ${snap.batteryPercent}% · ${snap.networkLabel}",
                    spokenMessage = "Battery is at ${snap.batteryPercent} percent, connected via ${snap.networkLabel}, media volume is ${snap.mediaVolumePercent} percent, and flashlight is ${if (snap.flashlightOn) "on" else "off"}."
                )
            }
            PhoneActionType.SHOW_ACCESSIBILITY_MENU -> {
                PhoneActionOutcome(
                    executed = true,
                    summary = "Opened AURORA Accessibility Menu",
                    spokenMessage = "Opening AURORA Accessibility and Quick Controls menu."
                )
            }
            PhoneActionType.TRIGGER_CALL_REMINDER -> {
                val delay = request.intParam
                val topic = request.stringParam.ifBlank { "Reminder" }
                val timeLabel = when {
                    delay <= 0 -> "now"
                    delay < 60 -> "in ${delay}s"
                    else -> "in ${delay / 60} min"
                }
                PhoneActionOutcome(
                    executed = true,
                    summary = "Scheduled Call Reminder: $topic ($timeLabel)",
                    spokenMessage = if (delay > 0) "I'll call you $timeLabel to remind you about $topic." else "Calling you now with your reminder."
                )
            }
        }
        refreshTelemetry()
        return outcome
    }

    private fun setTorch(enable: Boolean): PhoneActionOutcome {
        val cm = cameraManager ?: return PhoneActionOutcome(false, "Camera service unavailable", "Camera hardware is unavailable on this device.")
        return runCatching {
            val flashCamId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (flashCamId == null) {
                PhoneActionOutcome(false, "No flash hardware", "This device does not expose a camera flash.")
            } else {
                cm.setTorchMode(flashCamId, enable)
                torchEnabledState = enable
                val label = if (enable) "Flashlight ON" else "Flashlight OFF"
                PhoneActionOutcome(true, label, if (enable) "Flashlight turned on." else "Flashlight turned off.")
            }
        }.getOrElse { err ->
            Log.w(TAG, "Torch control failed", err)
            PhoneActionOutcome(false, "Torch unavailable", "Unable to toggle flashlight on this device.")
        }
    }

    private fun adjustMediaVolume(direction: Int, actionTitle: String): PhoneActionOutcome {
        val am = audioManager ?: return PhoneActionOutcome(false, "Audio unavailable", "Audio control unavailable.")
        return runCatching {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            val pct = readMediaVolumePercent()
            PhoneActionOutcome(true, "$actionTitle ($pct%)", "$actionTitle. Media volume is now $pct percent.")
        }.getOrElse {
            PhoneActionOutcome(false, "Volume control restricted", "Unable to adjust system volume.")
        }
    }

    private fun setMediaVolumePercent(percent: Int): PhoneActionOutcome {
        val am = audioManager ?: return PhoneActionOutcome(false, "Audio unavailable", "Audio control unavailable.")
        return runCatching {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt()
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            val actual = readMediaVolumePercent()
            PhoneActionOutcome(true, "Volume set to $actual%", "Media volume set to $actual percent.")
        }.getOrElse {
            PhoneActionOutcome(false, "Volume control failed", "Unable to set media volume.")
        }
    }

    private fun sendMediaKey(keyCode: Int, title: String): PhoneActionOutcome {
        val am = audioManager ?: return PhoneActionOutcome(false, "Audio unavailable", "Media controls unavailable.")
        return runCatching {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            PhoneActionOutcome(true, title, "$title.")
        }.getOrElse {
            PhoneActionOutcome(false, "Media dispatch failed", "Could not send media control signal.")
        }
    }

    private fun openSettingsPanel(panelAction: String, fallbackAction: String, title: String): PhoneActionOutcome {
        val primary = Intent(panelAction).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val launched = runCatching { appContext.startActivity(primary) }.isSuccess
        if (launched) {
            return PhoneActionOutcome(true, "Opened $title", "Opening $title.")
        }
        return launchSimpleSettings(fallbackAction, title)
    }

    private fun launchSimpleSettings(action: String, title: String, secondaryFallback: String = Settings.ACTION_SETTINGS): PhoneActionOutcome {
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return if (runCatching { appContext.startActivity(intent) }.isSuccess) {
            PhoneActionOutcome(true, "Opened $title", "Opening $title.")
        } else {
            val fallback = Intent(secondaryFallback).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            runCatching { appContext.startActivity(fallback) }
            PhoneActionOutcome(true, "Opened Settings", "Opening Android Settings.")
        }
    }

    private fun openCamera(): PhoneActionOutcome {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { appContext.startActivity(intent) }.isSuccess) {
            PhoneActionOutcome(true, "Launched Camera", "Opening your camera.")
        } else {
            PhoneActionOutcome(false, "No camera app", "No camera app was found on this device.")
        }
    }

    private fun startSystemTimer(seconds: Int, message: String): PhoneActionOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedSystem = runCatching { appContext.startActivity(intent) }.isSuccess
        val mins = seconds / 60
        val remSecs = seconds % 60
        val human = if (mins > 0 && remSecs == 0) "$mins minute" else if (mins > 0) "$mins min $remSecs sec" else "$seconds second"
        return if (launchedSystem) {
            PhoneActionOutcome(true, "Started $human timer", "Started your $human timer.", timerSecondsStarted = seconds)
        } else {
            PhoneActionOutcome(true, "AURORA Timer: $human", "Started a live $human countdown inside AURORA.", timerSecondsStarted = seconds)
        }
    }

    private fun startSystemAlarm(hour: Int, minute: Int, message: String): PhoneActionOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val timeText = String.format(Locale.US, "%02d:%02d", hour, minute)
        return if (runCatching { appContext.startActivity(intent) }.isSuccess) {
            PhoneActionOutcome(true, "Alarm set for $timeText", "Opening Clock to confirm your $timeText alarm.")
        } else {
            PhoneActionOutcome(false, "Clock app unavailable", "No Clock app found to set alarm for $timeText.")
        }
    }

    private fun openDialer(target: String): PhoneActionOutcome {
        val digits = target.filter { it.isDigit() || it == '+' }
        val uri = if (digits.isNotEmpty()) Uri.parse("tel:$digits") else Uri.parse("tel:")
        val intent = Intent(Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { appContext.startActivity(intent) }.isSuccess) {
            PhoneActionOutcome(true, "Dialer ready: $target", "Opening phone dialer for $target.")
        } else {
            PhoneActionOutcome(false, "Dialer unavailable", "No phone dialer available on this device.")
        }
    }

    private fun composeSms(packed: String): PhoneActionOutcome {
        val parts = packed.split("|", limit = 2)
        val recipient = parts.getOrNull(0).orEmpty().trim()
        val body = parts.getOrNull(1).orEmpty().trim()
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(recipient)}")).apply {
            if (body.isNotEmpty()) putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { appContext.startActivity(intent) }.isSuccess) {
            PhoneActionOutcome(true, "Composing message to $recipient", "Opening Messages to send your text to $recipient.")
        } else {
            PhoneActionOutcome(false, "Messages app unavailable", "No SMS app available on this device.")
        }
    }

    private fun createCalendarEvent(title: String): PhoneActionOutcome {
        val clean = title.ifBlank { "AURORA Event" }
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, clean)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { appContext.startActivity(intent) }.isSuccess) {
            PhoneActionOutcome(true, "Calendar: $clean", "Opening Calendar to create $clean.")
        } else {
            PhoneActionOutcome(false, "Calendar unavailable", "No calendar app found on this device.")
        }
    }

    @Suppress("DEPRECATION")
    private fun launchAppByName(appName: String): PhoneActionOutcome {
        val key = appName.trim().lowercase(Locale.US)
        if (key.isBlank()) {
            return PhoneActionOutcome(false, "App name missing", "Tell me which app you want to open.")
        }
        val known = knownPackages.entries.firstOrNull { (name, _) -> key == name || key.contains(name) }?.value
        if (known == "__SETTINGS__") {
            return launchSimpleSettings(Settings.ACTION_SETTINGS, "Settings")
        }

        // Discover launchable apps dynamically instead of maintaining a short allowlist.
        // Android's launcher-intent visibility is declared in <queries>; no broad package
        // enumeration permission is requested.
        val discoveredPackage = runCatching {
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            appContext.packageManager.queryIntentActivities(launcherIntent, 0)
                .distinctBy { it.activityInfo?.packageName.orEmpty() }
                .mapNotNull { info ->
                    val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                    val label = runCatching {
                        info.loadLabel(appContext.packageManager).toString()
                    }.getOrDefault(packageName)
                    Triple(packageName, label, info)
                }
                .firstOrNull { (_, label, _) ->
                    label.equals(appName.trim(), ignoreCase = true) ||
                        label.lowercase(Locale.US).contains(key)
                }?.first
        }.getOrNull()

        val packageName = known ?: discoveredPackage
        if (packageName != null) {
            val launch = appContext.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null && runCatching { appContext.startActivity(launch) }.isSuccess) {
                return PhoneActionOutcome(true, "Opened $appName", "Opening $appName.")
            }
        }
        return PhoneActionOutcome(false, "$appName not installed", "$appName is not installed or unavailable on this device.")
    }

    private fun openWebUrl(url: String): PhoneActionOutcome {
        val clean = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { appContext.startActivity(intent) }.isSuccess) {
            PhoneActionOutcome(true, "Opened link", "Opening the requested link.")
        } else {
            PhoneActionOutcome(false, "Browser unavailable", "No browser found to open this link.")
        }
    }

    fun release() {
        if (released) return
        released = true
        runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
            .onFailure { Log.w(TAG, "Could not unregister torch callback", it) }
    }
}
