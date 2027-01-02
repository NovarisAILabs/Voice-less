package com.example.assistant

import com.example.data.mcp.McpToolSpec

enum class AuroraCapabilityCategory {
    DEVICE, PRODUCTIVITY, COMMUNICATION, MEDIA, ACCESSIBILITY, APPS, CONNECTED_SERVICE
}

enum class AuroraCapabilitySource { ANDROID_SYSTEM, INSTALLED_APP, MCP_SERVER }

data class AuroraCapability(
    val id: String,
    val label: String,
    val description: String,
    val category: AuroraCapabilityCategory,
    val source: AuroraCapabilitySource,
    val provider: String,
    val risk: AuroraActionRisk,
    val requiresApproval: Boolean,
    val requiredPermissions: Set<String> = emptySet(),
    val available: Boolean = true,
    /** Stable adapter target; this is metadata, never executable code. */
    val executionTarget: String
)

/**
 * Converts the app's native action surface and external integrations into one discoverable
 * catalogue. The catalogue describes capabilities; execution remains with permission-aware
 * adapters and the existing action approval flow.
 */
object AuroraCapabilityCatalog {
    fun nativeCapabilities(): List<AuroraCapability> =
        PhoneActionType.values()
            .filter { it != PhoneActionType.NONE }
            .map { type ->
                val request = PhoneActionRequest(type)
                val policy = AuroraActionRegistry.policyFor(request)
                AuroraCapability(
                    id = "android.phone.${type.name.lowercase()}",
                    label = policy.label,
                    description = nativeDescription(type),
                    category = categoryFor(type),
                    source = AuroraCapabilitySource.ANDROID_SYSTEM,
                    provider = "Android",
                    risk = policy.risk,
                    requiresApproval = policy.requiresConfirmation,
                    requiredPermissions = nativePermissions(type),
                    executionTarget = "phone_action:${type.name}"
                )
            }

    fun installedAppCapability(packageName: String, appLabel: String): AuroraCapability {
        require(packageName.isNotBlank()) { "Installed app package name is required." }
        val safeLabel = appLabel.trim().ifBlank { packageName }
        return AuroraCapability(
            id = "android.app.launch.$packageName",
            label = "Open $safeLabel",
            description = "Launch the installed app $safeLabel.",
            category = AuroraCapabilityCategory.APPS,
            source = AuroraCapabilitySource.INSTALLED_APP,
            provider = safeLabel,
            risk = AuroraActionRisk.EXTERNAL,
            requiresApproval = true,
            executionTarget = "android.package:$packageName"
        )
    }

    /**
     * Remote tools are treated as external and approval-gated until a server publishes
     * trustworthy read/write and risk metadata. Merely connecting an MCP server grants no
     * permission to execute its tools.
     */
    fun connectedMcpCapability(tool: McpToolSpec): AuroraCapability =
        AuroraCapability(
            id = "mcp.${tool.serverId}.${tool.name}",
            label = tool.name,
            description = tool.description.ifBlank { "Connected tool from ${tool.serverId}." },
            category = AuroraCapabilityCategory.CONNECTED_SERVICE,
            source = AuroraCapabilitySource.MCP_SERVER,
            provider = "MCP · ${tool.serverId}",
            risk = AuroraActionRisk.EXTERNAL,
            requiresApproval = true,
            executionTarget = "mcp:${tool.serverId}:${tool.name}"
        )

    fun combine(
        native: List<AuroraCapability>,
        installedApps: List<AuroraCapability>,
        connectedTools: List<AuroraCapability>
    ): List<AuroraCapability> =
        (native + installedApps + connectedTools)
            .filter { it.id.isNotBlank() && it.executionTarget.isNotBlank() }
            .distinctBy { it.id }
            .sortedWith(compareBy<AuroraCapability>({ it.category.ordinal }, { it.label.lowercase() }))

    fun toActionWeaveCapability(capability: AuroraCapability): ActionWeaveCapability =
        ActionWeaveCapability(
            id = capability.id,
            label = capability.label,
            description = capability.description,
            provider = capability.provider,
            risk = when (capability.risk) {
                AuroraActionRisk.LOCAL -> ActionWeaveRisk.LOCAL
                AuroraActionRisk.EXTERNAL -> ActionWeaveRisk.EXTERNAL
                AuroraActionRisk.SENSITIVE -> ActionWeaveRisk.SENSITIVE
            },
            requiredPermissions = capability.requiredPermissions,
            available = capability.available,
            supportsVerification = capability.source == AuroraCapabilitySource.ANDROID_SYSTEM,
            supportsUndo = false,
            requiresApproval = capability.requiresApproval
        )

