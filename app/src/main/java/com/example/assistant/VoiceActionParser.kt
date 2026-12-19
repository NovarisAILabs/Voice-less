package com.example.assistant

import java.util.Calendar
import java.util.Locale

enum class PhoneActionType {
    NONE,
    FLASHLIGHT_ON,
    FLASHLIGHT_OFF,
    FLASHLIGHT_TOGGLE,
    VOLUME_UP,
    VOLUME_DOWN,
    VOLUME_MUTE,
    VOLUME_UNMUTE,
    VOLUME_SET_PERCENT,
    MEDIA_PLAY_PAUSE,
    MEDIA_NEXT,
    MEDIA_PREVIOUS,
    OPEN_WIFI_PANEL,
    OPEN_INTERNET_PANEL,
    OPEN_VOLUME_PANEL,
    OPEN_BLUETOOTH_SETTINGS,
    OPEN_DISPLAY_SETTINGS,
    OPEN_LOCATION_SETTINGS,
    OPEN_SOUND_SETTINGS,
    OPEN_BATTERY_SETTINGS,
    OPEN_ACCESSIBILITY_SETTINGS,
    OPEN_ASSISTANT_SETTINGS,
    OPEN_CAMERA,
    SET_TIMER,
    SET_ALARM,
    PLACE_CALL,
    DIAL_NUMBER,
    COMPOSE_SMS,
    CREATE_CALENDAR_EVENT,
    LAUNCH_APP,
    OPEN_URL,
    SHOW_DEVICE_STATUS,
    SHOW_ACCESSIBILITY_MENU,
    TRIGGER_CALL_REMINDER
}

data class PhoneActionRequest(
    val type: PhoneActionType,
    val stringParam: String = "",
    val intParam: Int = 0,
    val secondIntParam: Int = 0,
    val label: String = ""
)

data class PhoneActionOutcome(
    val executed: Boolean,
    val summary: String,
    val spokenMessage: String,
    val timerSecondsStarted: Int? = null
)

/**
 * Deterministic, pure-Kotlin natural language + command-code parser for voice phone controls.
 * Works instantly on partial/final voice transcripts and structured Gemini action tokens.
 */
object VoiceActionParser {

