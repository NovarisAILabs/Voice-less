package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.domain.model.AgencyAgent
import com.example.domain.model.AgencySyncState
import com.example.domain.model.SquadRunState
import com.example.domain.model.SquadStep
import com.example.domain.model.SquadStepStatus
import com.example.ui.theme.LocalAuroraColors

@Composable
fun AgencyToolbarStrip(
    agentCount: Int,
    squadModeEnabled: Boolean,
    syncState: AgencySyncState,
    onOpenDirectory: () -> Unit,
    onToggleSquadMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAuroraColors.current
    val isSyncing = syncState is AgencySyncState.FetchingTree ||
        syncState is AgencySyncState.Downloading ||
        syncState is AgencySyncState.Saving

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = false,
            onClick = onOpenDirectory,
            modifier = Modifier.testTag("open_agent_directory_chip"),
            label = {
                val labelText = if (agentCount > 0) "Agents ($agentCount)" else "Agent Directory"
                Text(labelText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            leadingIcon = {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = "Open Agent Directory",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        )

        FilterChip(
            selected = squadModeEnabled && agentCount > 0,
            onClick = onToggleSquadMode,
            modifier = Modifier.testTag("toggle_squad_mode_chip"),
            label = {
                Text(
                    if (squadModeEnabled) "Squad Mode: ON" else "Squad Mode: OFF",
                    maxLines = 1
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "Toggle Squad Mode",
                    modifier = Modifier.size(16.dp)
                )
            }
        )

        if (syncState is AgencySyncState.Downloading) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ext.surfaceHigh
            ) {
                Text(
                    text = "Syncing ${syncState.completed}/${syncState.total}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun SquadProgressBar(
    squadState: SquadRunState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!squadState.isActive) return
    val ext = LocalAuroraColors.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val isRunning = squadState.isRouting || squadState.steps.any {
        it.status == SquadStepStatus.PENDING || it.status == SquadStepStatus.WORKING
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("squad_progress_bar"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ext.surfaceLow),
        border = BorderStroke(
            width = 1.dp,
            color = if (squadState.errorMessage != null) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else if (squadState.errorMessage != null) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Squad error",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Squad complete",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = when {
                            squadState.isRouting -> "Jarvis Director routing specialist squad..."
                            squadState.errorMessage != null -> "Squad interrupted"
                            isRunning -> "Active Agency Squad"
                            else -> "Squad Completed"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (squadState.steps.isNotEmpty()) {
                        IconButton(
                            onClick = { expanded = !expanded },
                            modifier = Modifier.testTag("squad_expand_button")
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (expanded) "Hide squad handoffs" else "Show squad handoffs"
                            )
                        }
                    }
                    if (!isRunning) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("squad_dismiss_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss squad progress"
                            )
                        }
                    }
                }
            }

            if (squadState.steps.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    squadState.steps.forEachIndexed { idx, step ->
                        SquadStepPill(step = step)
                        if (idx < squadState.steps.lastIndex) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded && squadState.steps.isNotEmpty(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (squadState.rationale.isNotBlank()) {
                        Text(
                            text = squadState.rationale,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    squadState.steps.forEach { step ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ext.surfaceHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${step.agentName} · ${step.department}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val detailText = when {
                                    step.errorMessage != null -> step.errorMessage
                                    step.output.isNotBlank() -> step.output.take(400) +
                                        if (step.output.length > 400) "…" else ""
                                    step.status == SquadStepStatus.WORKING -> "Working on specialist step..."
                                    else -> "Waiting for previous specialist handoff."
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = detailText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            squadState.errorMessage?.let { err ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun SquadStepPill(step: SquadStep) {
    val containerColor = when (step.status) {
        SquadStepStatus.WORKING -> MaterialTheme.colorScheme.primaryContainer
        SquadStepStatus.DONE -> MaterialTheme.colorScheme.secondaryContainer
        SquadStepStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
        SquadStepStatus.PENDING -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when (step.status) {
        SquadStepStatus.WORKING -> MaterialTheme.colorScheme.onPrimaryContainer
        SquadStepStatus.DONE -> MaterialTheme.colorScheme.onSecondaryContainer
        SquadStepStatus.ERROR -> MaterialTheme.colorScheme.onErrorContainer
        SquadStepStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (step.status) {
                SquadStepStatus.WORKING -> CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.8.dp,
                    color = contentColor
                )
                SquadStepStatus.DONE -> Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Done",
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
                SquadStepStatus.ERROR -> Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = "Error",
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
                SquadStepStatus.PENDING -> Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(contentColor.copy(alpha = 0.45f))
                )
            }
            Text(
                text = step.agentName,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = if (step.status == SquadStepStatus.WORKING) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentDirectorySheet(
    agents: List<AgencyAgent>,
    currentUserId: String?,
    syncState: AgencySyncState,
    onSyncAgents: () -> Unit,
    onDismissSyncStatus: () -> Unit,
    onCreateCustomAgent: (name: String, department: String, summary: String, prompt: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    onDeleteCustomAgent: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = LocalAuroraColors.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterMode by rememberSaveable { mutableStateOf("all") } // all, system, custom
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var expandedAgentId by remember { mutableStateOf<String?>(null) }

    val isSyncing = syncState is AgencySyncState.FetchingTree ||
        syncState is AgencySyncState.Downloading ||
        syncState is AgencySyncState.Saving

    val filteredAgents = remember(agents, searchQuery, filterMode) {
        val q = searchQuery.trim().lowercase()
        agents.filter { agent ->
            val matchesFilter = when (filterMode) {
                "system" -> agent.isSystemAgent
                "custom" -> !agent.isSystemAgent
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                agent.name.lowercase().contains(q) ||
                agent.department.lowercase().contains(q) ||
                agent.summary.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    val groupedByDepartment = remember(filteredAgents) {
        filteredAgents.groupBy { it.department }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    val systemCount = remember(agents) { agents.count { it.isSystemAgent } }
    val customCount = remember(agents) { agents.count { !it.isSystemAgent } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("agent_directory_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Agent Directory",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$systemCount system · $customCount custom",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_agent_directory_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Agent Directory"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSyncAgents,
                    enabled = !isSyncing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sync_agency_agents_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sync Agency Agents", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                FilledTonalButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("open_create_custom_agent_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Custom")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            SyncStatusBanner(syncState = syncState, onDismiss = onDismissSyncStatus)

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search agents or departments...") },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agent_directory_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterMode == "all",
                    onClick = { filterMode = "all" },
                    label = { Text("All (${agents.size})") },
                    modifier = Modifier.testTag("agent_filter_all")
                )
                FilterChip(
                    selected = filterMode == "system",
                    onClick = { filterMode = "system" },
                    label = { Text("System ($systemCount)") },
                    modifier = Modifier.testTag("agent_filter_system")
                )
                FilterChip(
                    selected = filterMode == "custom",
                    onClick = { filterMode = "custom" },
                    label = { Text("Custom ($customCount)") },
                    modifier = Modifier.testTag("agent_filter_custom")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (currentUserId == null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        text = "Sign in with Google from Settings to sync the GitHub agency catalog and create custom Firestore agents.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            if (groupedByDepartment.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (agents.isEmpty()) "No agents loaded yet" else "No matching agents",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (agents.isEmpty()) {
                                "Tap \"Sync Agency Agents\" to import specialists or create your own custom agent."
                            } else {
                                "Try clearing your search or changing the filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groupedByDepartment.forEach { (department, deptAgents) ->
                        item(key = "dept_$department") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = department,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${deptAgents.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        items(deptAgents, key = { it.id }) { agent ->
                            val isExpanded = expandedAgentId == agent.id
                            val canDelete = !agent.isSystemAgent &&
                                currentUserId != null &&
                                agent.createdBy == currentUserId

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedAgentId = if (isExpanded) null else agent.id
                                    }
                                    .testTag("agent_card_${agent.id}"),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = ext.surfaceLow)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (agent.isSystemAgent) {
                                                    Icons.Default.AutoAwesome
                                                } else {
                                                    Icons.Default.Person
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = agent.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (agent.isSystemAgent) {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.tertiaryContainer
                                                }
                                            ) {
                                                Text(
                                                    text = if (agent.isSystemAgent) "System" else "Custom",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (agent.isSystemAgent) {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onTertiaryContainer
                                                    },
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        if (canDelete) {
                                            IconButton(
                                                onClick = { onDeleteCustomAgent(agent.id) },
                                                modifier = Modifier.testTag("delete_agent_${agent.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Delete custom agent ${agent.name}",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = agent.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    AnimatedVisibility(visible = isExpanded) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = ext.surfaceHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp)
                                        ) {
                                            Text(
                                                text = agent.prompt.take(1500) +
                                                    if (agent.prompt.length > 1500) "\n…" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCustomAgentDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { name, department, summary, prompt, onDone ->
                onCreateCustomAgent(name, department, summary, prompt) { ok, err ->
                    if (ok) showCreateDialog = false
                    onDone(ok, err)
                }
            }
        )
    }
}

@Composable
private fun SyncStatusBanner(
    syncState: AgencySyncState,
    onDismiss: () -> Unit
) {
    when (syncState) {
        AgencySyncState.Idle -> Unit
        AgencySyncState.FetchingTree -> {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Text(
                    text = "Fetching msitarzewski/agency-agents repository tree...",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        is AgencySyncState.Downloading -> {
            val fraction = if (syncState.total > 0) {
                (syncState.completed.toFloat() / syncState.total.toFloat()).coerceIn(0f, 1f)
            } else 0f
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Text(
                    text = "Downloading ${syncState.completed}/${syncState.total}: ${syncState.latestName}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        is AgencySyncState.Saving -> {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Text(
                    text = "Batch-saving ${syncState.count} agents to Firestore...",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        is AgencySyncState.Success -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = syncState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss sync status",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        is AgencySyncState.Error -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = syncState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss sync error",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CreateCustomAgentDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, department: String, summary: String, prompt: String, onDone: (Boolean, String?) -> Unit) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var department by rememberSaveable { mutableStateOf("Custom") }
    var summary by rememberSaveable { mutableStateOf("") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSaving) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("create_custom_agent_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Create Custom Agent",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Saved to your Firestore agents collection and automatically available to Jarvis Squad Director.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(120)
                        errorText = null
                    },
                    label = { Text("Agent Name") },
                    placeholder = { Text("e.g., Android Compose Architect") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_agent_name_input")
                )

                OutlinedTextField(
                    value = department,
                    onValueChange = { department = it.take(80) },
                    label = { Text("Department") },
                    placeholder = { Text("e.g., Engineering, Product, Marketing") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_agent_department_input")
                )

                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it.take(250) },
                    label = { Text("Summary (optional)") },
                    placeholder = { Text("Auto-filled from first 250 chars of prompt") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_agent_summary_input")
                )

                OutlinedTextField(
                    value = prompt,
                    onValueChange = {
                        prompt = it.take(30_000)
                        errorText = null
                    },
                    label = { Text("System Prompt") },
                    placeholder = { Text("Define role, expertise, constraints, and output style...") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_agent_prompt_input")
                )

                errorText?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("cancel_custom_agent_button")
                    ) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (name.trim().isEmpty() || prompt.trim().isEmpty()) {
                                errorText = "Agent name and system prompt are required."
                                return@Button
                            }
                            isSaving = true
                            errorText = null
                            onSave(name, department, summary, prompt) { ok, err ->
                                isSaving = false
                                if (!ok) errorText = err ?: "Could not save agent."
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("save_custom_agent_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Save Agent")
                    }
                }
            }
        }
    }
}