    private fun categoryFor(type: PhoneActionType): AuroraCapabilityCategory = when (type) {
        PhoneActionType.SET_TIMER, PhoneActionType.SET_ALARM, PhoneActionType.CREATE_CALENDAR_EVENT,
        PhoneActionType.TRIGGER_CALL_REMINDER -> AuroraCapabilityCategory.PRODUCTIVITY
        PhoneActionType.DIAL_NUMBER, PhoneActionType.COMPOSE_SMS -> AuroraCapabilityCategory.COMMUNICATION
        PhoneActionType.MEDIA_PLAY_PAUSE, PhoneActionType.MEDIA_NEXT, PhoneActionType.MEDIA_PREVIOUS,
        PhoneActionType.VOLUME_UP, PhoneActionType.VOLUME_DOWN, PhoneActionType.VOLUME_MUTE,
        PhoneActionType.VOLUME_UNMUTE, PhoneActionType.VOLUME_SET_PERCENT -> AuroraCapabilityCategory.MEDIA
        PhoneActionType.OPEN_ACCESSIBILITY_SETTINGS, PhoneActionType.OPEN_ASSISTANT_SETTINGS,
        PhoneActionType.SHOW_ACCESSIBILITY_MENU -> AuroraCapabilityCategory.ACCESSIBILITY
        PhoneActionType.LAUNCH_APP, PhoneActionType.OPEN_URL, PhoneActionType.OPEN_CAMERA -> AuroraCapabilityCategory.APPS
        PhoneActionType.NONE -> AuroraCapabilityCategory.DEVICE
        else -> AuroraCapabilityCategory.DEVICE
    }

    private fun nativePermissions(type: PhoneActionType): Set<String> = when (type) {
        // CameraManager.setTorchMode is a camera-service operation and requires CAMERA.
        // Opening the external camera app itself does not require AURORA to hold CAMERA.
        PhoneActionType.FLASHLIGHT_ON,
        PhoneActionType.FLASHLIGHT_OFF,
        PhoneActionType.FLASHLIGHT_TOGGLE -> setOf(android.Manifest.permission.CAMERA)
        PhoneActionType.OPEN_CAMERA -> emptySet()
        else -> emptySet()
    }

    private fun nativeDescription(type: PhoneActionType): String = when (type) {
        PhoneActionType.FLASHLIGHT_ON, PhoneActionType.FLASHLIGHT_OFF, PhoneActionType.FLASHLIGHT_TOGGLE ->
            "Control the device flashlight using the Android camera service."
        PhoneActionType.VOLUME_UP, PhoneActionType.VOLUME_DOWN, PhoneActionType.VOLUME_MUTE,
        PhoneActionType.VOLUME_UNMUTE, PhoneActionType.VOLUME_SET_PERCENT ->
            "Adjust media volume using Android audio controls."
        PhoneActionType.MEDIA_PLAY_PAUSE, PhoneActionType.MEDIA_NEXT, PhoneActionType.MEDIA_PREVIOUS ->
            "Send a standard media transport command to the active media session."
        PhoneActionType.OPEN_WIFI_PANEL, PhoneActionType.OPEN_INTERNET_PANEL,
        PhoneActionType.OPEN_BLUETOOTH_SETTINGS, PhoneActionType.OPEN_DISPLAY_SETTINGS,
        PhoneActionType.OPEN_LOCATION_SETTINGS, PhoneActionType.OPEN_SOUND_SETTINGS,
        PhoneActionType.OPEN_BATTERY_SETTINGS, PhoneActionType.OPEN_ACCESSIBILITY_SETTINGS,
        PhoneActionType.OPEN_ASSISTANT_SETTINGS ->
            "Open the relevant Android settings panel or settings screen."
        PhoneActionType.OPEN_VOLUME_PANEL -> "Open Android's volume controls."
        PhoneActionType.OPEN_CAMERA -> "Open the device's camera app."
        PhoneActionType.SET_TIMER -> "Create a timer using the system clock app."
        PhoneActionType.SET_ALARM -> "Open the system clock to create an alarm."
        PhoneActionType.DIAL_NUMBER -> "Open the system dialer with a number for user review."
        PhoneActionType.COMPOSE_SMS -> "Open a messaging app with a prepared message draft."
        PhoneActionType.CREATE_CALENDAR_EVENT -> "Open the calendar event editor for user review."
        PhoneActionType.LAUNCH_APP -> "Launch an app selected by the user."
        PhoneActionType.OPEN_URL -> "Open a web link in the user's selected browser."
        PhoneActionType.SHOW_DEVICE_STATUS -> "Read available device battery, network, volume and storage status."
        PhoneActionType.SHOW_ACCESSIBILITY_MENU -> "Show AURORA's accessibility and quick controls."
        PhoneActionType.TRIGGER_CALL_REMINDER -> "Schedule an AURORA call reminder."
        PhoneActionType.NONE -> "No operation."
    }
}