    fun parseNaturalLanguage(transcript: String, nowMillis: Long = System.currentTimeMillis()): PhoneActionRequest? {
        val raw = transcript.trim()
        if (raw.isEmpty()) return null
        val lower = raw.lowercase(Locale.US)

        // Accessibility Menu
        if (lower.contains("accessibility menu") || lower.contains("aurora accessibility") ||
            lower.contains("accessibility controls") || lower.contains("large controls")
        ) {
            return PhoneActionRequest(PhoneActionType.SHOW_ACCESSIBILITY_MENU, label = "Open Accessibility Menu")
        }
        if (lower.contains("accessibility settings") || lower.contains("talkback settings")) {
            return PhoneActionRequest(PhoneActionType.OPEN_ACCESSIBILITY_SETTINGS, label = "Android Accessibility Settings")
        }
        if (lower.contains("default assistant") || lower.contains("assistant settings")) {
            return PhoneActionRequest(PhoneActionType.OPEN_ASSISTANT_SETTINGS, label = "Default Assistant Settings")
        }

        // Flashlight / Torch
        if (lower.contains("flashlight") || lower.contains("torch")) {
            return when {
                lower.contains("off") || lower.contains("disable") || lower.contains("stop") ->
                    PhoneActionRequest(PhoneActionType.FLASHLIGHT_OFF, label = "Flashlight Off")
                lower.contains("on") || lower.contains("enable") || lower.contains("turn on") ->
                    PhoneActionRequest(PhoneActionType.FLASHLIGHT_ON, label = "Flashlight On")
                else ->
                    PhoneActionRequest(PhoneActionType.FLASHLIGHT_TOGGLE, label = "Toggle Flashlight")
            }
        }

        // Volume & Sound
        val pctMatch = Regex("""(?:volume|sound)\s+(?:to\s+)?(\d{1,3})\s*%?""").find(lower)
        if (pctMatch != null) {
            val pct = pctMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: 50
            return PhoneActionRequest(PhoneActionType.VOLUME_SET_PERCENT, intParam = pct, label = "Set Volume $pct%")
        }
        if (lower.contains("unmute")) {
            return PhoneActionRequest(PhoneActionType.VOLUME_UNMUTE, label = "Unmute Media")
        }
        if (lower == "mute" || lower.contains("mute volume") || lower.contains("mute phone") || lower.contains("mute sound") || lower.contains("silence media")) {
            return PhoneActionRequest(PhoneActionType.VOLUME_MUTE, label = "Mute Media")
        }
        if (lower.contains("volume up") || lower.contains("turn up volume") || lower.contains("increase volume") || lower.contains("louder")) {
            return PhoneActionRequest(PhoneActionType.VOLUME_UP, label = "Volume Up")
        }
        if (lower.contains("volume down") || lower.contains("turn down volume") || lower.contains("lower volume") || lower.contains("decrease volume") || lower.contains("quieter")) {
            return PhoneActionRequest(PhoneActionType.VOLUME_DOWN, label = "Volume Down")
        }
        if (lower.contains("volume panel") || lower.contains("sound settings")) {
            return PhoneActionRequest(PhoneActionType.OPEN_VOLUME_PANEL, label = "Volume Panel")
        }

        // Media Playback
        if (lower.contains("next song") || lower.contains("next track") || lower.contains("skip song") || lower.contains("skip track")) {
            return PhoneActionRequest(PhoneActionType.MEDIA_NEXT, label = "Next Track")
        }
        if (lower.contains("previous song") || lower.contains("previous track") || lower.contains("last song")) {
            return PhoneActionRequest(PhoneActionType.MEDIA_PREVIOUS, label = "Previous Track")
        }
        if (lower.contains("pause music") || lower.contains("play music") || lower.contains("play pause") || lower.contains("pause media") || lower.contains("resume music")) {
            return PhoneActionRequest(PhoneActionType.MEDIA_PLAY_PAUSE, label = "Play / Pause Media")
        }

        // Timers & Alarms
        val timerMatch = Regex("""(?:timer|countdown)\s+(?:for\s+)?(\d+)\s*(seconds?|secs?|s|minutes?|mins?|m|hours?|hrs?|h)""").find(lower)
        if (timerMatch != null) {
            val amount = timerMatch.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 5
            val unit = timerMatch.groupValues[2]
            val seconds = when {
                unit.startsWith("h") -> amount * 3600
                unit.startsWith("s") -> amount
                else -> amount * 60
            }
            return PhoneActionRequest(
                type = PhoneActionType.SET_TIMER,
                intParam = seconds,
                stringParam = "AURORA Timer",
                label = "Timer ${amount}${unit.first()}"
            )
        }

        val alarmMatch = Regex("""alarm\s+(?:for\s+|at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""").find(lower)
        if (alarmMatch != null) {
            var hour = alarmMatch.groupValues[1].toIntOrNull() ?: 7
            val minute = alarmMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
            val ampm = alarmMatch.groupValues[3]
            if (ampm == "pm" && hour in 1..11) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            hour = hour.coerceIn(0, 23)
            return PhoneActionRequest(
                type = PhoneActionType.SET_ALARM,
                intParam = hour,
                secondIntParam = minute,
                stringParam = "AURORA Alarm",
                label = String.format(Locale.US, "Alarm %02d:%02d", hour, minute)
            )
        }

        // System Settings Panels
        if (lower.contains("wi-fi") || lower.contains("wifi")) {
            return PhoneActionRequest(PhoneActionType.OPEN_WIFI_PANEL, label = "Wi-Fi Panel")
        }
        if (lower.contains("internet settings") || lower.contains("mobile data")) {
            return PhoneActionRequest(PhoneActionType.OPEN_INTERNET_PANEL, label = "Internet Panel")
        }
        if (lower.contains("bluetooth")) {
            return PhoneActionRequest(PhoneActionType.OPEN_BLUETOOTH_SETTINGS, label = "Bluetooth Settings")
        }
        if (lower.contains("brightness") || lower.contains("display settings") || lower.contains("screen settings")) {
            return PhoneActionRequest(PhoneActionType.OPEN_DISPLAY_SETTINGS, label = "Display Settings")
        }
        if (lower.contains("location settings") || lower.contains("gps settings")) {
            return PhoneActionRequest(PhoneActionType.OPEN_LOCATION_SETTINGS, label = "Location Settings")
        }
        if (lower.contains("battery saver") || lower.contains("battery settings")) {
            return PhoneActionRequest(PhoneActionType.OPEN_BATTERY_SETTINGS, label = "Battery Settings")
        }

        // Device Telemetry Check (only when explicitly asking status without other query)
        if (lower.contains("battery level") || lower.contains("my battery") || lower.contains("phone status") || lower.contains("device controls")) {
            return PhoneActionRequest(PhoneActionType.SHOW_DEVICE_STATUS, label = "Live Device Status")
        }

        // Incoming & Scheduled Call Reminders (flexible natural phrasing, relative delays, & clock times)
        if ((lower.contains("simulate") && lower.contains("call")) || lower.contains("test call") || lower.contains("incoming call demo") || lower == "call demo") {
            return PhoneActionRequest(
                type = PhoneActionType.TRIGGER_CALL_REMINDER,
                intParam = 0,
                stringParam = "Project Status & Milestone Sync",
                label = "Simulate Incoming Call"
            )
        }

        parseFlexibleCallReminder(raw, lower, nowMillis)?.let { return it }

        // Camera
        if (lower.contains("open camera") || lower.contains("take a photo") || lower.contains("take a picture") || lower.contains("launch camera")) {
            return PhoneActionRequest(PhoneActionType.OPEN_CAMERA, label = "Open Camera")
        }

        // A phone number opens the system dialer; a named contact uses the app's
        // confirmation flow before any call can be placed.
        val callMatch = Regex("""^(?:call|phone)\s+(.+)$""", RegexOption.IGNORE_CASE).find(raw.trim())
        if (callMatch != null) {
            val target = callMatch.groupValues[1].trim()
            if (target.isNotEmpty()) {
                val normalizedNumberCharsOnly = target.all { it.isDigit() || it in "+() -." }
                val isPhoneNumber = normalizedNumberCharsOnly && target.count(Char::isDigit) >= 5
                val action = if (isPhoneNumber) PhoneActionType.DIAL_NUMBER else PhoneActionType.PLACE_CALL
                val label = if (isPhoneNumber) "Dial $target" else "Call $target"
                return PhoneActionRequest(action, stringParam = target, label = label)
            }
        }

        // "Dial" deliberately keeps the safer system-dialer flow; the user presses Call there.
        val dialMatch = Regex("""^dial\s+(.+)$""", RegexOption.IGNORE_CASE).find(raw.trim())
        if (dialMatch != null) {
            val target = dialMatch.groupValues[1].trim()
            if (target.isNotEmpty()) {
                return PhoneActionRequest(PhoneActionType.DIAL_NUMBER, stringParam = target, label = "Dial $target")
            }
        }

        // Compose SMS
        val smsMatch = Regex("""^(?:text|sms|message)\s+([^\s]+)\s*(.*)$""", RegexOption.IGNORE_CASE).find(raw.trim())
        if (smsMatch != null) {
            val target = smsMatch.groupValues[1].trim()
            val body = smsMatch.groupValues[2].trim()
            return PhoneActionRequest(PhoneActionType.COMPOSE_SMS, stringParam = "$target|$body", label = "Message $target")
        }

        // Calendar Event
        if (lower.startsWith("schedule ") || lower.contains("calendar event") || lower.startsWith("add event ")) {
            val title = raw.replace(Regex("^(?:schedule|add calendar event|add event)\\s*", RegexOption.IGNORE_CASE), "").trim()
                .ifBlank { "AURORA Scheduled Event" }
            return PhoneActionRequest(PhoneActionType.CREATE_CALENDAR_EVENT, stringParam = title, label = "Schedule: $title")
        }

        // Open App
        val openAppMatch = Regex("""^(?:open|launch|start)\s+([a-zA-Z0-9\s._-]{2,24})$""", RegexOption.IGNORE_CASE).find(raw.trim())
        if (openAppMatch != null) {
            val appName = openAppMatch.groupValues[1].trim()
            val blockedGeneric = setOf("overlay", "aurora overlay", "cards", "map", "earth")
            if (appName.lowercase(Locale.US) !in blockedGeneric) {
                return PhoneActionRequest(PhoneActionType.LAUNCH_APP, stringParam = appName, label = "Open $appName")
            }
        }

        return null
    }

