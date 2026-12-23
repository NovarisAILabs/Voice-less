package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.CanvasArtifact
import com.example.domain.model.DeviceTelemetryState
import com.example.domain.model.GenerativeBlock
import com.example.ui.components.GenerativeBlockView
import com.example.ui.components.MarkdownRichText

/**
 * Live/result surface for work executed by the existing chat and AI pipeline.
 * It renders the same markdown and structured output blocks as Chat; it does not
 * create a second execution engine or fabricate preview data.
 */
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
    onRefreshLiveCards: () -> Unit = {}
) {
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
                if (liveResponse.isBlank()) {
                    Text(if (isWorking) "AURORA has started. Live output will appear here as it arrives."
                        else "The task finished without a text preview. Return to chat to see any generated artifact or attachment.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    MarkdownRichText(markdown = liveResponse, modifier = Modifier.fillMaxWidth(), isStreaming = isWorking)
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
            }
        }

        Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
            Text(if (isWorking) "You can leave this view; AURORA keeps working in the chat pipeline. Reopen the workspace to follow the live output."
                else "Your work is complete. Generated previews and interactive artifacts remain available here and in the conversation.",
                modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
