package com.example.assistant

import java.util.UUID

/**
 * ActionWeave is AURORA's resumable, cross-app task-thread engine.
 *
 * A task is represented as a dependency graph. Each step is checkpointed independently,
 * can be gated for approval, retried after failure, and resumed without replaying completed
 * steps. Execution is deliberately delegated to registered capability adapters.
 */
enum class ActionWeaveRisk { LOCAL, EXTERNAL, SENSITIVE }

enum class ActionWeaveStepStatus {
    BLOCKED, READY, AWAITING_APPROVAL, RUNNING, SUCCEEDED, FAILED, SKIPPED
}

enum class ActionWeaveRunStatus { DRAFT, READY, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED }

data class ActionWeaveCapability(
    val id: String,
    val label: String,
    val description: String,
    val provider: String,
    val risk: ActionWeaveRisk,
    val requiredPermissions: Set<String> = emptySet(),
    val available: Boolean = true,
    val supportsVerification: Boolean = false,
    val supportsUndo: Boolean = false,
    val requiresApproval: Boolean = risk != ActionWeaveRisk.LOCAL
)

data class ActionWeaveStep(
    val id: String,
    val capabilityId: String,
    val title: String,
    val dependsOn: Set<String> = emptySet(),
    val requiresApproval: Boolean = false,
    val status: ActionWeaveStepStatus = ActionWeaveStepStatus.BLOCKED,
    val resultSummary: String = "",
    val failureReason: String = ""
)

data class ActionWeaveThread(
    val id: String,
    val goal: String,
    val steps: List<ActionWeaveStep>,
    val status: ActionWeaveRunStatus = ActionWeaveRunStatus.DRAFT,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = createdAtMillis,
    val reusableWorkflowId: String? = null,
    /** Specialist Agency Agents assigned to plan/review this task; they never receive OS permission grants. */
    val assignedAgentIds: List<String> = emptyList()
)

data class ActionWeaveValidation(val errors: List<String>) {
    val isValid: Boolean get() = errors.isEmpty()
}

/**
 * Pure state transitions: no Android APIs, network access, or implicit execution.
 * The host must check permissions and run a capability adapter after a step is READY
 * or explicitly approved.
 */
object ActionWeaveEngine {
    /**
     * Builds a validated task thread from the live capability catalogue.
     * Unknown or unavailable capabilities are rejected; external/sensitive steps
     * inherit an approval gate even if the planner omitted one.
     */
    fun createThread(
        goal: String,
        steps: List<ActionWeaveStep>,
        capabilities: List<ActionWeaveCapability>,
        threadId: String = UUID.randomUUID().toString(),
        assignedAgentIds: List<String> = emptyList()
    ): ActionWeaveThread {
        require(goal.isNotBlank()) { "Task goal is required." }
        val byCapability = capabilities.associateBy { it.id }
        val plannedSteps = steps.map { step ->
            val capability = requireNotNull(byCapability[step.capabilityId]) {
                "Unknown capability '${step.capabilityId}'."
            }
            require(capability.available) { "Capability '${capability.label}' is not currently available." }
            val approvalRequired = capability.requiresApproval ||
                capability.risk != ActionWeaveRisk.LOCAL
            step.copy(requiresApproval = step.requiresApproval || approvalRequired)
        }
        val thread = ActionWeaveThread(
            id = threadId,
            goal = goal,
            steps = plannedSteps,
            assignedAgentIds = assignedAgentIds.filter(String::isNotBlank).distinct().take(3)
        )
        val validation = validate(thread)
        require(validation.isValid) { validation.errors.joinToString(" ") }
        return refresh(thread)
    }

    fun validate(thread: ActionWeaveThread): ActionWeaveValidation {
        val errors = mutableListOf<String>()
        if (thread.id.isBlank()) errors += "Task thread ID is blank."
        if (thread.goal.isBlank()) errors += "Task goal is blank."
        if (thread.steps.isEmpty()) errors += "Task thread has no steps."

        val ids = thread.steps.map { it.id }
        if (ids.any { it.isBlank() }) errors += "A step has a blank ID."
        if (ids.size != ids.toSet().size) errors += "Step IDs must be unique."
        val idSet = ids.toSet()

        thread.steps.forEach { step ->
            if (step.capabilityId.isBlank()) errors += "Step '${step.id}' has no capability ID."
            (step.dependsOn - idSet).forEach { missing ->
                errors += "Step '${step.id}' depends on missing step '$missing'."
            }
            if (step.id in step.dependsOn) errors += "Step '${step.id}' depends on itself."
        }

        val byId = thread.steps.associateBy { it.id }
        val visiting = mutableSetOf<String>()
        val visited = mutableSetOf<String>()
        fun visit(id: String) {
            if (id in visited || id !in byId) return
            if (!visiting.add(id)) {
                errors += "Dependency cycle detected at step '$id'."
                return
            }
            byId.getValue(id).dependsOn.forEach(::visit)
            visiting.remove(id)
            visited.add(id)
        }
        ids.forEach(::visit)
        return ActionWeaveValidation(errors.distinct())
    }