    private fun parseFlexibleCallReminder(
        raw: String,
        lower: String,
        nowMillis: Long
    ): PhoneActionRequest? {
        // Avoid hijacking conversational questions about calls unless explicit scheduling phrasing is present
        val isPureQuestion = (lower.startsWith("what ") || lower.startsWith("why ") || lower.startsWith("how does ")) &&
            !lower.contains("schedule") && !lower.contains("remind me")

        if (isPureQuestion) return null

        val hasCallActionIntent =
            Regex("""\b(?:call me|ring me|ring my phone|buzz me|phone me|give me a call|place a call(?:\s+to me)?|wake me(?:\s+up)?\s+with a call)\b""").containsMatchIn(lower) ||
                Regex("""\b(?:schedule|set|book|create|add|start|trigger|send|queue)\s+(?:a\s+|an\s+|me\s+)?(?:incoming\s+|voice\s+|scheduled\s+|reminder\s+)*call(?:\s+reminder)?\b""").containsMatchIn(lower) ||
                Regex("""\bremind me\s+(?:by|via|with)\s+(?:a\s+|an\s+)?(?:phone\s+|voice\s+)?call(?:ing)?(?:\s+me)?\b""").containsMatchIn(lower) ||
                Regex("""\bcall reminder\b""").containsMatchIn(lower)

        if (!hasCallActionIntent) return null

        var delaySec = 0
        var working = raw

        // 1. Relative delay (e.g. "in 10 minutes", "after 30 secs", "for 5 min")
        val relativeRegex = Regex(
            """\b(?:in|after|for)\s+(\d+)\s*(seconds?|secs?|s|minutes?|mins?|m|hours?|hrs?|h)\b""",
            RegexOption.IGNORE_CASE
        )
        val relMatch = relativeRegex.find(working)
        if (relMatch != null) {
            val amount = relMatch.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 10
            val unit = relMatch.groupValues[2].lowercase(Locale.US)
            delaySec = when {
                unit.startsWith("h") -> amount * 3600
                unit.startsWith("s") -> amount
                else -> amount * 60
            }
            working = working.removeRange(relMatch.range)
        } else {
            // 2. Clock time (e.g. "at 6:30 pm", "at 8pm", "for 14:30", "around 2", "around two", "at 3")
            val wordNumbers = mapOf(
                "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
                "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12
            )
            val clockRegex = Regex(
                """\b(?:at|for|around|by)\s+(\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)(?::(\d{2}))?\s*(am|pm|o'clock)?\b""",
                RegexOption.IGNORE_CASE
            )
            val clockMatch = clockRegex.find(working)
            if (clockMatch != null) {
                val rawH = clockMatch.groupValues[1].lowercase(Locale.US)
                var hour = wordNumbers[rawH] ?: (rawH.toIntOrNull() ?: 9)
                val minute = clockMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                val ampm = clockMatch.groupValues[3].lowercase(Locale.US)

                val currentCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
                val currentHour24 = currentCal.get(Calendar.HOUR_OF_DAY)

                if (ampm == "pm" && hour in 1..11) {
                    hour += 12
                } else if (ampm == "am" && hour == 12) {
                    hour = 0
                } else if (ampm.isEmpty() || ampm == "o'clock") {
                    hour = when {
                        hour in 1..6 -> hour + 12
                        hour in 7..11 -> if (currentHour24 >= hour + 1) hour + 12 else hour
                        else -> hour
                    }
                }
                hour = hour.coerceIn(0, 23)

                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= nowMillis) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                delaySec = ((cal.timeInMillis - nowMillis) / 1000L).toInt().coerceAtLeast(1)
                working = working.removeRange(clockMatch.range)
            }
        }

