package com.example.assistant

import com.example.data.agents.JarvisAgencyDirector
import com.example.domain.model.AgencyAgent
import java.util.UUID

/**
 * A deliberately closed catalogue of adapters that the installed APK knows how to run.
 * Remote configuration may switch a shipped adapter on/off; it cannot add executable code,
 * alter AndroidManifest permissions, or grant OS permissions.
 */
data class ActionWeaveAdapterSpec(
    val id: String,
    val capabilityId: String,
    val label: String,
    val requiredRuntimePermissions: Set<String> = emptySet(),
    val requiredSpecialAccess: Set<String> = emptySet(),
    val remoteConfigKey: String? = null,
    val requiresUserConsent: Boolean = true,
    val minimumSdk: Int = 24
)

enum class ActionWeaveProvisioningStatus {
    READY,
    NEEDS_USER_CONSENT,
    NEEDS_RUNTIME_PERMISSION,
    NEEDS_SPECIAL_ACCESS,
    REMOTE_CONFIG_DISABLED,
    NEEDS_APP_UPDATE,
    UNSUPPORTED
}

data class ActionWeavePermissionSnapshot(
    val sdkInt: Int,
    val bundledAdapterIds: Set<String>,
    val manifestDeclaredPermissions: Set<String>,
    val grantedRuntimePermissions: Set<String>,
    val grantedSpecialAccess: Set<String>,
    val consentedAdapterIds: Set<String>,
    val enabledRemoteConfigKeys: Set<String>
)

data class ActionWeaveProvisioningDecision(
    val adapterId: String?,
    val status: ActionWeaveProvisioningStatus,
    val missingRuntimePermissions: Set<String> = emptySet(),
    val missingSpecialAccess: Set<String> = emptySet(),
    val explanation: String
)

/**
 * Evaluates whether an already-known adapter can be used. It only produces a permission
 * request plan; the Activity must launch Android's permission APIs and re-check their result.
 */
object ActionWeaveAdapterProvisioner {
    const val RECORD_AUDIO = "android.permission.RECORD_AUDIO"
    const val ACCESS_COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION"
    const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
    const val CAMERA = "android.permission.CAMERA"

    private val adapters = listOf(
        ActionWeaveAdapterSpec(
            id = "android.audio.capture",
            capabilityId = "android.audio.capture",
            label = "Voice capture",
            requiredRuntimePermissions = setOf(RECORD_AUDIO),
            remoteConfigKey = "aurora_adapter_audio_capture"
        ),
        ActionWeaveAdapterSpec(
            id = "android.location.coarse",
            capabilityId = "android.location.coarse",
            label = "Approximate location",
            requiredRuntimePermissions = setOf(ACCESS_COARSE_LOCATION),
            remoteConfigKey = "aurora_adapter_location_coarse"
        ),
        ActionWeaveAdapterSpec(
            id = "android.notifications.post",
            capabilityId = "android.notifications.post",
            label = "Post notifications",
            requiredRuntimePermissions = setOf(POST_NOTIFICATIONS),
            remoteConfigKey = "aurora_adapter_notifications_post"
        ),
        ActionWeaveAdapterSpec(
            id = "android.notifications.read",
            capabilityId = "android.notifications.read",
            label = "Read notifications",
            requiredSpecialAccess = setOf("notification_listener"),
            remoteConfigKey = "aurora_adapter_notifications_read"
        ),
        ActionWeaveAdapterSpec(
            id = "android.camera.capture",
            capabilityId = "android.camera.capture",
            label = "Capture a photo",
            requiredRuntimePermissions = setOf(CAMERA),
            remoteConfigKey = "aurora_adapter_camera_capture"
        ),
        ActionWeaveAdapterSpec(
            id = "android.share.sheet",
            capabilityId = "android.share.sheet",
            label = "Share content",
            remoteConfigKey = "aurora_adapter_share_sheet"
        )
    )

    fun knownAdapters(): List<ActionWeaveAdapterSpec> = adapters.toList()