    /** Unlocks only steps whose dependencies have all succeeded. */
    fun refresh(thread: ActionWeaveThread): ActionWeaveThread {
        if (!validate(thread).isValid || thread.status == ActionWeaveRunStatus.CANCELLED ||
            thread.status == ActionWeaveRunStatus.PAUSED
        ) return thread

        val completedIds = thread.steps.filter { it.status == ActionWeaveStepStatus.SUCCEEDED }.map { it.id }.toSet()
        val updatedSteps = thread.steps.map { step ->
            if (step.status != ActionWeaveStepStatus.BLOCKED) step
            else if (step.dependsOn.all { it in completedIds }) {
                step.copy(
                    status = if (step.requiresApproval) ActionWeaveStepStatus.AWAITING_APPROVAL
                    else ActionWeaveStepStatus.READY
                )
            } else step
        }
        val nextStatus = when {
            updatedSteps.all { it.status == ActionWeaveStepStatus.SUCCEEDED || it.status == ActionWeaveStepStatus.SKIPPED } ->
                ActionWeaveRunStatus.COMPLETED
            updatedSteps.any { it.status == ActionWeaveStepStatus.FAILED } -> ActionWeaveRunStatus.FAILED
            updatedSteps.any { it.status == ActionWeaveStepStatus.RUNNING } -> ActionWeaveRunStatus.RUNNING
            updatedSteps.any { it.status == ActionWeaveStepStatus.READY || it.status == ActionWeaveStepStatus.AWAITING_APPROVAL } ->
                ActionWeaveRunStatus.READY
            else -> thread.status
        }
        return thread.copy(steps = updatedSteps, status = nextStatus, updatedAtMillis = System.currentTimeMillis())
    }

    fun startStep(thread: ActionWeaveThread, stepId: String): ActionWeaveThread =
        transition(thread, stepId, ActionWeaveStepStatus.READY, ActionWeaveStepStatus.RUNNING)

    /** Approval is an explicit transition; the planner cannot approve its own sensitive step. */
    fun approveStep(thread: ActionWeaveThread, stepId: String): ActionWeaveThread =
        transition(thread, stepId, ActionWeaveStepStatus.AWAITING_APPROVAL, ActionWeaveStepStatus.RUNNING)

    fun completeStep(thread: ActionWeaveThread, stepId: String, summary: String): ActionWeaveThread {
        require(summary.isNotBlank()) { "A completed step needs a result summary." }
        val updated = transition(thread, stepId, ActionWeaveStepStatus.RUNNING, ActionWeaveStepStatus.SUCCEEDED) {
            it.copy(resultSummary = summary.take(500), failureReason = "")
        }
        return refresh(updated)
    }

    fun failStep(thread: ActionWeaveThread, stepId: String, reason: String): ActionWeaveThread {
        require(reason.isNotBlank()) { "A failed step needs a reason." }
        val updated = transition(thread, stepId, ActionWeaveStepStatus.RUNNING, ActionWeaveStepStatus.FAILED) {
            it.copy(failureReason = reason.take(500))
        }
        return refresh(updated)
    }

    /** Retry affects only the failed step; successful checkpoints remain untouched. */
    fun retryStep(thread: ActionWeaveThread, stepId: String): ActionWeaveThread {
        val updated = transition(thread, stepId, ActionWeaveStepStatus.FAILED, ActionWeaveStepStatus.BLOCKED) {
            it.copy(failureReason = "", resultSummary = "")
        }
        return refresh(updated)
    }

    fun pause(thread: ActionWeaveThread): ActionWeaveThread {
        require(thread.status != ActionWeaveRunStatus.COMPLETED &&
            thread.status != ActionWeaveRunStatus.CANCELLED
        ) { "A completed or cancelled task cannot be paused." }
        return thread.copy(status = ActionWeaveRunStatus.PAUSED, updatedAtMillis = System.currentTimeMillis())
    }

    fun resume(thread: ActionWeaveThread): ActionWeaveThread {
        require(thread.status == ActionWeaveRunStatus.PAUSED) { "Only a paused task can be resumed." }
        return refresh(thread.copy(status = ActionWeaveRunStatus.RUNNING))
    }

    fun cancel(thread: ActionWeaveThread): ActionWeaveThread =
        thread.copy(status = ActionWeaveRunStatus.CANCELLED, updatedAtMillis = System.currentTimeMillis())

    private fun transition(
        thread: ActionWeaveThread,
        stepId: String,
        expected: ActionWeaveStepStatus,
        target: ActionWeaveStepStatus,
        transform: (ActionWeaveStep) -> ActionWeaveStep = { it.copy(status = target) }
    ): ActionWeaveThread {
        require(validate(thread).isValid) { validate(thread).errors.joinToString(" ") }
        val index = thread.steps.indexOfFirst { it.id == stepId }
        require(index >= 0) { "Unknown ActionWeave step '$stepId'." }
        val step = thread.steps[index]
        require(step.status == expected) {
            "Step '$stepId' is ${step.status}; expected $expected."
        }
        val updatedSteps = thread.steps.toMutableList().also { it[index] = transform(step).copy(status = target) }
        return thread.copy(
            steps = updatedSteps,
            status = ActionWeaveRunStatus.RUNNING,
            updatedAtMillis = System.currentTimeMillis()
        )
    }
}