/** Android-backed discovery of launchable apps; no QUERY_ALL_PACKAGES permission is requested. */
class AuroraCapabilityRegistry(
    context: android.content.Context,
    private val mcpClient: com.example.data.mcp.AuroraMcpClient
) {
    private val appContext = context.applicationContext
    private val _capabilities = kotlinx.coroutines.flow.MutableStateFlow<List<AuroraCapability>>(emptyList())
    val capabilities: kotlinx.coroutines.flow.StateFlow<List<AuroraCapability>> = _capabilities

    init {
        refresh()
    }

    @Suppress("DEPRECATION")
    fun refresh(): List<AuroraCapability> {
        val launcherIntent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        }
        val installedApps = runCatching {
            appContext.packageManager.queryIntentActivities(launcherIntent, 0)
                .mapNotNull { resolveInfo ->
                    val packageName = resolveInfo.activityInfo?.packageName ?: return@mapNotNull null
                    val label = runCatching {
                        resolveInfo.loadLabel(appContext.packageManager).toString()
                    }.getOrDefault(packageName)
                    AuroraCapabilityCatalog.installedAppCapability(packageName, label)
                }
        }.getOrDefault(emptyList())

        val connectedTools = mcpClient.getAllConnectedRemoteTools()
            .map(AuroraCapabilityCatalog::connectedMcpCapability)

        val snapshot = AuroraCapabilityCatalog.combine(
            native = AuroraCapabilityCatalog.nativeCapabilities(),
            installedApps = installedApps,
            connectedTools = connectedTools
        )
        _capabilities.value = snapshot
        return snapshot
    }

    fun find(capabilityId: String): AuroraCapability? =
        _capabilities.value.firstOrNull { it.id == capabilityId }

    /** Compact, live inventory for AI planning; only currently discovered capabilities appear. */
    fun buildContextSummary(limit: Int = 48): String {
        val current = _capabilities.value.filter { it.available }.take(limit.coerceIn(1, 100))
        if (current.isEmpty()) return ""
        val lines = current.joinToString("\n") { capability ->
            val approval = if (capability.requiresApproval) "approval-required" else "local"
            "- id=${capability.id}; name=${capability.label}; category=${capability.category}; " +
                "provider=${capability.provider}; risk=${capability.risk}; policy=$approval; " +
                "target=${capability.executionTarget}; description=${capability.description.take(120)}"
        }
        return "[LIVE AURORA CAPABILITY CATALOGUE — discovered on this device and connected accounts]\n" +
            "Use only listed capabilities. For android.phone.<type>, call executePhoneControl with that action token; " +
            "for android.app.launch.* call executePhoneControl(action=launch_app, param=<listed app label); " +
            "for mcp.* use the matching connected MCP tool. For unavailable or missing capabilities, explain the limitation. " +
            "Do not claim an action succeeded until its adapter confirms it. Sensitive/external actions require approval.\n$lines"
    }

    fun findApps(query: String): List<AuroraCapability> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()
        return _capabilities.value.filter {
            it.source == AuroraCapabilitySource.INSTALLED_APP &&
                (it.label.lowercase().contains(normalized) ||
                    it.provider.lowercase().contains(normalized) ||
                    it.executionTarget.substringAfter(':').lowercase().contains(normalized))
        }
    }

    fun actionWeaveCapabilities(): List<ActionWeaveCapability> =
        _capabilities.value.map(AuroraCapabilityCatalog::toActionWeaveCapability)
}