    fun evaluate(adapterId: String, snapshot: ActionWeavePermissionSnapshot): ActionWeaveProvisioningDecision {
        val spec = adapters.firstOrNull { it.id == adapterId }
            ?: return ActionWeaveProvisioningDecision(
                adapterId = null,
                status = ActionWeaveProvisioningStatus.UNSUPPORTED,
                explanation = "No reviewed AURORA adapter definition exists for this request."
            )

        if (snapshot.sdkInt < spec.minimumSdk) {
            return decision(spec, ActionWeaveProvisioningStatus.UNSUPPORTED,
                "This adapter requires Android API ${spec.minimumSdk} or newer.")
        }
        if (spec.id !in snapshot.bundledAdapterIds) {
            return decision(spec, ActionWeaveProvisioningStatus.NEEDS_APP_UPDATE,
                "The adapter code is not installed. AURORA must ship it in a reviewed app update or approved dynamic feature.")
        }
        val undeclared = spec.requiredRuntimePermissions - snapshot.manifestDeclaredPermissions
        if (undeclared.isNotEmpty()) {
            return decision(spec, ActionWeaveProvisioningStatus.NEEDS_APP_UPDATE,
                "The installed app does not declare every required Android permission. Remote config cannot change the manifest.")
        }
        if (spec.remoteConfigKey != null && spec.remoteConfigKey !in snapshot.enabledRemoteConfigKeys) {
            return decision(spec, ActionWeaveProvisioningStatus.REMOTE_CONFIG_DISABLED,
                "This shipped adapter is currently disabled by remote configuration.")
        }
        if (spec.requiresUserConsent && spec.id !in snapshot.consentedAdapterIds) {
            return decision(spec, ActionWeaveProvisioningStatus.NEEDS_USER_CONSENT,
                "Ask the user to approve this adapter and explain what it will access.")
        }

        val missingRuntime = spec.requiredRuntimePermissions - snapshot.grantedRuntimePermissions
        if (missingRuntime.isNotEmpty()) {
            return ActionWeaveProvisioningDecision(
                adapterId = spec.id,
                status = ActionWeaveProvisioningStatus.NEEDS_RUNTIME_PERMISSION,
                missingRuntimePermissions = missingRuntime,
                explanation = "Show the Android runtime permission prompt. AURORA cannot grant this permission itself."
            )
        }
        val missingSpecial = spec.requiredSpecialAccess - snapshot.grantedSpecialAccess
        if (missingSpecial.isNotEmpty()) {
            return ActionWeaveProvisioningDecision(
                adapterId = spec.id,
                status = ActionWeaveProvisioningStatus.NEEDS_SPECIAL_ACCESS,
                missingSpecialAccess = missingSpecial,
                explanation = "Explain the special access and open the relevant Android Settings page; the user must enable it there."
            )
        }
        return decision(spec, ActionWeaveProvisioningStatus.READY,
            "Adapter is installed, enabled, consented to, and its required permissions are available.")
    }

    private fun decision(
        spec: ActionWeaveAdapterSpec,
        status: ActionWeaveProvisioningStatus,
        explanation: String
    ) = ActionWeaveProvisioningDecision(spec.id, status, explanation = explanation)
}

/**
 * Connects the existing Agency Agents squad director to ActionWeave. The selected specialists
 * are attached to the task thread for planning/review; the agents do not receive Android
 * permission grants and cannot execute device actions by themselves.
 */
class ActionWeaveAgencyCoordinator(
    private val director: JarvisAgencyDirector
) {
    data class PreparedTask(
        val thread: ActionWeaveThread,
        val squad: List<AgencyAgent>,
        val rationale: String,
        val specialistBrief: String
    )

    suspend fun prepare(
        goal: String,
        steps: List<ActionWeaveStep>,
        capabilities: List<ActionWeaveCapability>,
        availableAgents: List<AgencyAgent>,
        priorContextSummary: String = "",
        threadId: String = UUID.randomUUID().toString()
    ): PreparedTask {
        require(availableAgents.isNotEmpty()) { "Sync or select at least one Agency Agent before preparing this task." }
        val squadResult = director.runSquad(
            userPrompt = "Plan and review this ActionWeave task. Do not claim to execute Android actions or grant permissions. Identify missing adapters and required user approvals.\nGoal: $goal",
            availableAgents = availableAgents,
            priorContextSummary = priorContextSummary
        )
        val assignedIds = squadResult.squad.map { it.id }.distinct().take(3)
        val thread = ActionWeaveEngine.createThread(
            goal = goal,
            steps = steps,
            capabilities = capabilities,
            threadId = threadId,
            assignedAgentIds = assignedIds
        )
        return PreparedTask(
            thread = thread,
            squad = squadResult.squad,
            rationale = squadResult.rationale,
            specialistBrief = squadResult.finalMarkdown
        )
    }
}