        // Strip intent phrases & filler words to isolate topic cleanly
        val cleanedTopic = working
            .replace(Regex("""^(?:hey\s+aurora[,!\s]*|aurora[,!\s]*|please\s+|can you\s+|could you\s+|i want you to\s+)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:schedule|set|book|create|add|start|trigger|send|queue)\s+(?:a\s+|an\s+|me\s+)?(?:incoming\s+|voice\s+|scheduled\s+|reminder\s+)*call(?:\s+reminder)?\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:remind me\s+(?:by|via|with)\s+(?:a\s+|an\s+)?(?:phone\s+|voice\s+)?call(?:ing)?(?:\s+me)?)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:call me|ring me|ring my phone|buzz me|phone me|give me a call|place a call(?:\s+to me)?|wake me(?:\s+up)?\s+with a call|call reminder)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:right\s+now|now|asap|later)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replace(Regex("""^(?:to remind me\s+(?:about|of|to)?|remind me\s+(?:about|of|to)?|about|regarding|for|that|to)\s+""", RegexOption.IGNORE_CASE), "")
            .trim(',', '.', ' ', ':', '-', ';')
            .ifBlank { "Important reminder" }

        return PhoneActionRequest(
            type = PhoneActionType.TRIGGER_CALL_REMINDER,
            intParam = delaySec,
            stringParam = cleanedTopic,
            label = "Call Reminder: $cleanedTopic"
        )
    }

    fun parseStructuredCommand(commandToken: String, param: String = ""): PhoneActionRequest? {
        val rawToken = commandToken.trim()
        val token = rawToken.lowercase(Locale.US)
        if (token.isEmpty() || token == "none") return null

        if (token.startsWith("launch_app:")) {
            val app = rawToken.substringAfter(":").trim().ifBlank { param }
            return PhoneActionRequest(PhoneActionType.LAUNCH_APP, stringParam = app, label = "Open $app")
        }
        if (token.startsWith("set_timer_")) {
            val sec = token.substringAfter("set_timer_").toIntOrNull() ?: param.toIntOrNull() ?: 300
            return PhoneActionRequest(PhoneActionType.SET_TIMER, intParam = sec, stringParam = "AURORA Timer")
        }
        if (token.startsWith("schedule_call:") || token.startsWith("trigger_call_reminder:")) {
            val payload = rawToken.substringAfter(":")
            val parts = payload.split("|", limit = 2)
            val delay = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 0
            val topic = parts.getOrNull(1)?.trim()?.ifBlank { "AURORA Reminder" }
                ?: param.substringAfter("|", param).ifBlank { "AURORA Reminder" }
            return PhoneActionRequest(PhoneActionType.TRIGGER_CALL_REMINDER, intParam = delay, stringParam = topic, label = "Call Reminder: $topic")
        }

        return when (token) {
            "flashlight_on" -> PhoneActionRequest(PhoneActionType.FLASHLIGHT_ON, label = "Flashlight On")
            "flashlight_off" -> PhoneActionRequest(PhoneActionType.FLASHLIGHT_OFF, label = "Flashlight Off")
            "flashlight_toggle" -> PhoneActionRequest(PhoneActionType.FLASHLIGHT_TOGGLE, label = "Toggle Flashlight")
            "volume_up" -> PhoneActionRequest(PhoneActionType.VOLUME_UP, label = "Volume Up")
            "volume_down" -> PhoneActionRequest(PhoneActionType.VOLUME_DOWN, label = "Volume Down")
            "volume_mute" -> PhoneActionRequest(PhoneActionType.VOLUME_MUTE, label = "Mute Media")
            "volume_unmute" -> PhoneActionRequest(PhoneActionType.VOLUME_UNMUTE, label = "Unmute Media")
            "volume_set_percent" -> PhoneActionRequest(PhoneActionType.VOLUME_SET_PERCENT, intParam = param.toIntOrNull() ?: 50)
            "media_play_pause" -> PhoneActionRequest(PhoneActionType.MEDIA_PLAY_PAUSE, label = "Play / Pause")
            "media_next" -> PhoneActionRequest(PhoneActionType.MEDIA_NEXT, label = "Next Track")
            "media_previous" -> PhoneActionRequest(PhoneActionType.MEDIA_PREVIOUS, label = "Previous Track")
            "open_wifi" -> PhoneActionRequest(PhoneActionType.OPEN_WIFI_PANEL, label = "Wi-Fi Panel")
            "open_internet" -> PhoneActionRequest(PhoneActionType.OPEN_INTERNET_PANEL, label = "Internet Panel")
            "open_volume_panel" -> PhoneActionRequest(PhoneActionType.OPEN_VOLUME_PANEL, label = "Volume Panel")
            "open_bluetooth" -> PhoneActionRequest(PhoneActionType.OPEN_BLUETOOTH_SETTINGS, label = "Bluetooth Settings")
            "open_display" -> PhoneActionRequest(PhoneActionType.OPEN_DISPLAY_SETTINGS, label = "Display Settings")
            "open_location" -> PhoneActionRequest(PhoneActionType.OPEN_LOCATION_SETTINGS, label = "Location Settings")
            "open_sound" -> PhoneActionRequest(PhoneActionType.OPEN_SOUND_SETTINGS, label = "Sound Settings")
            "open_battery" -> PhoneActionRequest(PhoneActionType.OPEN_BATTERY_SETTINGS, label = "Battery Settings")
            "open_accessibility" -> PhoneActionRequest(PhoneActionType.OPEN_ACCESSIBILITY_SETTINGS, label = "System Accessibility")
            "open_assistant_settings" -> PhoneActionRequest(PhoneActionType.OPEN_ASSISTANT_SETTINGS, label = "Default Assistant")
            "open_camera" -> PhoneActionRequest(PhoneActionType.OPEN_CAMERA, label = "Open Camera")
            "set_timer" -> PhoneActionRequest(PhoneActionType.SET_TIMER, intParam = param.toIntOrNull() ?: 300, stringParam = "AURORA Timer")
            "set_alarm" -> {
                val parts = param.split(":")
                val hr = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
                val min = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                PhoneActionRequest(PhoneActionType.SET_ALARM, intParam = hr, secondIntParam = min, stringParam = "AURORA Alarm")
            }
            "place_call", "call_number" -> PhoneActionRequest(PhoneActionType.PLACE_CALL, stringParam = param, label = "Call $param")
            "dial_number" -> PhoneActionRequest(PhoneActionType.DIAL_NUMBER, stringParam = param)
            "compose_sms" -> PhoneActionRequest(PhoneActionType.COMPOSE_SMS, stringParam = param)
            "create_calendar_event" -> PhoneActionRequest(PhoneActionType.CREATE_CALENDAR_EVENT, stringParam = param.ifBlank { "AURORA Event" })
            "launch_app" -> PhoneActionRequest(PhoneActionType.LAUNCH_APP, stringParam = param)
            "open_url" -> PhoneActionRequest(PhoneActionType.OPEN_URL, stringParam = param)
            "show_device_status" -> PhoneActionRequest(PhoneActionType.SHOW_DEVICE_STATUS, label = "Device Status")
            "show_accessibility_menu" -> PhoneActionRequest(PhoneActionType.SHOW_ACCESSIBILITY_MENU, label = "Accessibility Menu")
            "trigger_call_reminder", "simulate_incoming_call", "schedule_call" -> {
                val parts = param.split("|", limit = 2)
                val delay = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 0
                val topic = parts.getOrNull(1)?.trim()?.ifBlank { "AURORA Reminder" } ?: "AURORA Reminder"
                PhoneActionRequest(PhoneActionType.TRIGGER_CALL_REMINDER, intParam = delay, stringParam = topic, label = "Call Reminder: $topic")
            }
            else -> null
        }
    }
}
