package com.example.assistant

/**
 * Central policy registry for native actions exposed to AURORA's AI, voice and UI layers.
 * It never executes an action; it describes the approval boundary before the controller runs it.
 */
enum class AuroraActionRisk { LOCAL, EXTERNAL, SENSITIVE }

data class AuroraActionPolicy(
    val type: PhoneActionType,
    val label: String,
    val risk: AuroraActionRisk,
    val requiresConfirmation: Boolean,
    val confirmationReason: String = ""
)

data class PendingAuroraAction(
    val request: PhoneActionRequest,
    val policy: AuroraActionPolicy,
    val details: String,
    val speakResult: Boolean = false
)

object AuroraActionRegistry {
    /** Android runtime permissions are requested by the UI/OS, never granted by AI tools. */
    fun requiredAndroidPermissionForAppAction(actionId: String): String? =
        when (actionId.trim().lowercase()) {
            "toggle_voice_mode" -> "android.permission.RECORD_AUDIO"
            else -> null
        }

    private val confirmationRequired = setOf(
        PhoneActionType.OPEN_CAMERA,
        PhoneActionType.SET_ALARM,
        PhoneActionType.DIAL_NUMBER,
        PhoneActionType.COMPOSE_SMS,
        PhoneActionType.CREATE_CALENDAR_EVENT,
        PhoneActionType.LAUNCH_APP,
        PhoneActionType.OPEN_URL,
        PhoneActionType.TRIGGER_CALL_REMINDER
    )

    private val sensitive = setOf(
        PhoneActionType.DIAL_NUMBER,
        PhoneActionType.COMPOSE_SMS,
        PhoneActionType.TRIGGER_CALL_REMINDER
    )

    fun policyFor(request: PhoneActionRequest): AuroraActionPolicy {
        val needsConfirmation = request.type in confirmationRequired
        val risk = when {
            request.type in sensitive -> AuroraActionRisk.SENSITIVE
            needsConfirmation -> AuroraActionRisk.EXTERNAL
            else -> AuroraActionRisk.LOCAL
        }
        val label = request.label.ifBlank {
            request.type.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
        val reason = when (request.type) {
            PhoneActionType.DIAL_NUMBER -> "AURORA will open the phone dialer with this number. You must place the call yourself."
            PhoneActionType.COMPOSE_SMS -> "AURORA will open your messaging app with a draft. Nothing is sent automatically."
            PhoneActionType.CREATE_CALENDAR_EVENT -> "AURORA will open your calendar's event editor. Review and save it there."
            PhoneActionType.SET_ALARM -> "AURORA will open the clock app to set or confirm this alarm."
            PhoneActionType.LAUNCH_APP -> "AURORA will switch to another app."
            PhoneActionType.OPEN_URL -> "AURORA will open this link in an external browser."
            PhoneActionType.OPEN_CAMERA -> "AURORA will open your camera app."
            PhoneActionType.TRIGGER_CALL_REMINDER -> "AURORA will schedule an in-app reminder experience."
            else -> ""
        }
        return AuroraActionPolicy(request.type, label, risk, needsConfirmation, reason)
    }

    fun detailsFor(request: PhoneActionRequest): String = when (request.type) {
        PhoneActionType.COMPOSE_SMS -> {
            val parts = request.stringParam.split("|", limit = 2)
            buildString {
                append("To: ").append(parts.firstOrNull().orEmpty().ifBlank { "Not specified" })
                parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let {
                    append("\nMessage draft: ").append(it.take(240))
                }
            }
        }
        PhoneActionType.DIAL_NUMBER -> "Number: " + request.stringParam.take(80)
        PhoneActionType.CREATE_CALENDAR_EVENT -> "Event: " + request.stringParam.take(160)
        PhoneActionType.SET_ALARM -> "Time: %02d:%02d".format(request.intParam.coerceIn(0, 23), request.secondIntParam.coerceIn(0, 59))
        PhoneActionType.LAUNCH_APP -> "App: " + request.stringParam.take(100)
        PhoneActionType.OPEN_URL -> "Link: " + request.stringParam.take(180)
        PhoneActionType.TRIGGER_CALL_REMINDER -> {
            val delay = request.intParam.coerceAtLeast(0)
            val whenText = if (delay == 0) "now" else "in $delay seconds"
            "Reminder: ${request.stringParam.ifBlank { "Important reminder" }.take(140)} ($whenText)"
        }
        else -> request.label
    }
}
