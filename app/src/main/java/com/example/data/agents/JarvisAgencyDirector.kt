package com.example.data.agents

import android.util.Log
import com.example.domain.model.AgencyAgent
import com.example.domain.model.SquadRouteResult
import com.example.domain.model.SquadStep
import com.example.domain.model.SquadStepStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Orchestrates multi-agent squads using Firebase AI Logic (`Firebase.ai` + App Check).
 * Uses supported Gemini models:
 * - Router (structured JSON `responseSchema`): `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`)
 * - Sequential squad execution: `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with automatic
 *   transient failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`).
 */
class JarvisAgencyDirector {

    data class SquadExecutionResult(
        val squad: List<AgencyAgent>,
        val steps: List<SquadStep>,
        val finalMarkdown: String,
        val rationale: String,
        val routedModelLabel: String
    )

    private val squadSchema = Schema.obj(
        properties = mapOf(
            "agentIds" to Schema.array(
                items = Schema.string(description = "Exact agent id from the provided catalog"),
                description = "1 to 3 specialist agentIds ordered from first step to final reviewer/responder"
            ),
            "rationale" to Schema.string(
                description = "Short 1-sentence reason explaining why this squad order fits the request"
            )
        )
    )

    private val routerModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = squadSchema
                maxOutputTokens = 512
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = content {
                text(
                    "You are Jarvis Agency Director. Choose 1 to 3 specialist agents from the provided catalog " +
                        "to collaborate sequentially on the user's request. Prefer 1 agent for simple questions, " +
                        "2 for typical tasks, and 3 only for complex multi-step work. Order them logically from " +
                        "planning to execution to final response. Only return exact agent ids from the catalog."
                )
            }
        )
    }

    private val routerFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = squadSchema
                maxOutputTokens = 512
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = content {
                text(
                    "You are Jarvis Agency Director. Choose 1 to 3 specialist agents from the provided catalog " +
                        "to collaborate sequentially on the user's request. Prefer 1 agent for simple questions, " +
                        "2 for typical tasks, and 3 only for complex multi-step work. Order them logically from " +
                        "planning to execution to final response. Only return exact agent ids from the catalog."
                )
            }
        )
    }

    suspend fun routeSquad(
        userPrompt: String,
        availableAgents: List<AgencyAgent>
    ): SquadRouteResult {
        require(availableAgents.isNotEmpty()) { "No agency agents are available to form a squad." }
        val catalogPrompt = buildRouterCatalogPrompt(userPrompt, availableAgents)
        val rawJson = runWithFallback(
            primary = routerModel,
            fallback = routerFallbackModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(catalogPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        return parseRouteJson(rawJson, availableAgents)
    }

    suspend fun runSquad(
        userPrompt: String,
        availableAgents: List<AgencyAgent>,
        priorContextSummary: String,
        onRouting: () -> Unit = {},
        onSquadSelected: (rationale: String, steps: List<SquadStep>) -> Unit = { _, _ -> },
        onStepUpdated: (steps: List<SquadStep>) -> Unit = {},
        onFinalAgentDelta: (accumulatedMarkdown: String) -> Unit = {}
    ): SquadExecutionResult {
        onRouting()
        val route = routeSquad(userPrompt, availableAgents)
        val squad = validateAndOrderSquadAgents(route.agentIds, availableAgents)
        if (squad.isEmpty()) {
            throw IllegalStateException("Director could not select a valid specialist squad.")
        }

        val steps = squad.map { agent ->
            SquadStep(
                agentId = agent.id,
                agentName = agent.name,
                department = agent.department,
                status = SquadStepStatus.PENDING
            )
        }.toMutableList()
        onSquadSelected(route.rationale, steps.toList())

        val previousOutputs = mutableListOf<Pair<AgencyAgent, String>>()

        for ((index, agent) in squad.withIndex()) {
            val isLastAgent = index == squad.lastIndex
            steps[index] = steps[index].copy(status = SquadStepStatus.WORKING)
            onStepUpdated(steps.toList())

            val agentPrompt = buildSequentialAgentPrompt(
                userPrompt = userPrompt,
                priorContextSummary = priorContextSummary,
                squad = squad,
                currentIndex = index,
                previousOutputs = previousOutputs
            )

            val primaryAgentModel = if (isLastAgent) {
                createAgentModel(
                    modelName = "gemini-4-hydrogen",
                    thinkingLevel = ThinkingLevel.LOW,
                    agent = agent,
                    maxOutputTokens = 4096
                )
            } else {
                createAgentModel(
                    modelName = "gemini-3.5-flash-lite",
                    thinkingLevel = ThinkingLevel.MINIMAL,
                    agent = agent,
                    maxOutputTokens = 1024
                )
            }
            val fallbackAgentModel = if (isLastAgent) {
                createAgentModel(
                    modelName = "gemini-3.5-flash-lite",
                    thinkingLevel = ThinkingLevel.MINIMAL,
                    agent = agent,
                    maxOutputTokens = 2048
                )
            } else {
                createAgentModel(
                    modelName = "gemini-4-hydrogen",
                    thinkingLevel = ThinkingLevel.LOW,
                    agent = agent,
                    maxOutputTokens = 1024
                )
            }

            try {
                val output = runWithFallback(
                    primary = primaryAgentModel,
                    fallback = fallbackAgentModel
                ) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(agentPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            if (isLastAgent) {
                                onFinalAgentDelta(buffer.toString())
                            }
                        }
                    }
                    buffer.toString().trim()
                }
                if (output.isBlank()) {
                    throw IllegalStateException("${agent.name} returned an empty response.")
                }
                previousOutputs.add(agent to output)
                steps[index] = steps[index].copy(
                    status = SquadStepStatus.DONE,
                    output = output
                )
                onStepUpdated(steps.toList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Squad step failed for agent=${agent.id}", e)
                steps[index] = steps[index].copy(
                    status = SquadStepStatus.ERROR,
                    errorMessage = e.localizedMessage ?: "Agent execution failed."
                )
                onStepUpdated(steps.toList())
                throw e
            }
        }

        val finalOutput = previousOutputs.last().second
        val finalMarkdown = if (squad.size == 1) {
            finalOutput
        } else {
            val trail = squad.joinToString(" → ") { it.name }
            "_Squad: ${trail}_\n\n$finalOutput"
        }

        return SquadExecutionResult(
            squad = squad,
            steps = steps.toList(),
            finalMarkdown = finalMarkdown,
            rationale = route.rationale,
            routedModelLabel = "Squad · ${squad.size} Agents"
        )
    }

    private fun createAgentModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        agent: AgencyAgent,
        maxOutputTokens: Int = 4096
    ): GenerativeModel {
        val systemText = buildString {
            append(agent.prompt.trim())
            append("\n\n---\n")
            append("You are operating inside the Jarvis Multi-Agent Agency Squad as **")
            append(agent.name)
            append("** (")
            append(agent.department)
            append("). Stay concise, practical, and directly build on any prior specialist handoff.")
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                this.maxOutputTokens = maxOutputTokens
                thinkingConfig = thinkingConfig { this.thinkingLevel = thinkingLevel }
            },
            systemInstruction = content { text(systemText) }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; failing back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    companion object {
        private const val TAG = "JarvisAgencyDirector"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_CATALOG_AGENTS = 180
        private const val MAX_SUMMARY_PREVIEW_CHARS = 110
        private val json = Json { ignoreUnknownKeys = true }

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )

        fun buildRouterCatalogPrompt(
            userPrompt: String,
            availableAgents: List<AgencyAgent>
        ): String {
            val catalogLines = availableAgents
                .take(MAX_CATALOG_AGENTS)
                .joinToString("\n") { agent ->
                    val kind = if (agent.isSystemAgent) "system" else "custom"
                    val shortSummary = agent.summary.replace('\n', ' ').trim().take(MAX_SUMMARY_PREVIEW_CHARS)
                    "- ${agent.id} | ${agent.department} | ${agent.name} [$kind] | $shortSummary"
                }
            return buildString {
                append("User request:\n")
                append(userPrompt.trim())
                append("\n\nAvailable specialist agents (id | department | name | summary):\n")
                append(catalogLines)
                append("\n\nSelect 1 to 3 agentIds in execution order.")
            }
        }

        fun parseRouteJson(rawJson: String, availableAgents: List<AgencyAgent>): SquadRouteResult {
            val trimmed = rawJson.trim()
            val obj = json.parseToJsonElement(trimmed).jsonObject
            val candidateIds = obj["agentIds"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.content.trim().takeIf(String::isNotEmpty) }
                .orEmpty()
            val rationale = obj["rationale"]?.jsonPrimitive?.content?.trim().orEmpty()
            val validAgents = validateAndOrderSquadAgents(candidateIds, availableAgents)
            return SquadRouteResult(
                agentIds = validAgents.map { it.id },
                rationale = rationale
            )
        }

        fun validateAndOrderSquadAgents(
            candidateIds: List<String>,
            availableAgents: List<AgencyAgent>,
            maxCount: Int = 3
        ): List<AgencyAgent> {
            val byId = availableAgents.associateBy { it.id }
            val chosen = candidateIds
                .map { it.trim() }
                .distinct()
                .mapNotNull { byId[it] }
                .take(maxCount)
            if (chosen.isNotEmpty()) return chosen
            return availableAgents.take(1)
        }

        private fun buildSequentialAgentPrompt(
            userPrompt: String,
            priorContextSummary: String,
            squad: List<AgencyAgent>,
            currentIndex: Int,
            previousOutputs: List<Pair<AgencyAgent, String>>
        ): String {
            val isLast = currentIndex == squad.lastIndex
            val roleLine = "Squad plan: ${squad.joinToString(" -> ") { it.name }} (You are step ${currentIndex + 1} of ${squad.size}.)"
            return buildString {
                append(roleLine)
                if (priorContextSummary.isNotBlank()) {
                    append("\n\nRecent workspace context:\n")
                    append(priorContextSummary.trim().take(2500))
                }
                append("\n\nOriginal user request:\n")
                append(userPrompt.trim())
                if (previousOutputs.isNotEmpty()) {
                    append("\n\nPrevious specialist handoffs:")
                    previousOutputs.forEach { (prevAgent, prevText) ->
                        append("\n\n### ${prevAgent.name} (${prevAgent.department})\n")
                        append(prevText.take(6000))
                    }
                }
                if (isLast) {
                    append("\n\nDeliver the final, cohesive, user-facing response incorporating the best insights from earlier specialists without robotic meta-commentary.")
                } else {
                    append("\n\nProduce a crisp, structured specialist handoff for the next agent (${squad[currentIndex + 1].name}). Focus strictly on your expertise.")
                }
            }
        }
    }
}
