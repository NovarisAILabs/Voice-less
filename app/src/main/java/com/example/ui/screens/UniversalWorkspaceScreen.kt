package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.AuroraUniversalWorkgroundPreview
import com.example.AuroraWorkgroundIntent
import com.example.domain.model.CanvasArtifact
import com.example.domain.model.ConversationSummary
import com.example.domain.model.PluginItem
import com.example.domain.model.AgencyAgent
import com.example.data.remote.FirestoreMemory
import com.example.data.mcp.WorkspaceFileEntry
import com.example.assistant.AuroraCapability
import com.example.domain.model.DeviceTelemetryState
import com.example.domain.model.GenerativeBlock
import com.example.domain.model.RouteInfo
import com.example.domain.model.SourceItem
import com.example.ui.components.GenerativeBlockView
import com.example.ui.components.AuroraInAppBrowserDialog
import com.example.ui.components.MarkdownRichText
import com.example.ui.components.ResearchImageGallery

/**
 * Live/result surface for work executed by the existing chat and AI pipeline.
 * It renders the same markdown and structured output blocks as Chat; it does not
 * create a second execution engine or fabricate preview data.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UniversalWorkspaceScreen(
    taskPrompt: String,
    liveResponse: String,
    thinkingLabel: String,
    isWorking: Boolean,
    onBackToChat: () -> Unit,
    block: GenerativeBlock? = null,
    telemetry: DeviceTelemetryState = DeviceTelemetryState(),
    onOpenArtifact: (CanvasArtifact) -> Unit = {},
    onFollowUpPrompt: (String) -> Unit = {},
    onSpeakText: (String) -> Unit = {},
    onExecuteDeviceAction: (String, String) -> Unit = { _, _ -> },
    onRefreshLiveCards: () -> Unit = {},
    routeInfo: RouteInfo? = null,
    sources: List<SourceItem> = emptyList(),
    followups: List<String> = emptyList(),
    onOpenSource: (String) -> Unit = {},
    conversations: List<ConversationSummary> = emptyList(),
    memories: List<FirestoreMemory> = emptyList(),
    plugins: List<PluginItem> = emptyList(),
    agents: List<AgencyAgent> = emptyList(),
    workspaceFiles: List<WorkspaceFileEntry> = emptyList(),
    phoneCapabilities: List<AuroraCapability> = emptyList(),
    onRefreshCapabilities: () -> Unit = {},
    onOpenConversation: (ConversationSummary) -> Unit = {}
) {
    var inAppSourceUrl by remember { mutableStateOf<String?>(null) }
    if (AuroraWorkgroundIntent.matches(taskPrompt)) {
        AuroraUniversalWorkgroundPreview(taskPrompt = taskPrompt, onExit = onBackToChat)
    } else {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (isWorking) "AURORA is working" else "Your workspace",
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(if (isWorking) "Live view · work continues in the background" else "Completed task · ready to review",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = onBackToChat) { Text("Back to chat") }
        }

        Card(modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Your request", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(taskPrompt.ifBlank { "Task" }, style = MaterialTheme.typography.bodyLarge)
                if (isWorking) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(thinkingLabel.ifBlank { "Processing your request and preparing the result…" },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isWorking) "Live output" else "Result",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                routeInfo?.let { route ->
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)) {
                        Text("${route.label} · ${route.modelName}", modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                if (liveResponse.isBlank()) {
                    Text(if (isWorking) "AURORA has started. Live output will appear here as it arrives."
                        else "The task finished without a text preview. Return to chat to see any generated artifact or attachment.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    MarkdownRichText(markdown = liveResponse, modifier = Modifier.fillMaxWidth(), isStreaming = isWorking)
                }
                if (!isWorking && sources.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sources.forEach { source ->
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable(enabled = source.url.startsWith("https://", ignoreCase = true)) { inAppSourceUrl = source.url }) {
                                Text("${source.domain}: ${source.title}", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
                if (!isWorking && sources.isNotEmpty()) {
                    ResearchImageGallery(sources = sources)
                }
                if (!isWorking && block != null) {
                    GenerativeBlockView(
                        block = block,
                        telemetry = telemetry,
                        onOpenArtifact = onOpenArtifact,
                        onFollowUpPrompt = onFollowUpPrompt,
                        onSpeakText = onSpeakText,
                        onExecuteDeviceAction = onExecuteDeviceAction,
                        onRefreshLiveCards = onRefreshLiveCards
                    )
                }
                if (!isWorking && followups.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        followups.forEach { question ->
                            androidx.compose.material3.OutlinedButton(onClick = { onFollowUpPrompt(question) }) { Text(question, maxLines = 2) }
                        }
                    }
                }
            }
        }

        WorkspaceResourceHub(
            conversations = conversations,
            memories = memories,
            plugins = plugins,
            agents = agents,
            workspaceFiles = workspaceFiles,
            phoneCapabilities = phoneCapabilities,
            onRefreshCapabilities = onRefreshCapabilities,
            onOpenConversation = onOpenConversation
        )

        Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
            Text(if (isWorking) "You can leave this view; AURORA keeps working in the chat pipeline. Reopen the workspace to follow the live output."
                else "Your work is complete. Generated previews and interactive artifacts remain available here and in the conversation.",
                modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
    }
    inAppSourceUrl?.let { url ->
        AuroraInAppBrowserDialog(url = url, onDismiss = { inAppSourceUrl = null })
    }
}


@Composable
private fun WorkspaceResourceHub(
    conversations: List<ConversationSummary>,
    memories: List<FirestoreMemory>,
    plugins: List<PluginItem>,
    agents: List<AgencyAgent>,
    workspaceFiles: List<WorkspaceFileEntry>,
    phoneCapabilities: List<AuroraCapability>,
    onRefreshCapabilities: () -> Unit,
    onOpenConversation: (ConversationSummary) -> Unit
) {
    var expandedSection by remember { mutableStateOf("recent") }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Workspace resources", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Your existing conversations, saved context, connected tools, agents and coding files — gathered in one place.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ResourceSection(
                title = "Phone & app capabilities",
                count = phoneCapabilities.size,
                expanded = expandedSection == "capabilities",
                onToggle = {
                    expandedSection = if (expandedSection == "capabilities") "" else "capabilities"
                    if (expandedSection == "capabilities") onRefreshCapabilities()
                }
            ) {
                if (phoneCapabilities.isEmpty()) {
                    ResourceEmptyState("No capabilities discovered yet. Refresh to scan Android actions, launchable apps and connected tools.")
                } else {
                    Text(
                        "${phoneCapabilities.count { it.source.name == "ANDROID_SYSTEM" }} Android actions · " +
                            "${phoneCapabilities.count { it.source.name == "INSTALLED_APP" }} installed apps · " +
                            "${phoneCapabilities.count { it.source.name == "MCP_SERVER" }} connected tools",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    phoneCapabilities.take(12).forEach { capability ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(capability.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "${capability.provider} · ${if (capability.requiresApproval) "approval required" else "local action"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(onClick = onRefreshCapabilities) { Text("Refresh capabilities") }
                }
            }
            ResourceSection(
                title = "Recent conversations",
                count = conversations.size,
                expanded = expandedSection == "recent",
                onToggle = { expandedSection = if (expandedSection == "recent") "" else "recent" }
            ) {
                if (conversations.isEmpty()) {
                    ResourceEmptyState("No synced conversations yet.")
                } else {
                    conversations.take(5).forEach { conversation ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenConversation(conversation) }.padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(conversation.title.ifBlank { "Untitled conversation" }, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                Text(conversation.groupLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (conversation.pinned) Text("Pinned", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            ResourceSection(
                title = "Saved memory",
                count = memories.size,
                expanded = expandedSection == "memory",
                onToggle = { expandedSection = if (expandedSection == "memory") "" else "memory" }
            ) {
                if (memories.isEmpty()) ResourceEmptyState("No saved memories available.")
                else memories.take(5).forEach { memory ->
                    Text("•  ${memory.text}", style = MaterialTheme.typography.bodySmall, maxLines = 3)
                }
            }
            ResourceSection(
                title = "Connected plugins",
                count = plugins.size,
                expanded = expandedSection == "plugins",
                onToggle = { expandedSection = if (expandedSection == "plugins") "" else "plugins" }
            ) {
                if (plugins.isEmpty()) ResourceEmptyState("No plugins available.")
                else plugins.take(8).forEach { plugin ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(plugin.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(if (plugin.enabled) "Enabled" else "Off", style = MaterialTheme.typography.labelSmall,
                            color = if (plugin.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            ResourceSection(
                title = "Agent team",
                count = agents.size,
                expanded = expandedSection == "agents",
                onToggle = { expandedSection = if (expandedSection == "agents") "" else "agents" }
            ) {
                if (agents.isEmpty()) ResourceEmptyState("Agent directory is empty or not synced.")
                else agents.take(8).forEach { agent ->
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(agent.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(agent.department, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            ResourceSection(
                title = "Coding workspace files",
                count = workspaceFiles.size,
                expanded = expandedSection == "files",
                onToggle = { expandedSection = if (expandedSection == "files") "" else "files" }
            ) {
                if (workspaceFiles.isEmpty()) ResourceEmptyState("No project files in the local coding workspace yet.")
                else workspaceFiles.take(10).forEach { file ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(file.path, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(formatWorkspaceBytes(file.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResourceSection(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text("$count  ${if (expanded) "−" else "+"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (expanded) content()
    }
}

@Composable
private fun ResourceEmptyState(message: String) {
    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun formatWorkspaceBytes(bytes: Long): String = when {
    bytes < 1024 -> "${bytes} B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "${bytes / (1024 * 1024)} MB"
}
