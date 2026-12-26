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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.material.icons.filled.Tune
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
import com.example.data.mcp.AuroraMcpSecrets
import com.example.data.mcp.EssentialMcpPreset
import com.example.data.mcp.McpConfigCodec
import com.example.data.mcp.McpConnectOutcome
import com.example.data.mcp.McpConnectionState
import com.example.data.mcp.McpLoadingMode
import com.example.data.mcp.McpServerRecord
import com.example.data.mcp.McpToolSpec
import com.example.data.mcp.WorkspaceFileEntry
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.engines.AuroraVoiceProfiles
import com.example.data.engines.ClonedVoiceProfile
import com.example.data.engines.VoiceCloneEngine
import com.example.data.engines.VoiceCloneRecorderState
import com.example.data.preferences.UserSettings
import com.example.domain.model.AiProviderSpec
import com.example.domain.model.ConversationSummary
import com.example.domain.model.DeviceTelemetryState
import com.example.domain.model.ExploreTemplate
import com.example.domain.model.PluginItem
import com.example.domain.model.TrendingWorkflow
import com.example.ui.components.AuroraAccessibilityMenu
import com.example.ui.components.MarkdownRichText
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.ReplyColorOptions
import com.example.ui.theme.ReplyFontOptions
import com.example.ui.theme.resolveReplyFontFamily
import com.example.ui.theme.resolveReplyTextColor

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
    val wideLayout = LocalConfiguration.current.screenWidthDp >= 840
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
            .padding(horizontal = if (wideLayout) 36.dp else 24.dp, vertical = if (wideLayout) 28.dp else 18.dp)
            .widthIn(max = if (wideLayout) 1440.dp else 760.dp)
            .padding(bottom = if (wideLayout) 20.dp else 92.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (wideLayout) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Discover AURORA capabilities", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text("Launch curated assistants or let AURORA's background intelligence activate specialized tools directly inside Chat.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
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

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Background intelligence", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    Triple("Universal Workspace", "Contextual", "Monitors multi-step research and exports inside Chat."),
                    Triple("Creative Studio", "Automatic", "Delivers visual renders, diagrams, and creative outputs when ready.")
                ).forEachIndexed { index, item ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(if (wideLayout) 0.48f else 1f),
                        shape = RoundedCornerShape(18.dp),
                        color = ext.surfaceLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(12.dp), color = ext.surfaceHigh) {
                                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                                    Icon(if (index == 0) Icons.Default.Layers else Icons.Default.Image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.first, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Surface(shape = CircleShape, color = ext.surfaceHigh) {
                                        Text(item.second, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                    }
                                }
                                Text(item.third, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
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

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Curated starters", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            Surface(shape = CircleShape, color = ext.surfaceHigh) {
                Text(filtered.size.toString(), style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            filtered.forEach { template ->
                Surface(
                    modifier = Modifier.widthIn(min = 280.dp, max = if (wideLayout) 440.dp else 760.dp).fillMaxWidth(if (wideLayout) 0.48f else 1f),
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

        Text("Popular workflows", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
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
    essentialPresets: List<EssentialMcpPreset> = emptyList(),
    workspaceFiles: List<WorkspaceFileEntry> = emptyList(),
    mcpActionStatus: String? = null,
    searchQuery: String,
    activeCategory: String,
    showMcpDialog: Boolean,
    onSearchChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onTogglePlugin: (String, Boolean) -> Unit,
    onOpenMcpDialog: () -> Unit,
    onCloseMcpDialog: () -> Unit,
    onAddCustomMcp: (String, String, String, McpLoadingMode) -> Unit,
    onConnectPreset: (EssentialMcpPreset, String?, String?) -> Unit = { _, _, _ -> },
    onImportMcpJson: (String) -> Unit = {},
    onExportMcpJson: () -> String = { "{}" },
    onSetMcpLoadingMode: (String, McpLoadingMode) -> Unit = { _, _ -> },
    onOpenWorkspacePreview: () -> Unit = {},
    onClearWorkspace: () -> Unit = {},
    onDismissMcpStatus: () -> Unit = {},
    onTestMcpServer: (String) -> Unit = {},
    onToggleMcpServer: (String, Boolean) -> Unit = { _, _ -> },
    onRemoveMcpServer: (String) -> Unit = {},
    onTryToolPrompt: (String) -> Unit = {}
) {
    val ext = LocalAuroraColors.current
    val wideLayout = LocalConfiguration.current.screenWidthDp >= 840
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showImportJsonDialog by remember { mutableStateOf(false) }
    var showAdvancedIntegrations by remember { mutableStateOf(false) }
    var presetToConfigure by remember { mutableStateOf<EssentialMcpPreset?>(null) }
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
            .padding(horizontal = if (wideLayout) 36.dp else 24.dp, vertical = if (wideLayout) 28.dp else 18.dp)
            .widthIn(max = if (wideLayout) 1440.dp else 760.dp)
            .padding(bottom = if (wideLayout) 20.dp else 92.dp),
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
                    Text("Plugins", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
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
                    "Bring your connected services and tools into one place. Manage integrations and MCP servers here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ext.surfaceLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(12.dp), color = ext.surfaceHigh) {
                    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("AI auto-discovery", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Connected tools are available to AURORA in Chat. External actions still respect your permission checks.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(shape = CircleShape, color = ext.successContainer) {
                    Text("$enabledCount connected", style = MaterialTheme.typography.labelSmall, color = ext.onSuccessContainer, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onOpenMcpDialog,
                shape = CircleShape,
                modifier = Modifier.testTag("add_mcp_server_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Connect MCP Server")
            }
            OutlinedButton(
                onClick = { showImportJsonDialog = true },
                shape = CircleShape,
                modifier = Modifier.testTag("import_mcp_json_button")
            ) {
                Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import mcpServers JSON")
            }
            if (mcpServers.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(onExportMcpJson()))
                    },
                    shape = CircleShape,
                    modifier = Modifier.testTag("export_mcp_json_button")
                ) {
                    Text("Copy JSON Config")
                }
            }
        }

        if (!mcpActionStatus.isNullOrBlank()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = mcpActionStatus,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismissMcpStatus) {
                        Text("Dismiss")
                    }
                }
            }
        }

        TextButton(onClick = { showAdvancedIntegrations = !showAdvancedIntegrations }) {
            Text(if (showAdvancedIntegrations) "Hide advanced integrations" else "Advanced integrations & MCP controls")
        }
        if (showAdvancedIntegrations) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // On-Device Coding Workspace & Creative Agents
            Surface(
                shape = MaterialTheme.shapes.large,
                color = ext.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.SmartToy, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("Make Anything Agent Workspace", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(shape = CircleShape, color = ext.successContainer) {
                            Text(
                                text = "${workspaceFiles.size} file(s)",
                                style = MonoTextStyle.copy(fontSize = 11.sp),
                                color = ext.onSuccessContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        "Dynamic Tool Loading keeps Context7 & Workspace active by default, loading Blender 3D, Playwright, Cloudflare, GitHub, and Slides tools on demand.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (workspaceFiles.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            workspaceFiles.take(8).forEach { file ->
                                Surface(shape = CircleShape, color = ext.surfaceHigh) {
                                    Text(
                                        text = file.path,
                                        style = MonoTextStyle.copy(fontSize = 10.sp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onOpenWorkspacePreview, shape = CircleShape) {
                                Text("Open Preview Studio")
                            }
                            TextButton(onClick = onClearWorkspace) {
                                Text("Clear Workspace", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Coding Agent" to "/code Build an interactive neon synthesizer web app in HTML/JS",
                            "Blender 3D Scene" to "Create an interactive 3D sci-fi crystal observatory scene with PBR lighting and orbit controls",
                            "Cloudflare Worker" to "Write a Cloudflare Worker API with KV caching and edge routing",
                            "Slides Agent" to "/slides Build a 5-slide product launch pitch deck for AURORA OS"
                        ).forEach { (label, prompt) ->
                            Surface(
                                shape = CircleShape,
                                color = ext.surfaceHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { onTryToolPrompt(prompt) }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
    
            // Ready-to-Connect MCP Connectors (1-tap Connect + OAuth Browser Sign-In)
            if (essentialPresets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Ready-to-Connect Services",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Pre-configured MCP apps — press Connect to sign in and start working right away.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val preconfiguredIds = remember { AuroraMcpSecrets.configuredPresetIds() }
                    val hasBackendProxy = remember { AuroraMcpSecrets.hasBackendProxy() }
                    essentialPresets.forEach { preset ->
                        val existing = mcpServers.find {
                            it.id == preset.id || it.name.equals(preset.name, ignoreCase = true)
                        }
                        val isConnected = existing?.status == McpConnectionState.CONNECTED
                        val isConnecting = existing?.status == McpConnectionState.TESTING
                        val isPreconfigured = preset.id in preconfiguredIds
                        val isBackendManaged = preset.id == "preset_github"
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = ext.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(
                                1.dp,
                                if (isConnected) ext.success.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(preset.name, style = MaterialTheme.typography.titleSmall)
                                        val categoryLine = when {
                                            isBackendManaged && hasBackendProxy -> "Repos & PRs · One-Tap Sign-In"
                                            isPreconfigured -> "${preset.categoryLabel} · Pre-configured"
                                            else -> "${preset.categoryLabel} · ${preset.defaultLoadingMode.label}"
                                        }
                                        Text(
                                            categoryLine,
                                            style = MonoTextStyle.copy(fontSize = 10.sp),
                                            color = if (isPreconfigured || (isBackendManaged && hasBackendProxy)) ext.success else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isConnected) {
                                            Surface(shape = CircleShape, color = ext.successContainer) {
                                                Text(
                                                    text = "Connected",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.onSuccessContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                            if (isBackendManaged) {
                                                TextButton(
                                                    onClick = { onRemoveMcpServer(existing.id) },
                                                    modifier = Modifier.testTag("disconnect_preset_${preset.id}")
                                                ) {
                                                    Text("Disconnect", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        } else {
                                            Button(
                                                onClick = { onConnectPreset(preset, null, null) },
                                                enabled = !isConnecting,
                                                shape = CircleShape,
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("connect_preset_${preset.id}")
                                            ) {
                                                Text(
                                                    when {
                                                        isConnecting -> "Connecting..."
                                                        isPreconfigured || !preset.requiresAuth -> "Connect"
                                                        else -> "Connect & Sign In"
                                                    }
                                                )
                                            }
                                        }
                                        if (!isBackendManaged) {
                                            IconButton(
                                                onClick = { presetToConfigure = preset },
                                                modifier = Modifier.testTag("configure_preset_${preset.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Tune,
                                                    contentDescription = "Edit endpoint URL for ${preset.name}",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = preset.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isConnected && preset.starterPrompt.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${existing.tools.size} live tool(s) ready",
                                            style = MonoTextStyle.copy(fontSize = 10.5.sp),
                                            color = ext.success
                                        )
                                        OutlinedButton(
                                            onClick = { onTryToolPrompt(preset.starterPrompt) },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("start_working_${preset.id}")
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Start Working", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                                if (preset.stdioCommandHint.isNotBlank()) {
                                    Text(
                                        text = "Desktop CLI: ${preset.stdioCommandHint}",
                                        style = MonoTextStyle.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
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
                        "Built-in keyless tools active across voice and chat sessions. Tap any action to run it live.",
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
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = ext.surfaceHigh,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable {
                                                val next = if (server.loadingMode == McpLoadingMode.ALWAYS_ON) {
                                                    McpLoadingMode.ON_DEMAND
                                                } else {
                                                    McpLoadingMode.ALWAYS_ON
                                                }
                                                onSetMcpLoadingMode(server.id, next)
                                            }
                                    ) {
                                        Text(
                                            text = "${server.skillPack.label} · ${server.loadingMode.label}",
                                            style = MonoTextStyle.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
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
            val connectedPlugins = filtered.filter { it.enabled }
            val availablePlugins = filtered.filter { !it.enabled }
            Text("Connected (${connectedPlugins.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            connectedPlugins.forEach { plugin -> PluginIntegrationCard(plugin, onTogglePlugin) }
            Text("Available", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            availablePlugins.forEach { plugin -> PluginIntegrationCard(plugin, onTogglePlugin) }
        }
    }
    }

    if (showMcpDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var selectedMode by remember { mutableStateOf(McpLoadingMode.ON_DEMAND) }
        AlertDialog(
            onDismissRequest = onCloseMcpDialog,
            containerColor = ext.surfaceHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Add Custom MCP / API", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Integration Name") },
                        placeholder = { Text("e.g., Cloudflare or Blender Bridge") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Streamable HTTP MCP URL") },
                        placeholder = { Text("https://docs.mcp.cloudflare.com/mcp") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        McpLoadingMode.entries.forEach { mode ->
                            val selected = selectedMode == mode
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary else ext.surfaceContainer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { selectedMode = mode }
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank() && url.isNotBlank()) {
                            onAddCustomMcp(name, url, "", selectedMode)
                        }
                    },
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

    if (showImportJsonDialog) {
        var jsonText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportJsonDialog = false },
            containerColor = ext.surfaceHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Import mcpServers JSON", style = MaterialTheme.typography.headlineMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Paste standard mcpServers JSON (url + headers for remote HTTP, or command/args + bridgeUrl for local desktop servers).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = jsonText,
                        onValueChange = { jsonText = it },
                        placeholder = { Text("{ \"mcpServers\": { ... } }") },
                        textStyle = MonoTextStyle.copy(fontSize = 11.sp),
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { jsonText = McpConfigCodec.sampleTemplateJson }) {
                        Text("Load Example Config")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportMcpJson(jsonText)
                        showImportJsonDialog = false
                    },
                    enabled = jsonText.isNotBlank()
                ) {
                    Text("Import & Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportJsonDialog = false }) { Text("Cancel") }
            }
        )
    }

    presetToConfigure?.let { preset ->
        var bridgeUrl by remember(preset.id) { mutableStateOf(preset.defaultUrl) }
        AlertDialog(
            onDismissRequest = { presetToConfigure = null },
            containerColor = ext.surfaceHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Configure ${preset.name}", style = MaterialTheme.typography.headlineMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(preset.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (preset.stdioCommandHint.isNotBlank()) {
                        Text(
                            "Run via HTTP-to-stdio bridge on host:\n${preset.stdioCommandHint}",
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = bridgeUrl,
                        onValueChange = { bridgeUrl = it },
                        label = { Text(if (preset.isRemoteHttps) "MCP Endpoint URL" else "HTTP Bridge URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConnectPreset(preset, bridgeUrl, null)
                        presetToConfigure = null
                    },
                    enabled = bridgeUrl.isNotBlank()
                ) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { presetToConfigure = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginIntegrationCard(
    plugin: PluginItem,
    onTogglePlugin: (String, Boolean) -> Unit
) {
    val ext = LocalAuroraColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ext.surfaceLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(11.dp), color = ext.surfaceHigh) {
                    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                        Icon(templateIcon(plugin.iconKey), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
                Surface(shape = CircleShape, color = if (plugin.enabled) ext.successContainer else ext.surfaceHigh) {
                    Text(
                        text = if (plugin.enabled) "Connected" else "Available",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (plugin.enabled) ext.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Text(plugin.name, style = MaterialTheme.typography.titleMedium)
            Text(plugin.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (plugin.enabled) "Available to AI in Chat" else "Connect to enable in Chat", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (plugin.enabled) {
                    TextButton(onClick = { onTogglePlugin(plugin.id, false) }) { Text("Disconnect") }
                } else {
                    Button(onClick = { onTogglePlugin(plugin.id, true) }, shape = CircleShape) { Text("Connect") }
                }
            }
        }
    }
}

@Composable
private fun SettingsOverviewCard(
    icon: ImageVector,
    title: String,
    summary: String,
    detail: String,
    onClick: () -> Unit
) {
    val ext = LocalAuroraColors.current
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = ext.surfaceLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = ext.surfaceHigh) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(summary, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open $title", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SettingsOverviewRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open $title", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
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
    onTestNeuralVoice: () -> Unit = {},
    onSetReplyFontFamily: (String) -> Unit = {},
    onSetReplyTextSizeSp: (Float) -> Unit = {},
    onSetReplyTextColorKey: (String) -> Unit = {},
    onSetEmojisEnabled: (Boolean) -> Unit = {},
    clonedVoices: List<ClonedVoiceProfile> = emptyList(),
    voiceCloneRecorderState: VoiceCloneRecorderState = VoiceCloneRecorderState(),
    onStartVoiceCloneRecording: () -> Unit = {},
    onStopVoiceCloneRecordingAndSave: (String) -> Unit = {},
    onCancelVoiceCloneRecording: () -> Unit = {},
    onDeleteClonedVoice: (String) -> Unit = {},
    onPreviewClonedVoice: (ClonedVoiceProfile) -> Unit = {},
    onSetThemePreset: (String) -> Unit = {},
    onOpenThemeStudio: () -> Unit = {}
) {
    val ext = LocalAuroraColors.current
    val wideLayout = LocalConfiguration.current.screenWidthDp >= 840
    val effectiveTab = when (activeTab) { "workspace" -> "data"; "general_settings" -> "general"; else -> activeTab }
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

    if (!wideLayout && activeTab == "overview") {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp).padding(bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsOverviewCard(Icons.Default.Memory, "Intelligence Centre", "Gemini + Groq", "Provider selection, routing, and automatic fallback.", { onSelectTab("router") })
            SettingsOverviewCard(Icons.Default.Memory, "Memory", "Memory Library", "Search and manage what AURORA remembers.", { onSelectTab("data") })
            Surface(shape = RoundedCornerShape(18.dp), color = ext.surfaceLow, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column {
                    SettingsOverviewRow(Icons.Default.GraphicEq, "Voice", settings.selectedVoice.ifBlank { "Default voice" }, { onSelectTab("voice") })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsOverviewRow(Icons.Default.Tune, "Personalisation", settings.responseStyle.replaceFirstChar { it.uppercase() }, { onSelectTab("general") })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsOverviewRow(Icons.Default.Smartphone, "Permissions", "Microphone & files", { onSelectTab("accessibility") })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsOverviewRow(Icons.Default.Layers, "Workspace", "Memory and workspace data", { onSelectTab("data") })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsOverviewRow(Icons.Default.Palette, "Appearance", "Theme Studio", onOpenThemeStudio)
                }
            }
            Text("General  ·  AURORA v2.4", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        return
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
            .padding(horizontal = if (wideLayout) 36.dp else 24.dp, vertical = if (wideLayout) 28.dp else 18.dp)
            .widthIn(max = if (wideLayout) 1440.dp else 760.dp)
            .padding(bottom = if (wideLayout) 20.dp else 92.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Your workspace", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Text("Personalize how AURORA looks, thinks, speaks, and works across your device.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (!wideLayout) {
            TextButton(onClick = { onSelectTab("overview") }) { Text("← Settings overview") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (wideLayout) {
                Column(
                    modifier = Modifier.width(224.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "router" to "Intelligence Centre",
                        "data" to "Memory",
                        "voice" to "Voice",
                        "general" to "Personalisation",
                        "accessibility" to "Permissions",
                        "workspace" to "Workspace",
                        "themes" to "Appearance",
                        "general_settings" to "General"
                    ).forEach { (key, label) ->
                        val selected = activeTab == key
                        val icon = when (key) {
                            "router" -> Icons.Default.Memory
                            "data" -> Icons.Default.Layers
                            "voice" -> Icons.Default.GraphicEq
                            "accessibility" -> Icons.Default.Smartphone
                            "themes" -> Icons.Default.Palette
                            else -> Icons.Default.Tune
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onSelectTab(key) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f) else Color.Transparent,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.Transparent)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(icon, contentDescription = null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Box(Modifier.weight(1f)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = ext.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (effectiveTab) {
                        "themes" -> {
                            Text("Appearance", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Customize the look and atmosphere of your AURORA workspace.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = onOpenThemeStudio, shape = CircleShape) {
                                Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open Theme Studio")
                            }
                        }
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
    
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    
                            Text("Reply Typography & Color", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    
                            val previewFont = remember(settings.replyFontFamily) {
                                resolveReplyFontFamily(settings.replyFontFamily)
                            }
                            val previewColor = resolveReplyTextColor(
                                settings.replyTextColorKey,
                                ext.isDark,
                                MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ext.surfaceLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Live Reply Preview",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    MarkdownRichText(
                                        markdown = if (settings.emojisEnabled) {
                                            "✨ Ready whenever you are! **AURORA** adapts font, size, color & expressive voice tone to every reply. 🚀😊"
                                        } else {
                                            "Ready whenever you are. **AURORA** adapts font, size, color, and voice tone to every reply."
                                        },
                                        textColor = previewColor,
                                        fontFamily = previewFont,
                                        baseFontSizeSp = settings.replyTextSizeSp,
                                        isStreaming = false
                                    )
                                }
                            }
    
                            Text("Reply Font", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ReplyFontOptions.forEach { option ->
                                    val selected = settings.replyFontFamily == option.key
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else ext.surfaceLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onSetReplyFontFamily(option.key) }
                                            .testTag("reply_font_${option.key}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = option.label,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFamily = option.fontFamily,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = option.sampleTag,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
    
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Reply Text Size", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        text = "${settings.replyTextSizeSp.toInt()} sp",
                                        style = MonoTextStyle,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = settings.replyTextSizeSp,
                                    onValueChange = onSetReplyTextSizeSp,
                                    valueRange = 13f..22f,
                                    steps = 8
                                )
                            }
    
                            Text("Reply Text Color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ReplyColorOptions.forEach { option ->
                                    val selected = settings.replyTextColorKey == option.key
                                    val swatchColor = if (ext.isDark) option.darkColor else option.lightColor
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else ext.surfaceLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable { onSetReplyTextColorKey(option.key) }
                                            .testTag("reply_color_${option.key}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor)
                                            )
                                            Text(
                                                text = option.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected color",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
    
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Expressive Emojis in Replies", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "AURORA uses contextual emojis & adapts voice tone to match them.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = settings.emojisEnabled,
                                    onCheckedChange = onSetEmojisEnabled
                                )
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
                            Text("Intelligence Centre · Gemini & Groq", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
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
                            Text("Voice Personalities & Cloning", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Each voice shapes AURORA's personality and reacts dynamically to emojis with expressive pitch, speed & vocal tone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AuroraVoiceProfiles.builtInVoices
                                    .chunked(2)
                                    .forEach { rowVoices ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowVoices.forEach { profile ->
                                                val selected = settings.selectedVoice.equals(profile.id, ignoreCase = true)
                                                Surface(
                                                    shape = MaterialTheme.shapes.medium,
                                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else ext.surfaceLow,
                                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .minimumInteractiveComponentSize()
                                                        .clip(MaterialTheme.shapes.medium)
                                                        .clickable { onSetVoice(profile.id) }
                                                        .testTag("voice_chip_${profile.id.lowercase(Locale.ROOT)}")
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                text = profile.displayName,
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                                maxLines = 1
                                                            )
                                                            Surface(
                                                                shape = CircleShape,
                                                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else ext.surfaceHigh
                                                            ) {
                                                                Text(
                                                                    text = profile.archetype,
                                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                        Text(
                                                            text = profile.toneTag,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = profile.personalityTagline,
                                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                            }
    
                            // Voice Cloning Studio Card
                            var cloneNameInput by remember { mutableStateOf("My Voice") }
                            var micPermissionDeniedNotice by remember { mutableStateOf(false) }
                            val recordPermissionLauncher = rememberLauncherForActivityResult(
                                ActivityResultContracts.RequestPermission()
                            ) { granted ->
                                micPermissionDeniedNotice = !granted
                                if (granted) {
                                    onStartVoiceCloneRecording()
                                }
                            }
    
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = ext.surfaceLow,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (voiceCloneRecorderState.isRecording) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_cloning_studio_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.RecordVoiceOver,
                                            contentDescription = "Voice cloning studio",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Voice Cloning Studio", style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "Record your voice once so AURORA can learn your pitch & tone and speak like you.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
    
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = ext.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "\"${VoiceCloneEngine.CALIBRATION_PHRASE}\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
    
                                    OutlinedTextField(
                                        value = cloneNameInput,
                                        onValueChange = { cloneNameInput = it },
                                        label = { Text("Voice Clone Name") },
                                        singleLine = true,
                                        enabled = !voiceCloneRecorderState.isRecording && !voiceCloneRecorderState.isProcessing,
                                        modifier = Modifier.fillMaxWidth()
                                    )
    
                                    if (voiceCloneRecorderState.isRecording) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = voiceCloneRecorderState.statusMessage,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = String.format(Locale.US, "%.1fs", voiceCloneRecorderState.elapsedSeconds),
                                                    style = MonoTextStyle,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            LinearProgressIndicator(
                                                progress = { voiceCloneRecorderState.audioLevel.coerceIn(0f, 1f) },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = voiceCloneRecorderState.errorMessage ?: voiceCloneRecorderState.statusMessage,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (voiceCloneRecorderState.errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
    
                                    if (micPermissionDeniedNotice) {
                                        Text(
                                            text = "Microphone permission is required to record your voice sample.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
    
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (!voiceCloneRecorderState.isRecording) {
                                            Button(
                                                onClick = {
                                                    val granted = ContextCompat.checkSelfPermission(
                                                        context,
                                                        Manifest.permission.RECORD_AUDIO
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (granted) {
                                                        micPermissionDeniedNotice = false
                                                        onStartVoiceCloneRecording()
                                                    } else {
                                                        recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    }
                                                },
                                                enabled = !voiceCloneRecorderState.isProcessing,
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("start_voice_clone_button")
                                            ) {
                                                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (voiceCloneRecorderState.isProcessing) "Analyzing Voice..." else "Record Voice Sample")
                                            }
                                        } else {
                                            Button(
                                                onClick = { onStopVoiceCloneRecordingAndSave(cloneNameInput) },
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("save_voice_clone_button")
                                            ) {
                                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Stop & Save Clone")
                                            }
                                            OutlinedButton(
                                                onClick = onCancelVoiceCloneRecording,
                                                shape = CircleShape,
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text("Cancel")
                                            }
                                        }
                                    }
    
                                    if (clonedVoices.isNotEmpty()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        Text("Saved Cloned Voices", style = MaterialTheme.typography.labelLarge)
                                        clonedVoices.forEach { clone ->
                                            val isActive = settings.selectedVoice == clone.preferenceToken
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else ext.surfaceContainer,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { onSetVoice(clone.preferenceToken) }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = if (isActive) "${clone.name} · Active" else clone.name,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = "${clone.estimatedPitchHz.toInt()} Hz · ${String.format(Locale.US, "%.1fs", clone.durationSec)} sample",
                                                            style = MonoTextStyle.copy(fontSize = 11.sp),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        IconButton(onClick = { onPreviewClonedVoice(clone) }) {
                                                            Icon(
                                                                imageVector = Icons.Default.PlayArrow,
                                                                contentDescription = "Play recorded sample for ${clone.name}"
                                                            )
                                                        }
                                                        IconButton(onClick = {
                                                            onSetVoice(clone.preferenceToken)
                                                            onTestNeuralVoice()
                                                        }) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                                                contentDescription = "Speak as ${clone.name}",
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                        IconButton(onClick = { onDeleteClonedVoice(clone.id) }) {
                                                            Icon(
                                                                imageVector = Icons.Default.DeleteOutline,
                                                                contentDescription = "Delete cloned voice ${clone.name}",
                                                                tint = MaterialTheme.colorScheme.error
                                                            )
                                                        }
                                                    }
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
                                    Text(
                                        "Choose AURORA in Android's voice-assistant settings. If your phone supports a system wake phrase for third-party assistants, enable it there. AURORA does not keep the microphone secretly active or install a custom hotword model.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
