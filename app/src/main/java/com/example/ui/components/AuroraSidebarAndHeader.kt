package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.FirestoreMemory
import com.example.domain.model.AiProviderSpec
import com.example.domain.model.ConversationSummary
import com.example.domain.model.WorkspaceView
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle

@Composable
fun AuroraTopHeader(
    activeView: WorkspaceView,
    selectedProviderLabel: String,
    showMenuButton: Boolean,
    showMemoryPill: Boolean,
    hasArtifact: Boolean,
    isDarkTheme: Boolean,
    onOpenMenu: () -> Unit,
    onOpenMemoryDialog: () -> Unit,
    onDismissMemoryPill: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenAccessibility: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onToggleCanvas: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val ext = LocalAuroraColors.current
    val title = when (activeView) {
        WorkspaceView.CHAT -> "Chat"
        WorkspaceView.UNIVERSAL -> "Universal Workspace"
        WorkspaceView.EXPLORE -> "Explore"
        WorkspaceView.PLUGINS -> "Plugins"
        WorkspaceView.SETTINGS -> "Settings"
        WorkspaceView.THEMES -> "Theme Studio"
        WorkspaceView.LEARNING -> "Learning"
        WorkspaceView.AUDIO_OVERVIEW -> "Audio Overview"
    }

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(if (showMenuButton) 56.dp else 64.dp)
                    .padding(horizontal = if (showMenuButton) 16.dp else 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (showMenuButton) {
                        IconButton(
                            onClick = onOpenMenu,
                            modifier = Modifier.testTag("sidebar_open_button")
                        ) {
                            Icon(Icons.Default.Menu, contentDescription = "Open sidebar")
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }
                    Icon(Icons.Default.AutoAwesome, contentDescription = "AURORA", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeView == WorkspaceView.CHAT) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = ext.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(ext.success)
                            )
                            Text(
                                text = selectedProviderLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (showMemoryPill && !showMenuButton) {
                        Surface(
                            shape = CircleShape,
                            color = ext.successContainer.copy(alpha = 0.75f),
                            border = BorderStroke(1.dp, ext.success.copy(alpha = 0.35f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 8.dp, end = 2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable(onClick = onOpenMemoryDialog)
                                        .padding(vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.BookmarkAdded, contentDescription = "Memory updated", tint = ext.onSuccessContainer, modifier = Modifier.size(14.dp))
                                    Text("Memory", style = MaterialTheme.typography.labelSmall, color = ext.onSuccessContainer)
                                }
                                IconButton(onClick = onDismissMemoryPill) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss memory notice", tint = ext.onSuccessContainer, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenBrowser,
                        modifier = Modifier.testTag("aurora_browser_button")
                    ) {
                        Icon(
                            Icons.Default.Public,
                            contentDescription = "Open AURORA Browser",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    // System Overlay Mode Button
                    if (!showMenuButton) Surface(
                        shape = CircleShape,
                        color = ext.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .testTag("overlay_mode_button")
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(onClick = onOpenOverlay)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = "Invoke AURORA System Overlay", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                            Text("Overlay", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (!showMenuButton) IconButton(
                        onClick = onOpenAccessibility,
                        modifier = Modifier.testTag("header_accessibility_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessibilityNew,
                            contentDescription = "Open AURORA Accessibility Menu",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (hasArtifact && !showMenuButton) {
                        IconButton(
                            onClick = onToggleCanvas,
                            modifier = Modifier.testTag("toggle_canvas_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ViewSidebar, contentDescription = "Toggle Canvas Drawer", tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    if (!showMenuButton) IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle light and dark theme"
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
fun AuroraMobileBottomDock(
    activeView: WorkspaceView,
    onSelectView: (WorkspaceView) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        Triple(WorkspaceView.CHAT, Icons.Default.ChatBubbleOutline, "Chat"),
        Triple(WorkspaceView.EXPLORE, Icons.Default.Explore, "Explore"),
        Triple(WorkspaceView.PLUGINS, Icons.Default.Extension, "Plugins"),
        Triple(WorkspaceView.THEMES, Icons.Default.Palette, "Theme"),
        Triple(WorkspaceView.SETTINGS, Icons.Default.Settings, "Settings")
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(66.dp),
        shape = RoundedCornerShape(34.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items.forEach { (view, icon, label) ->
                val selected = activeView == view
                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .clickable { onSelectView(view) },
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AuroraSidebarContent(
    activeView: WorkspaceView,
    selectedProviderId: String,
    providers: List<AiProviderSpec>,
    activePluginCount: Int,
    conversations: List<ConversationSummary>,
    historySearchQuery: String,
    onHistorySearchChange: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectProvider: (String) -> Unit,
    onSelectView: (WorkspaceView) -> Unit,
    onLaunchStudio: (String) -> Unit,
    onOpenConversation: (ConversationSummary) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    userDisplayName: String = "Personal Workspace",
    userInitials: String = "AU",
    isGuest: Boolean = false,
    onGuestSignIn: () -> Unit = {},
    onCloseSidebar: (() -> Unit)? = null
) {
    val ext = LocalAuroraColors.current
    var modelMenuExpanded by remember { mutableStateOf(false) }
    val selectedSpec = providers.find { it.id == selectedProviderId } ?: providers.firstOrNull()

    Column(
        modifier = Modifier
            .width(264.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f))
            .statusBarsPadding()
    ) {
        // Brand Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
                }
                Column {
                    Text("AURORA", style = MaterialTheme.typography.titleMedium)
                    Text("v2.4 · Novaris AI Labs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (onCloseSidebar != null) {
                IconButton(onClick = onCloseSidebar) {
                    Icon(Icons.Default.Close, contentDescription = "Close sidebar")
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // New Chat + Model Switcher
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onNewChat,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("new_chat_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("New chat", style = MaterialTheme.typography.labelLarge)
            }

            Box {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { modelMenuExpanded = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text(selectedSpec?.label ?: "Auto-Route", style = MaterialTheme.typography.labelLarge)
                        }
                        Icon(Icons.Default.UnfoldMore, contentDescription = "Select AI provider", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }

                DropdownMenu(
                    expanded = modelMenuExpanded,
                    onDismissRequest = { modelMenuExpanded = false }
                ) {
                    providers.forEach { provider ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(provider.label, style = MaterialTheme.typography.labelLarge)
                                    Spacer(Modifier.width(16.dp))
                                    Text(provider.modelName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            onClick = {
                                onSelectProvider(provider.id)
                                modelMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // Primary Navigation
        Column(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            SidebarNavRow("Chat", Icons.Default.ChatBubbleOutline, activeView == WorkspaceView.CHAT, onClick = { onSelectView(WorkspaceView.CHAT) })
            SidebarNavRow("Explore", Icons.Default.Explore, activeView == WorkspaceView.EXPLORE, onClick = { onSelectView(WorkspaceView.EXPLORE) })
            SidebarNavRow("Theme Studio", Icons.Default.AutoAwesome, activeView == WorkspaceView.THEMES, onClick = { onSelectView(WorkspaceView.THEMES) })
            SidebarNavRow("Learning", Icons.Default.School, activeView == WorkspaceView.LEARNING, onClick = { onSelectView(WorkspaceView.LEARNING) })
            SidebarNavRow("Audio Overview", Icons.Default.BarChart, activeView == WorkspaceView.AUDIO_OVERVIEW, onClick = { onSelectView(WorkspaceView.AUDIO_OVERVIEW) })
            SidebarNavRow(
                label = "Plugins",
                icon = Icons.Default.Extension,
                selected = activeView == WorkspaceView.PLUGINS,
                badge = activePluginCount.toString(),
                onClick = { onSelectView(WorkspaceView.PLUGINS) }
            )
        }

        // Workspace Studios
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Workspace studios", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioShortcutButton("Slides", Icons.Default.Slideshow, MaterialTheme.colorScheme.primary, Modifier.weight(1f)) {
                    onLaunchStudio("Draft a 5-slide pitch deck outline")
                }
                StudioShortcutButton("Sheets", Icons.Default.TableChart, ext.success, Modifier.weight(1f)) {
                    onLaunchStudio("Compare Q1–Q4 revenue trends with a chart")
                }
                StudioShortcutButton("Studio", Icons.Default.Image, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f)) {
                    onLaunchStudio("/imagine Architectural studio concepts")
                }
            }
        }

        // History Search
        OutlinedTextField(
            value = historySearchQuery,
            onValueChange = onHistorySearchChange,
            placeholder = { Text("Search history...", style = MaterialTheme.typography.labelLarge) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(8.dp))

        // History List
        val filtered = remember(conversations, historySearchQuery) {
            val q = historySearchQuery.trim().lowercase()
            if (q.isEmpty()) conversations else conversations.filter { it.title.lowercase().contains(q) }
        }
        val grouped = remember(filtered) {
            val order = listOf("Pinned", "Today", "Yesterday", "Previous 7 days")
            order.mapNotNull { group ->
                val list = if (group == "Pinned") filtered.filter { it.pinned } else filtered.filter { !it.pinned && it.groupLabel == group }
                if (list.isEmpty()) null else group to list
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (grouped.isEmpty()) {
                item {
                    Text(
                        text = "No matching threads.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            } else {
                grouped.forEach { (group, items) ->
                    item(key = "hdr_$group") {
                        Text(
                            text = group,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    items(items, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onOpenConversation(item) }
                                .padding(start = 8.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = historyIcon(item.iconKey),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onTogglePin(item.id, item.pinned) }) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = if (item.pinned) "Unpin conversation" else "Pin conversation",
                                    tint = if (item.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            IconButton(onClick = { onDeleteConversation(item.id) }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete conversation",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Sidebar Footer
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SidebarNavRow(
                label = "Settings",
                icon = Icons.Default.Settings,
                selected = activeView == WorkspaceView.SETTINGS,
                onClick = { onSelectView(WorkspaceView.SETTINGS) }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable {
                        if (isGuest) onGuestSignIn() else onSelectView(WorkspaceView.SETTINGS)
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(userInitials, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(userDisplayName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (isGuest) {
                        Text(
                            text = "Local only · Tap to sign in",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarNavRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badge: String? = null,
    onClick: () -> Unit
) {
    val ext = LocalAuroraColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) ext.surfaceHigh else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (badge != null) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
                    Text(
                        text = badge,
                        style = MonoTextStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioShortcutButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ext = LocalAuroraColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = ext.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
            .height(54.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

private fun historyIcon(key: String): ImageVector = when (key) {
    "layers" -> Icons.Default.Layers
    "bar_chart" -> Icons.Default.BarChart
    "presentation" -> Icons.Default.Slideshow
    "image" -> Icons.Default.Image
    "navigation" -> Icons.Default.Navigation
    else -> Icons.Default.ChatBubbleOutline
}

@Composable
fun WorkspaceMemoryDialog(
    memories: List<FirestoreMemory>,
    onDismiss: () -> Unit,
    onSave: (String?, String) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    val filtered = remember(memories, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) memories else memories.filter { it.text.lowercase().contains(q) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.BookmarkAdded, contentDescription = null, tint = LocalAuroraColors.current.success)
                Text("Memory Library", style = MaterialTheme.typography.headlineSmall)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("AURORA's saved context. Search, add, edit or remove memories at any time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search saved memories") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                )
                if (showEditor) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(2_000) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 5,
                        placeholder = { Text("What should AURORA remember?") }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showEditor = false; editingId = null; draft = "" }) { Text("Cancel") }
                        Button(
                            onClick = {
                                if (draft.isNotBlank()) onSave(editingId, draft)
                                showEditor = false
                                editingId = null
                                draft = ""
                            },
                            enabled = draft.isNotBlank()
                        ) { Text("Save memory") }
                    }
                } else {
                    OutlinedButton(
                        onClick = { editingId = null; draft = ""; showEditor = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add memory")
                    }
                }
                if (filtered.isEmpty()) {
                    Text(if (memories.isEmpty()) "No saved memories yet." else "No memories match your search.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.id }) { memory ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = LocalAuroraColors.current.surfaceLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(memory.text, style = MaterialTheme.typography.bodyMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = {
                                            editingId = memory.id
                                            draft = memory.text
                                            showEditor = true
                                        }) { Text("Edit") }
                                        TextButton(onClick = { onDelete(memory.id) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
