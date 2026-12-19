package com.example.domain.model

/**
 * Specialist AI agent stored in the top-level Firestore `agents` collection.
 * System agents are synced from `msitarzewski/agency-agents`; custom agents are
 * authored by signed-in users (`isSystemAgent = false`).
 */
data class AgencyAgent(
    val id: String,
    val name: String,
    val department: String,
    val summary: String,
    val prompt: String,
    val isSystemAgent: Boolean = false,
    val createdBy: String = "",
    val sourcePath: String? = null,
    val updatedAtMillis: Long = 0L
)

sealed interface AgencySyncState {
    data object Idle : AgencySyncState
    data object FetchingTree : AgencySyncState
    data class Downloading(
        val completed: Int,
        val total: Int,
        val latestName: String
    ) : AgencySyncState
    data class Saving(val count: Int) : AgencySyncState
    data class Success(val count: Int, val message: String) : AgencySyncState
    data class Error(val message: String) : AgencySyncState
}

enum class SquadStepStatus {
    PENDING,
    WORKING,
    DONE,
    ERROR
}

data class SquadStep(
    val agentId: String,
    val agentName: String,
    val department: String,
    val status: SquadStepStatus = SquadStepStatus.PENDING,
    val output: String = "",
    val errorMessage: String? = null
)

data class SquadRunState(
    val isActive: Boolean = false,
    val isRouting: Boolean = false,
    val rationale: String = "",
    val steps: List<SquadStep> = emptyList(),
    val errorMessage: String? = null
)

data class SquadRouteResult(
    val agentIds: List<String>,
    val rationale: String
)
