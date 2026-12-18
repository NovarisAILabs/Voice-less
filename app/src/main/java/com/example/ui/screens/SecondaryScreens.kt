package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.core.content.IntentCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.testTag
import com.example.data.engines.KokoroInstallPhase
import com.example.data.engines.KokoroVoiceStatus
import com.example.data.mcp.McpConnectionState
import com.example.data.mcp.McpServerRecord
import com.example.data.mcp.McpToolSpec
import java.util.Locale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.UserSettings
import com.example.domain.model.AiProviderSpec
import com.example.domain.model.ConversationSummary
import com.example.domain.model.DeviceTelemetryState
import com.example.domain.model.ExploreTemplate
import com.example.domain.model.PluginItem
import com.example.domain.model.TrendingWorkflow
import com.example.ui.components.AuroraAccessibilityMenu
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    templates: List<ExploreTemplate>,
    trending: List<TrendingWorkflow>,
    searchQuery: String,
    activeCategory: String,
    onSearchChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onTryInChat: (String) -> Unit
) {
    val ext = LocalAuroraColors.current
    val categories = listOf("All", "Research & Learning", "Coding & Dev", "Slides & Decks", "Data & Sheets", "Creative Visuals", "Productivity")

    val filtered = remember(templates, searchQuery, activeCategory) {
        val q = searchQuery.trim().lowercase()
        templates.filter { t ->
            (activeCategory == "All" || t.category == activeCategory) &&
                (q.isEmpty() || t.title.lowercase().contains(q) || t.description.lowercase().contains(q))
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Explore AURORA", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(
                "Launch multi-model workflows, interactive study decks, financial charts, and split-screen canvas templates in one tap.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search templates, prompts, or workflows...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                val active = activeCategory == cat
                Surface(
                    shape = CircleShape,
                    color = if (active) MaterialTheme.colorScheme.primary else ext.surfaceContainer,
                    border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { onCategoryChange(cat) }
                ) {
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (searchQuery.trim().isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = ext.surfaceHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onTryInChat("Search the live web for: ${searchQuery.trim()}") }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Search Live Web for \"${searchQuery.trim()}\"", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Run DuckDuckGo & Wikipedia lookup grounded by Gemini 4", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Launch live web search", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
        }

        Text("Featured smart templates", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            filtered.forEach { template ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = ext.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = MaterialTheme.shapes.small, color = ext.surfaceHigh) {
                                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                                    Icon(templateIcon(template.iconKey), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(
                                    text = template.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(template.title, style = MaterialTheme.typography.titleMedium)
                        Text(template.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Button(onClick = { onTryInChat(template.prompt) }, shape = CircleShape) {
                                Text("Try in Chat")
                            }
                        }
                    }
                }
            }
        }

        Text("Trending workflows", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            trending.forEach { wf ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.surfaceLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onTryInChat(wf.prompt) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(wf.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(wf.tag, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PluginsScreen(
    plugins: List<PluginItem>,
    mcpServers: List<McpServerRecord> = emptyList(),
    builtInTools: List<McpToolSpec> = emptyList(),
    searchQuery: String,
    activeCategory: String,
    showMcpDialog: Boolean,
    onSearchChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onTogglePlugin: (String, Boolean) -> Unit,
    onOpenMcpDialog: () -> Unit,
    onCloseMcpDialog: () -> Unit,
    onAddCustomMcp: (String, String) -> Unit,
    onTestMcpServer: (String) -> Unit = {},
    onToggleMcpServer: (String, Boolean) -> Unit = { _, _ -> },
    onRemoveMcpServer: (String) -> Unit = {},
    onTryToolPrompt: (String) -> Unit = {}
) {
    val ext = LocalAuroraColors.current
    val tabs = listOf("All", "Connected", "Research & Web", "Productivity", "Developer", "Media")
    val enabledCount = plugins.count { it.enabled } +
        mcpServers.count { it.enabled && it.status == McpConnectionState.CONNECTED }

    val filtered = remember(plugins, searchQuery, activeCategory) {
        val q = searchQuery.trim().lowercase()
        plugins.filter { p ->
            val catMatch = when (activeCategory) {
                "All" -> true
                "Connected" -> p.enabled
                else -> p.category == activeCategory
            }
            val qMatch = q.isEmpty() || p.name.lowercase().contains(q) || p.description.lowercase().contains(q)
            catMatch && qMatch
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Plugins & Tools", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Surface(shape = CircleShape, color = ext.successContainer) {
                        Text(
                            text = "$enabledCount Active",
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = ext.onSuccessContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    "Connect MCP-compatible tools, live web search, code sandboxes, and Android device actions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Button(
            onClick = onOpenMcpDialog,
            shape = CircleShape,
            modifier = Modifier.testTag("add_mcp_server_button")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Connect MCP Server")
        }

        // Quick 1-Tap Jarvis Runtime Tools
        Surface(
            shape = MaterialTheme.shapes.large,
            color = ext.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Live Assistant Tools", style = MaterialTheme.typography.titleMedium)
                    Surface(shape = CircleShape, color = ext.successContainer) {
                        Text(
                            text = "${builtInTools.size.coerceAtLeast(7)} Ready",
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = ext.onSuccessContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    "Built-in keyless tools active in every voice and chat session. Tap any action to run it live.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "System Diagnostics" to "Run full system diagnostics right now",
                        "Live Weather" to "What is the live weather in Lagos right now?",
                        "World Time" to "What time is it in Tokyo and London right now?",
                        "BTC Quote" to "What is the current live price of BTC?",
                        "Flashlight" to "Toggle my flashlight",
                        "Call Reminder" to "Call me in 5 minutes to check my tasks"
                    ).forEach { (label, prompt) ->
                        Surface(
                            shape = CircleShape,
                            color = ext.surfaceHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { onTryToolPrompt(prompt) }
                                .testTag("try_tool_${label.lowercase(Locale.ROOT).replace(' ', '_')}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // Connected Remote MCP Servers (live JSON-RPC 2.0 Streamable HTTP)
        if (mcpServers.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Remote MCP Servers",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                mcpServers.forEach { server ->
                    val statusColor = when (server.status) {
                        McpConnectionState.CONNECTED -> ext.success
                        McpConnectionState.TESTING -> MaterialTheme.colorScheme.primary
                        McpConnectionState.ERROR -> MaterialTheme.colorScheme.error
                        McpConnectionState.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val statusText = when (server.status) {
                        McpConnectionState.CONNECTED -> "Connected · ${server.tools.size} tools · ${server.latencyMs}ms"
                        McpConnectionState.TESTING -> "Connecting..."
                        McpConnectionState.ERROR -> "Offline"
                        McpConnectionState.IDLE -> "Idle"
                    }
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = ext.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(server.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        server.endpointUrl,
                                        style = MonoTextStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = server.enabled,
                                    onCheckedChange = { onToggleMcpServer(server.id, it) }
                                )
                            }
                            Text(
                                text = server.lastError?.let { "$statusText · $it" } ?: statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor
                            )
                            if (server.tools.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    server.tools.take(8).forEach { tool ->
                                        Surface(
                                            shape = CircleShape,
                                            color = ext.surfaceHigh
                                        ) {
                                            Text(
                                                text = tool.name,
                                                style = MonoTextStyle.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(
                                    onClick = { onTestMcpServer(server.id) },
                                    modifier = Modifier.testTag("test_mcp_${server.id}")
                                ) {
                                    Text("Test & Refresh")
                                }
                                TextButton(
                                    onClick = { onRemoveMcpServer(server.id) },
                                    modifier = Modifier.testTag("remove_mcp_${server.id}")
                                ) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Filter plugins...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEach { tab ->
                val active = activeCategory == tab
                Surface(
                    shape = CircleShape,
                    color = if (active) MaterialTheme.colorScheme.primary else ext.surfaceContainer,
                    border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { onCategoryChange(tab) }
                ) {
                    Text(
                        text = tab,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            filtered.forEach { plugin ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = ext.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = MaterialTheme.shapes.small, color = ext.surfaceHigh) {
                                Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                                    Icon(templateIcon(plugin.iconKey), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                            }
                            Surface(shape = CircleShape, color = ext.surfaceHigh) {
                                Text(
                                    text = plugin.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(plugin.name, style = MaterialTheme.typography.titleMedium)
                        Text(plugin.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (plugin.enabled) "Connected" else "Disabled",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (plugin.enabled) ext.success else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Switch(
                                checked = plugin.enabled,
                                onCheckedChange = { onTogglePlugin(plugin.id, plugin.enabled) }
                            )
                        }
                    }
                }
            }
        }
    }
    }

    if (showMcpDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onCloseMcpDialog,
            containerColor = ext.surfaceHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Add Custom MCP / API", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Integration Name") },
                        placeholder = { Text("e.g., Linear Issue Tracker") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("MCP Server / Worker URL") },
                        placeholder = { Text("https://mcp.novaris.ai/linear") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { if (name.isNotBlank() && url.isNotBlank()) onAddCustomMcp(name, url) },
                    enabled = name.isNotBlank() && url.isNotBlank()
                ) {
                    Text("Connect Tool")
                }
            },
            dismissButton = {
                TextButton(onClick = onCloseMcpDialog) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    telemetry: DeviceTelemetryState,
    activeTab: String,
    providers: List<AiProviderSpec>,
    conversations: List<ConversationSummary>,
    onSelectTab: (String) -> Unit,
    onSetThemeMode: (String) -> Unit,
    onSetResponseStyle: (String) -> Unit,
    onSetRoutingStrategy: (String) -> Unit,
    onToggleProvider: (String) -> Unit,
    onMoveProvider: (Int, Int) -> Unit,
    onSetVoice: (String) -> Unit,
    onSetSpeechSpeed: (Float) -> Unit,
    onSetAutoRead: (Boolean) -> Unit,
    onSetScreenContext: (Boolean) -> Unit,
    onSetWakeHaptics: (Boolean) -> Unit,
    onSetSavedMemories: (Boolean) -> Unit,
    onSetLargeText: (Boolean) -> Unit,
    onSetHighContrast: (Boolean) -> Unit,
    onSetQuickOverlayNotif: (Boolean) -> Unit,
    onExecuteDeviceAction: (String, String) -> Unit,
    onLaunchOverlayTest: () -> Unit,
    onOpenOverlayAccessibility: () -> Unit,
    onOpenAssistantSystemSettings: () -> Unit,
    onOpenSystemAccessibilitySettings: () -> Unit,
    onClearHistory: () -> Unit,
    userEmail: String = "",
    isGuest: Boolean = false,
    onSignOut: () -> Unit = {},
    onGuestSignIn: () -> Unit = {},
    kokoroStatus: KokoroVoiceStatus = KokoroVoiceStatus(),
    onDownloadKokoroVoice: () -> Unit = {},
    onRemoveKokoroVoice: () -> Unit = {},
    onTestNeuralVoice: () -> Unit = {}
) {
    val ext = LocalAuroraColors.current
    val clipboard = LocalClipboardManager.current
    var exportNotice by remember { mutableStateOf("") }
    val context = LocalContext.current
    val ringtonePrefs = remember(context) {
        context.getSharedPreferences("aurora_reminder_audio", Context.MODE_PRIVATE)
    }
    var selectedReminderTone by remember {
        mutableStateOf(ringtonePrefs.getString("ringtone_uri", null))
    }
    val ringtonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = result.data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            selectedReminderTone = picked?.toString()
            ringtonePrefs.edit().putString("ringtone_uri", selectedReminderTone).apply()
        }
    }
    val selectedToneName = remember(selectedReminderTone) {
        val uri = selectedReminderTone?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }
            .getOrNull() ?: "Device default alarm"
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "Configure appearance, Intelligence Router providers, Android Assistant overlay, Accessibility controls, and workspace data.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "general" to "General & Appearance",
                "accessibility" to "Accessibility & Controls",
                "router" to "Intelligence Router",
                "voice" to "Voice & Android",
                "data" to "Data & Privacy"
            ).forEach { (key, label) ->
                val selected = activeTab == key
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) ext.surfaceHigh else ext.surfaceContainer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelectTab(key) }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = ext.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (activeTab) {
                    "general" -> {
                        Text("General & Appearance", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("Theme Mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(ext.surfaceHigh)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (mode, label) ->
                                val selected = settings.themeMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(MaterialTheme.shapes.small)
                                        .background(if (selected) ext.surfaceLowest else Color.Transparent)
                                        .clickable { onSetThemeMode(mode) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Text("Default Response Style", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("concise" to "Concise", "balanced" to "Balanced", "detailed" to "Detailed").forEach { (key, label) ->
                                val selected = settings.responseStyle == key
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) MaterialTheme.colorScheme.primary else ext.surfaceLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable { onSetResponseStyle(key) }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    "accessibility" -> {
                        AuroraAccessibilityMenu(
                            settings = settings,
                            telemetry = telemetry,
                            onExecuteCommand = onExecuteDeviceAction,
                            onToggleLargeText = onSetLargeText,
                            onToggleHighContrast = onSetHighContrast,
                            onToggleAutoRead = onSetAutoRead,
                            onToggleWakeHaptics = onSetWakeHaptics,
                            onToggleQuickOverlayNotif = onSetQuickOverlayNotif,
                            onOpenAssistantSettings = onOpenAssistantSystemSettings,
                            onOpenSystemAccessibilitySettings = onOpenSystemAccessibilitySettings,
                            onTriggerVoiceWake = onLaunchOverlayTest,
                            darkGlassStyle = false
                        )
                    }

                    "router" -> {
                        Text("Intelligence Router & Providers", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("smart" to "Auto-Route Smart", "latency" to "Fastest Latency", "reasoning" to "Deep Reasoning").forEach { (key, label) ->
                                val selected = settings.routingStrategy == key
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) MaterialTheme.colorScheme.primary else ext.surfaceLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable { onSetRoutingStrategy(key) }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        providers.forEachIndexed { idx, provider ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = ext.surfaceLow,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(provider.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Text(provider.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { onMoveProvider(idx, -1) }, enabled = idx > 0) {
                                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move ${provider.label} up")
                                        }
                                        IconButton(onClick = { onMoveProvider(idx, 1) }, enabled = idx < providers.lastIndex) {
                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move ${provider.label} down")
                                        }
                                        Switch(checked = provider.enabled, onCheckedChange = { onToggleProvider(provider.id) })
                                    }
                                }
                            }
                        }
                    }

                    "voice" -> {
                        Text("Voice & Android Assistant Mode", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Nova" to "Warm · Bella", "Orion" to "Deep · Adam", "Lyra" to "Bright · Sky", "Atlas" to "Crisp · George")
                                .chunked(2)
                                .forEach { rowVoices ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowVoices.forEach { (voice, tone) ->
                                            val selected = settings.selectedVoice == voice
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else ext.surfaceLow,
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .minimumInteractiveComponentSize()
                                                    .clip(MaterialTheme.shapes.medium)
                                                    .clickable { onSetVoice(voice) }
                                                    .testTag("voice_chip_${voice.lowercase(Locale.ROOT)}")
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp)) {
                                                    Text(voice, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                                    Text(tone, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                        }

                        // Kokoro / Sherpa-ONNX Neural Voice Setup Card
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.surfaceLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(
                                1.dp,
                                if (kokoroStatus.isInstalled) ext.success.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("kokoro_voice_setup_card")
                        ) {
                            val formatMb: (Long) -> String = { bytes ->
                                String.format(Locale.US, "%.0f MB", bytes / (1024.0 * 1024.0))
                            }
                            val statusLabel = when (kokoroStatus.phase) {
                                KokoroInstallPhase.INSTALLED -> "Installed"
                                KokoroInstallPhase.DOWNLOADING_ARCHIVE -> "Downloading"
                                KokoroInstallPhase.EXTRACTING_MODEL -> "Extracting"
                                KokoroInstallPhase.DOWNLOADING_LEXICON -> "Lexicon"
                                KokoroInstallPhase.ERROR -> "Error"
                                KokoroInstallPhase.NOT_INSTALLED -> "Not Installed"
                            }
                            val badgeColor = when (kokoroStatus.phase) {
                                KokoroInstallPhase.INSTALLED -> ext.success
                                KokoroInstallPhase.ERROR -> MaterialTheme.colorScheme.error
                                KokoroInstallPhase.DOWNLOADING_ARCHIVE,
                                KokoroInstallPhase.EXTRACTING_MODEL,
                                KokoroInstallPhase.DOWNLOADING_LEXICON -> MaterialTheme.colorScheme.primary
                                KokoroInstallPhase.NOT_INSTALLED -> MaterialTheme.colorScheme.onSurfaceVariant
                            }

                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.GraphicEq,
                                            contentDescription = "Kokoro neural voice",
                                            tint = badgeColor
                                        )
                                        Text(
                                            text = "Neural Voice (Kokoro · Sherpa-ONNX)",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = badgeColor.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = when {
                                                    kokoroStatus.isInstalled -> Icons.Default.CheckCircle
                                                    kokoroStatus.phase == KokoroInstallPhase.ERROR -> Icons.Default.ErrorOutline
                                                    else -> Icons.Default.CloudDownload
                                                },
                                                contentDescription = null,
                                                tint = badgeColor,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = statusLabel,
                                                style = MonoTextStyle,
                                                color = badgeColor
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = kokoroStatus.statusMessage,
                                    style = MaterialTheme.typography.bodyMedium
                                )

                                Text(
                                    text = buildString {
                                        append("Download: ~${formatMb(kokoroStatus.estimatedDownloadBytes)}")
                                        append(" · Required free space: ~${formatMb(kokoroStatus.requiredFreeBytes)}")
                                        if (kokoroStatus.availableFreeBytes > 0L) {
                                            append(" · Available: ${formatMb(kokoroStatus.availableFreeBytes)}")
                                        }
                                        if (kokoroStatus.isInstalled && kokoroStatus.installedSizeBytes > 0L) {
                                            append(" · On disk: ${formatMb(kokoroStatus.installedSizeBytes)}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (kokoroStatus.isBusy) {
                                    val safeProgress = if (kokoroStatus.progress.isFinite()) {
                                        kokoroStatus.progress.coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        LinearProgressIndicator(
                                            progress = { safeProgress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("kokoro_progress_bar")
                                        )
                                        val pct = (safeProgress * 100f).toInt().coerceIn(0, 100)
                                        val detail = if (kokoroStatus.phase == KokoroInstallPhase.DOWNLOADING_ARCHIVE) {
                                            "$pct% · ${formatMb(kokoroStatus.downloadedBytes)} / ${formatMb(kokoroStatus.totalBytes)}"
                                        } else {
                                            "$pct% · Finalizing offline voice files..."
                                        }
                                        Text(
                                            text = detail,
                                            style = MonoTextStyle,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                kokoroStatus.errorMessage?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!kokoroStatus.isInstalled) {
                                        Button(
                                            onClick = onDownloadKokoroVoice,
                                            enabled = !kokoroStatus.isBusy,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("kokoro_download_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CloudDownload,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = when {
                                                    kokoroStatus.isBusy -> "Setting up Neural Voice..."
                                                    kokoroStatus.downloadedBytes > 0L -> "Resume Download"
                                                    kokoroStatus.phase == KokoroInstallPhase.ERROR -> "Retry Download (~330 MB)"
                                                    else -> "Download Neural Voice (~330 MB)"
                                                },
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = onTestNeuralVoice,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("kokoro_test_fallback_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Test Device Voice", style = MaterialTheme.typography.labelLarge)
                                        }
                                    } else {
                                        Button(
                                            onClick = onTestNeuralVoice,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("kokoro_test_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Test Voice", style = MaterialTheme.typography.labelLarge)
                                        }
                                        OutlinedButton(
                                            onClick = onRemoveKokoroVoice,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("kokoro_remove_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Remove Model", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }

                                Text(
                                    text = "Kokoro runs offline for chat responses, Ambient Voice, and scheduled reminder calls. Android TextToSpeech is used strictly as a fallback when neural voice is unavailable.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Reminder ringtone", style = MaterialTheme.typography.titleMedium)
                            Text(
                                selectedToneName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(onClick = {
                                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose AURORA reminder ringtone")
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                        putExtra(
                                            RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                            selectedReminderTone?.let(Uri::parse)
                                                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                        )
                                    }
                                    ringtonePicker.launch(intent)
                                }) { Text("Choose ringtone") }
                                TextButton(onClick = {
                                    selectedReminderTone = null
                                    ringtonePrefs.edit().remove("ringtone_uri").apply()
                                }) { Text("Reset") }
                            }
                            Text(
                                "Used when an AURORA reminder rings. Choose any alarm tone installed on your phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Speech Speed", style = MaterialTheme.typography.labelLarge)
                                Text(String.format("%.2fx", settings.speechSpeed), style = MonoTextStyle, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(
                                value = settings.speechSpeed,
                                onValueChange = onSetSpeechSpeed,
                                valueRange = 0.75f..1.5f
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto-read responses", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = settings.autoReadResponses, onCheckedChange = onSetAutoRead)
                        }

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.surfaceLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Android Default Assistant", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(onClick = onLaunchOverlayTest, shape = CircleShape) {
                                        Text("Launch System Overlay", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(onClick = onOpenOverlayAccessibility, shape = CircleShape) {
                                        Text("Open Overlay Accessibility", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                OutlinedButton(onClick = onOpenAssistantSystemSettings, shape = CircleShape) {
                                    Text("Set as Default Assistant", style = MaterialTheme.typography.labelSmall)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Screen Context", style = MaterialTheme.typography.bodyMedium)
                                    Checkbox(checked = settings.screenContextEnabled, onCheckedChange = onSetScreenContext)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Wake Haptics", style = MaterialTheme.typography.bodyMedium)
                                    Checkbox(checked = settings.wakeHapticsEnabled, onCheckedChange = onSetWakeHaptics)
                                }
                            }
                        }
                    }

                    "data" -> {
                        Text("Data, Memory & Privacy", style = MaterialTheme.typography.headlineMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Saved Workspace Memories", style = MaterialTheme.typography.labelLarge)
                                Text("Allow AURORA to recall preferences across threads.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = settings.savedMemoriesEnabled, onCheckedChange = onSetSavedMemories)
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val array = JSONArray()
                                    conversations.forEach { convo ->
                                        array.put(
                                            JSONObject()
                                                .put("id", convo.id)
                                                .put("title", convo.title)
                                        )
                                    }
                                    clipboard.setText(AnnotatedString(array.toString(2)))
                                    exportNotice = "Exported JSON to clipboard"
                                },
                                shape = CircleShape
                            ) {
                                Text("Export JSON", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    val md = conversations.joinToString("\n") { "- **${it.title}** (${it.groupLabel})" }
                                    clipboard.setText(AnnotatedString(md))
                                    exportNotice = "Exported Markdown to clipboard"
                                },
                                shape = CircleShape
                            ) {
                                Text("Export Markdown", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (exportNotice.isNotEmpty()) {
                            Text(exportNotice, style = MaterialTheme.typography.labelSmall, color = ext.success)
                        }

                        Button(
                            onClick = onClearHistory,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Text("Clear conversation history")
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isGuest) "Guest Mode" else "Google Account",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = if (isGuest) "Local session only · Sign in to sync" else userEmail.ifBlank { "Signed in via Google" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isGuest) {
                                Button(onClick = onGuestSignIn, shape = CircleShape) {
                                    Text("Sign in with Google", style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                OutlinedButton(onClick = onSignOut, shape = CircleShape) {
                                    Text("Sign out", style = MaterialTheme.typography.labelSmall)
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

private fun templateIcon(key: String): ImageVector = when (key) {
    "layers" -> Icons.Default.Layers
    "bar_chart" -> Icons.Default.BarChart
    "presentation" -> Icons.Default.Slideshow
    "image" -> Icons.Default.Image
    "cpu" -> Icons.Default.Memory
    "globe" -> Icons.Default.Public
    "terminal" -> Icons.Default.Terminal
    "folder" -> Icons.Default.Folder
    "bot" -> Icons.Default.SmartToy
    "smartphone" -> Icons.Default.Smartphone
    "plug" -> Icons.Default.Extension
    else -> Icons.Default.Description
}
