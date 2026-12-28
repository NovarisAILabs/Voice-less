package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.provider.OpenableColumns
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.ui.overlay.createRotatingRainbowBrush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.domain.model.CanvasArtifact
import com.example.domain.model.ChatMessage
import com.example.domain.model.MapPoint
import com.example.domain.model.OrbState
import com.example.domain.model.ResearchInfo
import com.example.domain.navigation.AuroraRoadRoute
import com.example.domain.navigation.AuroraRoutingClient
import com.example.domain.navigation.RouteCoordinate
import com.example.ui.components.AuroraCesiumEarthView
import com.example.ui.components.AuroraInAppBrowserDialog
import com.example.ui.components.AuroraCesiumGlobeView
import com.example.ui.components.AuroraOpenMapViewport
import com.example.ui.components.GenerativeBlockView
import com.example.domain.model.AgencyAgent
import com.example.domain.model.AgencySyncState
import com.example.domain.model.SquadRunState
import com.example.ui.components.AgencyToolbarStrip
import com.example.ui.components.AgentDirectorySheet
import com.example.ui.components.GlobeCityPin
import com.example.ui.components.MarkdownRichText
import com.example.ui.components.ResearchImageGallery
import com.example.ui.components.SquadProgressBar
import com.example.ui.components.WidgetGeneratingShimmerCard
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.ReplyColorOptions
import com.example.ui.theme.ReplyFontOptions
import com.example.ui.theme.resolveReplyFontFamily
import com.example.ui.theme.resolveReplyTextColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun ChatWorkspaceScreen(
    messages: List<ChatMessage>,
    composerText: String,
    attachedFiles: List<String>,
    isStreaming: Boolean,
    showSlashMenu: Boolean,
    orbState: OrbState,
    liveVoiceTranscript: String,
    liveVoiceModeEnabled: Boolean = false,
    replyFontFamilyKey: String = "instrument_sans",
    replyTextSizeSp: Float = 16.0f,
    replyTextColorKey: String = "default",
    onSetReplyFontFamily: (String) -> Unit = {},
    onSetReplyTextSizeSp: (Float) -> Unit = {},
    onSetReplyTextColorKey: (String) -> Unit = {},
    deviceTelemetry: com.example.domain.model.DeviceTelemetryState = com.example.domain.model.DeviceTelemetryState(),
    activeArtifact: CanvasArtifact?,
    isDrawerOpen: Boolean,
    isWideScreen: Boolean,
    onComposerChange: (String) -> Unit,
    onSendPrompt: (String?) -> Unit,
    onStopStreaming: () -> Unit,
    onStarterOverlayClick: () -> Unit,
    onToggleSlashMenu: () -> Unit,
    onSelectSlashCommand: (String) -> Unit,
    onAddAttachment: (String) -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    onStartVoiceInput: () -> Unit,
    onToggleLiveVoiceMode: () -> Unit = {},
    onInterruptVoice: () -> Unit = {},
    onOpenArtifact: (CanvasArtifact) -> Unit,
    onCloseDrawer: () -> Unit,
    onRefineSlides: (String) -> Unit,
    onRegenerate: (String) -> Unit,
    onSpeakText: (String) -> Unit,
    onExecuteDeviceAction: (String, String) -> Unit = { _, _ -> },
    onRefreshLiveCards: (String) -> Unit = {},
    slidesExportStatus: String? = null,
    onExportSlides: (CanvasArtifact.SlidesArtifact, String) -> Unit = { _, _ -> },
    agencyAgents: List<AgencyAgent> = emptyList(),
    agencyUserId: String? = null,
    agencySyncState: AgencySyncState = AgencySyncState.Idle,
    squadRunState: SquadRunState = SquadRunState(),
    agencySquadModeEnabled: Boolean = true,
    onToggleSquadMode: () -> Unit = {},
    onDismissSquadProgress: () -> Unit = {},
    onSyncAgencyAgents: () -> Unit = {},
    onDismissAgencySyncStatus: () -> Unit = {},
    onCreateCustomAgent: (String, String, String, String, (Boolean, String?) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onDeleteCustomAgent: (String) -> Unit = {}
) {
    val ext = LocalAuroraColors.current
    val wideLayout = isWideScreen || LocalConfiguration.current.screenWidthDp >= 840
    var showAgentDirectory by rememberSaveable { mutableStateOf(false) }
    var inAppSourceUrl by rememberSaveable { mutableStateOf<String?>(null) }

    if (isDrawerOpen && !isWideScreen) {
        BackHandler(onBack = onCloseDrawer)
    }

    Row(modifier = Modifier.fillMaxSize()) {
        // Primary Chat Column
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = if (wideLayout) 12.dp else 0.dp)
        ) {
            AgencyToolbarStrip(
                agentCount = agencyAgents.size,
                squadModeEnabled = agencySquadModeEnabled,
                syncState = agencySyncState,
                onOpenDirectory = { showAgentDirectory = true },
                onToggleSquadMode = onToggleSquadMode
            )

            SquadProgressBar(
                squadState = squadRunState,
                onDismiss = onDismissSquadProgress
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty()) {
                    WelcomeScreenContent(
                        onStarterPrompt = { onSendPrompt(it) },
                        onLaunchEarthOverlay = onStarterOverlayClick
                    )
                } else {
                    MessageStreamList(
                        messages = messages,
                        replyFontFamilyKey = replyFontFamilyKey,
                        replyTextSizeSp = replyTextSizeSp,
                        replyTextColorKey = replyTextColorKey,
                        onSetReplyFontFamily = onSetReplyFontFamily,
                        onSetReplyTextSizeSp = onSetReplyTextSizeSp,
                        onSetReplyTextColorKey = onSetReplyTextColorKey,
                        deviceTelemetry = deviceTelemetry,
                        onOpenArtifact = onOpenArtifact,
                        onFollowUpPrompt = { onSendPrompt(it) },
                        onRegenerate = onRegenerate,
                        onSpeakText = onSpeakText,
                        onExecuteDeviceAction = onExecuteDeviceAction,
                        onRefreshLiveCards = onRefreshLiveCards,
                        onOpenSource = { inAppSourceUrl = it }
                    )
                }
            }

            AnchoredComposerDock(
                isWideScreen = isWideScreen,
                composerText = composerText,
                attachedFiles = attachedFiles,
                isStreaming = isStreaming,
                showSlashMenu = showSlashMenu,
                isListening = orbState == OrbState.LISTENING,
                isSpeaking = orbState == OrbState.SPEAKING,
                liveVoiceModeEnabled = liveVoiceModeEnabled,
                liveVoiceTranscript = liveVoiceTranscript,
                onComposerChange = onComposerChange,
                onSendOrStop = {
                    if (isStreaming) onStopStreaming() else onSendPrompt(null)
                },
                onToggleSlashMenu = onToggleSlashMenu,
                onSelectSlashCommand = onSelectSlashCommand,
                onAddAttachment = onAddAttachment,
                onRemoveAttachment = onRemoveAttachment,
                onStartVoiceInput = {
                    if (orbState == OrbState.SPEAKING) onInterruptVoice() else onStartVoiceInput()
                },
                onToggleLiveVoiceMode = onToggleLiveVoiceMode,
                onInterruptVoice = onInterruptVoice
            )
        }

        // Wide Screen Split-Screen Canvas Drawer
        if (isDrawerOpen && activeArtifact != null && isWideScreen) {
            Box(
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight()
            ) {
                CanvasArtifactDrawer(
                    artifact = activeArtifact,
                    onClose = onCloseDrawer,
                    onRefineSlides = onRefineSlides,
                    onDeepDivePrompt = {
                        onCloseDrawer()
                        onSendPrompt(it)
                    },
                    slidesExportStatus = slidesExportStatus,
                    onExportSlides = onExportSlides
                )
            }
        }
    }

    // Compact Screen Fullscreen Overlay Canvas Drawer
    if (isDrawerOpen && activeArtifact != null && !isWideScreen) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ext.surfaceLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            CanvasArtifactDrawer(
                artifact = activeArtifact,
                onClose = onCloseDrawer,
                onRefineSlides = onRefineSlides,
                onDeepDivePrompt = {
                    onCloseDrawer()
                    onSendPrompt(it)
                },
                slidesExportStatus = slidesExportStatus,
                onExportSlides = onExportSlides
            )
        }
    }

    inAppSourceUrl?.let { url ->
        AuroraInAppBrowserDialog(url = url, onDismiss = { inAppSourceUrl = null })
    }

    if (showAgentDirectory) {
        AgentDirectorySheet(
            agents = agencyAgents,
            currentUserId = agencyUserId,
            syncState = agencySyncState,
            onSyncAgents = onSyncAgencyAgents,
            onDismissSyncStatus = onDismissAgencySyncStatus,
            onCreateCustomAgent = onCreateCustomAgent,
            onDeleteCustomAgent = onDeleteCustomAgent,
            onDismiss = { showAgentDirectory = false }
        )
    }
}

@Composable
private fun WelcomeScreenContent(
    onStarterPrompt: (String) -> Unit,
    onLaunchEarthOverlay: () -> Unit
) {
    val ext = LocalAuroraColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = ext.surfaceContainer
            ) {
                Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = "AURORA Emblem",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "AURORA",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Your personal intelligence workspace. Think, create, explore, and get things done.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))

            val starters = listOf(
                Triple("Call me now to remind me about the roadmap sync", "Simulate incoming voice reminder call", Icons.Default.Call to MaterialTheme.colorScheme.tertiary),
                Triple("Explore Earth in 3D & check local weather", "Launch Siri-style Orb Overlay", Icons.Default.Public to ext.success),
                Triple("Navigate from Benin City to Lagos", "2D/3D Map Preview & AI directions", Icons.Default.Navigation to MaterialTheme.colorScheme.primary),
                Triple("Create 5 flashcards on Human Anatomy", "Interactive 3D flip-card deck", Icons.Default.Layers to MaterialTheme.colorScheme.secondary)
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cols = if (maxWidth < 400.dp) 1 else 2
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    starters.chunked(cols).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { (title, subtitle, iconPair) ->
                                val isOverlayTrigger = title.startsWith("Explore Earth")
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = ext.surfaceLow,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(if (isOverlayTrigger) "starter_overlay_earth" else "starter_card")
                                        .clip(MaterialTheme.shapes.large)
                                        .clickable {
                                            if (isOverlayTrigger) onLaunchEarthOverlay() else onStarterPrompt(title)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(iconPair.first, contentDescription = null, tint = iconPair.second, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                                        Column {
                                            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                            Spacer(Modifier.height(2.dp))
                                            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageStreamList(
    messages: List<ChatMessage>,
    replyFontFamilyKey: String,
    replyTextSizeSp: Float,
    replyTextColorKey: String,
    onSetReplyFontFamily: (String) -> Unit,
    onSetReplyTextSizeSp: (Float) -> Unit,
    onSetReplyTextColorKey: (String) -> Unit,
    deviceTelemetry: com.example.domain.model.DeviceTelemetryState,
    onOpenArtifact: (CanvasArtifact) -> Unit,
    onFollowUpPrompt: (String) -> Unit,
    onRegenerate: (String) -> Unit,
    onSpeakText: (String) -> Unit,
    onExecuteDeviceAction: (String, String) -> Unit,
    onRefreshLiveCards: (String) -> Unit,
    onOpenSource: (String) -> Unit
) {
    val ext = LocalAuroraColors.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    var showReplyStyleDialog by remember { mutableStateOf(false) }
    val resolvedReplyFont = remember(replyFontFamilyKey) { resolveReplyFontFamily(replyFontFamilyKey) }
    val defaultTextColor = MaterialTheme.colorScheme.onSurface
    val resolvedReplyColor = remember(replyTextColorKey, ext.isDark, defaultTextColor) {
        resolveReplyTextColor(replyTextColorKey, ext.isDark, defaultTextColor)
    }

    if (showReplyStyleDialog) {
        AlertDialog(
            onDismissRequest = { showReplyStyleDialog = false },
            containerColor = ext.surfaceHigh,
            title = { Text("Reply Font, Size & Color", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Font Family", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReplyFontOptions.forEach { opt ->
                            val selected = replyFontFamilyKey == opt.key
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else ext.surfaceLow,
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSetReplyFontFamily(opt.key) }
                            ) {
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = opt.fontFamily),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Text Size", style = MaterialTheme.typography.labelLarge)
                        Text("${replyTextSizeSp.toInt()} sp", style = MonoTextStyle, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = replyTextSizeSp,
                        onValueChange = onSetReplyTextSizeSp,
                        valueRange = 13f..22f,
                        steps = 8
                    )
                    Text("Reply Color", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReplyColorOptions.forEach { opt ->
                            val selected = replyTextColorKey == opt.key
                            val swatch = if (ext.isDark) opt.darkColor else opt.lightColor
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else ext.surfaceLow,
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { onSetReplyTextColorKey(opt.key) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                    )
                                    Text(opt.label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReplyStyleDialog = false }) { Text("Done") }
            }
        )
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(messages, key = { it.id }) { msg ->
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (msg.isUser) {
                    // Subtle right-aligned ChatGPT-style user bubble
                    Row(
                        modifier = Modifier
                            .widthIn(max = 768.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 20.dp,
                                topEnd = 20.dp,
                                bottomStart = 20.dp,
                                bottomEnd = 6.dp
                            ),
                            color = ext.surfaceHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.widthIn(max = 520.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
                                if (msg.attachments.isNotEmpty()) {
                                    Text(
                                        text = msg.attachments.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.height(4.dp))
                                }
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 15.5.sp,
                                        lineHeight = 22.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                } else {
                    // Sleek ChatGPT-style edge-to-edge AI response with small avatar, no heavy borders
                    var routeExpanded by remember(msg.id) { mutableStateOf(false) }

                    Column(
                        modifier = Modifier
                            .widthIn(max = 768.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Small app avatar + subtle label row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = !msg.isStreaming && msg.routeInfo != null) {
                                    routeExpanded = !routeExpanded
                                }
                                .padding(vertical = 2.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(AuroraColors.OrbCobalt, AuroraColors.OrbViolet, AuroraColors.OrbCyan)
                                        )
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "AURORA avatar",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = "AURORA",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (msg.routeInfo != null && !msg.isStreaming) {
                                Text(
                                    text = "· ${msg.routeInfo.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = if (routeExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Toggle model info",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = routeExpanded && msg.routeInfo != null) {
                            Column(
                                modifier = Modifier.padding(start = 32.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Routed via ${msg.routeInfo?.routedVia ?: ""} (${msg.routeInfo?.modelName ?: ""})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                msg.veraResponse?.let { vera ->
                                    val qualityPct = (vera.metadata.qualityScore * 100).toInt()
                                    Text(
                                        text = "VERA · ${vera.metadata.intent.name} · ${vera.metadata.recommendedLayout} · $qualityPct% quality",
                                        style = MonoTextStyle.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // Hidden Function Call 3D Earth flyTo viewport (CesiumJS live flyTo while text streams!)
                        msg.flyTarget?.let { target ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF040814))
                            ) {
                                AuroraCesiumEarthView(
                                    modifier = Modifier.fillMaxSize(),
                                    initialLonRad = (target.lng * Math.PI / 180.0).toFloat(),
                                    initialLatRad = (target.lat * Math.PI / 180.0).toFloat(),
                                    flyZoom = target.zoom.toFloat(),
                                    cities = listOf(
                                        GlobeCityPin(
                                            name = target.name,
                                            lat = target.lat,
                                            lon = target.lng,
                                            color = AuroraColors.OrbCyan
                                        )
                                    ),
                                    autoRotate = target.zoom < 3.0,
                                    compactControls = true
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xCC020617),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Public,
                                            contentDescription = null,
                                            tint = AuroraColors.OrbCyan,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = target.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        // Sleek collapsible thinking status pill that hides as soon as streaming text starts
                        AnimatedVisibility(visible = msg.isStreaming && msg.text.isEmpty()) {
                            StreamingPulseIndicator(
                                label = msg.thinkingLabel.ifBlank { "Aurora is thinking..." }
                            )
                        }

                        // Clean edge-to-edge Markdown response (zero raw ### or **)
                        if (msg.text.isNotEmpty()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                MarkdownRichText(
                                    markdown = msg.text,
                                    textColor = resolvedReplyColor,
                                    fontFamily = resolvedReplyFont,
                                    baseFontSizeSp = replyTextSizeSp,
                                    isStreaming = msg.isStreaming,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (msg.isStreaming) {
                                    Spacer(Modifier.height(4.dp))
                                    StreamingTypingCursor()
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = msg.isStreaming && msg.isWidgetStreaming,
                            enter = fadeIn() + expandVertically()
                        ) {
                            WidgetGeneratingShimmerCard(
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = !msg.isStreaming && msg.block != null,
                            enter = fadeIn() + expandVertically()
                        ) {
                            msg.block?.let { block ->
                                GenerativeBlockView(
                                    block = block,
                                    telemetry = deviceTelemetry,
                                    onOpenArtifact = onOpenArtifact,
                                    onFollowUpPrompt = onFollowUpPrompt,
                                    onSpeakText = onSpeakText,
                                    onExecuteDeviceAction = onExecuteDeviceAction,
                                    onRefreshLiveCards = { onRefreshLiveCards(msg.id) }
                                )
                            }
                        }

                        if (!msg.isStreaming && msg.errorMessage != null) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = msg.errorMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        if (!msg.isStreaming && msg.researchInfo != null) {
                            ResearchTrailCard(info = msg.researchInfo)
                        }

                        if (!msg.isStreaming && msg.sources.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                msg.sources.forEach { src ->
                                    Surface(
                                        shape = CircleShape,
                                        color = ext.surfaceContainer,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable(enabled = src.url.startsWith("https://", ignoreCase = true)) {
                                                onOpenSource(src.url)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(Icons.Default.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                                            Text(
                                                text = "${src.domain}: ${src.title}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (!msg.isStreaming && msg.sources.isNotEmpty()) {
                            ResearchImageGallery(
                                sources = msg.sources,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        if (!msg.isStreaming && msg.followups.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                msg.followups.forEach { q ->
                                    Surface(
                                        shape = CircleShape,
                                        color = ext.surfaceLow,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable { onFollowUpPrompt(q) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                            Text(q, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                        }

                        // Subtle ChatGPT-style Copy / Replay / Read icon bar underneath
                        if (!msg.isStreaming && (msg.text.isNotEmpty() || msg.errorMessage != null)) {
                            var copied by remember(msg.id) { mutableStateOf(false) }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (msg.text.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(msg.text))
                                            copied = true
                                        },
                                        modifier = Modifier.testTag("copy_msg_${msg.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                            contentDescription = if (copied) "Copied reply" else "Copy reply",
                                            tint = if (copied) ext.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onSpeakText(msg.text) },
                                        modifier = Modifier.testTag("speak_msg_${msg.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Read reply aloud",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRegenerate(msg.id) },
                                    modifier = Modifier.testTag("replay_msg_${msg.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Regenerate reply",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showReplyStyleDialog = true },
                                    modifier = Modifier.testTag("style_msg_${msg.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TextFields,
                                        contentDescription = "Customize reply font, size and color",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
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

@Composable
private fun StreamingPulseIndicator(label: String) {
    val ext = LocalAuroraColors.current
    val transition = rememberInfiniteTransition(label = "stream_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulse_alpha"
    )
    Surface(
        shape = CircleShape,
        color = ext.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StreamingTypingCursor() {
    val transition = rememberInfiniteTransition(label = "typing_cursor")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450), RepeatMode.Reverse),
        label = "cursor_alpha"
    )
    Box(
        modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha))
    )
}

@Composable
private fun AnchoredComposerDock(
    isWideScreen: Boolean,
    composerText: String,
    attachedFiles: List<String>,
    isStreaming: Boolean,
    showSlashMenu: Boolean,
    isListening: Boolean,
    isSpeaking: Boolean,
    liveVoiceModeEnabled: Boolean,
    liveVoiceTranscript: String,
    onComposerChange: (String) -> Unit,
    onSendOrStop: () -> Unit,
    onToggleSlashMenu: () -> Unit,
    onSelectSlashCommand: (String) -> Unit,
    onAddAttachment: (String) -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    onStartVoiceInput: () -> Unit,
    onToggleLiveVoiceMode: () -> Unit,
    onInterruptVoice: () -> Unit
) {
    val ext = LocalAuroraColors.current
    val context = LocalContext.current
    var isComposerFocused by remember { mutableStateOf(false) }
    val isComposerGlowActive = isComposerFocused || isListening || isSpeaking || liveVoiceModeEnabled
    val glowTransition = rememberInfiniteTransition(label = "composer_rainbow")
    val rainbowAngle by glowTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "composer_rainbow_angle"
    )
    val glowIntensity by animateFloatAsState(
        targetValue = if (isComposerGlowActive) 1.0f else 0.56f,
        animationSpec = tween(durationMillis = 280),
        label = "composer_glow_intensity"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isComposerGlowActive) 2.dp else 1.5.dp,
        animationSpec = tween(durationMillis = 280),
        label = "composer_border_width"
    )
    val rainbowBrush = createRotatingRainbowBrush(rainbowAngle)

    val universalFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast(':')
                ?: "attachment"
            onAddAttachment("$name::$uri")
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartVoiceInput()
    }

    val liveVoicePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleLiveVoiceMode()
    }

    Surface(
        color = ext.surfaceLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .then(if (isWideScreen) Modifier else Modifier.padding(bottom = 76.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(10.dp))

            Box(modifier = Modifier.widthIn(max = 768.dp).fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Instant barge-in pill when Aurora is speaking aloud
                    AnimatedVisibility(visible = isSpeaking) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("interrupt_voice_pill")
                                    .clip(CircleShape)
                                    .clickable(onClick = onInterruptVoice)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Stop,
                                        contentDescription = "Stop speaking",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (liveVoiceModeEnabled) "Speaking · Tap to interrupt" else "Speaking aloud · Tap to stop",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    // Slash Command Popover
                    AnimatedVisibility(visible = showSlashMenu) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = ext.surfaceHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 8.dp,
                            modifier = Modifier.widthIn(max = 280.dp)
                        ) {
                            Column(modifier = Modifier.padding(6.dp)) {
                                Text(
                                    text = "Capabilities & tools",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                                listOf(
                                    Triple("/code ", "Coding Agent & live 3D/web sandbox", Icons.Default.Code),
                                    Triple("/slides ", "Slides Agent with PPTX/PDF export", Icons.Default.Slideshow),
                                    Triple("/cards ", "Real-time connected AI cards", Icons.Default.AutoAwesome),
                                    Triple("/flashcards ", "Interactive study deck", Icons.Default.Layers),
                                    Triple("/chart ", "Visualize trends & table", Icons.Default.BarChart),
                                    Triple("/imagine ", "2×2 Visual Studio grid", Icons.Default.Image)
                                ).forEach { (cmd, desc, icon) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable { onSelectSlashCommand(cmd) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Column {
                                            Text(cmd.trim(), style = MonoTextStyle, color = MaterialTheme.colorScheme.onSurface)
                                            Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Resolve theme colors in composition; drawBehind itself is not composable.
                    val idleComposerBorderColor = MaterialTheme.colorScheme.outlineVariant

                    // Composer Box with pill-shaped animated rainbow glow border
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                val corner = CornerRadius(22.dp.toPx(), 22.dp.toPx())
                                // Subtle outer rainbow halo glow
                                val haloLayers = if (isComposerGlowActive) {
                                    listOf(
                                        8.dp.toPx() to 0.14f,
                                        4.dp.toPx() to 0.24f
                                    )
                                } else {
                                    emptyList()
                                }
                                haloLayers.forEach { (spreadPx, layerAlpha) ->
                                    val half = spreadPx / 2f
                                    drawRoundRect(
                                        brush = rainbowBrush,
                                        topLeft = Offset(-half, -half),
                                        size = Size(size.width + spreadPx, size.height + spreadPx),
                                        cornerRadius = CornerRadius(
                                            corner.x + half,
                                            corner.y + half
                                        ),
                                        alpha = (layerAlpha * glowIntensity).coerceIn(0f, 1f),
                                        style = Stroke(width = spreadPx)
                                    )
                                }
                                // Crisp thin animated rainbow outline
                                val strokePx = borderWidth.toPx()
                                val inset = strokePx / 2f
                                drawRoundRect(
                                    brush = if (isComposerGlowActive) rainbowBrush else SolidColor(idleComposerBorderColor),
                                    topLeft = Offset(inset, inset),
                                    size = Size(
                                        (size.width - strokePx).coerceAtLeast(1f),
                                        (size.height - strokePx).coerceAtLeast(1f)
                                    ),
                                    cornerRadius = corner,
                                    alpha = if (isComposerGlowActive) glowIntensity.coerceIn(0f, 1f) else 0.9f,
                                    style = Stroke(width = strokePx)
                                )
                            }
                            .padding(borderWidth)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ext.surfaceLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            if (attachedFiles.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    attachedFiles.forEachIndexed { idx, file ->
                                        val displayName = file.substringBefore("::")
                                        val fileUri = Uri.parse(file.substringAfter("::", ""))
                                        val mime = remember(file) {
                                            runCatching { context.contentResolver.getType(fileUri).orEmpty() }.getOrDefault("")
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier.widthIn(min = 150.dp, max = 210.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (mime.startsWith("image/")) {
                                                    AndroidView(
                                                        factory = { viewContext ->
                                                            ImageView(viewContext).apply {
                                                                scaleType = ImageView.ScaleType.CENTER_CROP
                                                            }
                                                        },
                                                        update = { imageView ->
                                                            imageView.setImageURI(fileUri)
                                                        },
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(RoundedCornerShape(9.dp))
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(RoundedCornerShape(9.dp))
                                                            .background(MaterialTheme.colorScheme.secondaryContainer),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = when {
                                                                mime.startsWith("video/") -> Icons.Default.Slideshow
                                                                mime.startsWith("audio/") -> Icons.Default.Headphones
                                                                mime.contains("pdf") -> Icons.Default.TextFields
                                                                else -> Icons.Default.AttachFile
                                                            },
                                                            contentDescription = mime.ifBlank { "File attachment" },
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                                        )
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        displayName,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        mime.substringAfter("/", mime).ifBlank { "File" },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onRemoveAttachment(idx) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Default.Close, contentDescription = "Remove $displayName", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                if (composerText.isEmpty()) {
                                    Text(
                                        text = if (isListening && liveVoiceTranscript.isNotEmpty()) liveVoiceTranscript else "Ask AURORA anything, or type / for tools...",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = composerText,
                                    onValueChange = onComposerChange,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    maxLines = 5,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { isComposerFocused = it.isFocused }
                                        .testTag("composer_input")
                                )
                            }

                            val nextCompletion = remember(composerText) { nextAuroraCompletion(composerText) }
                            if (nextCompletion != null && !isStreaming) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onComposerChange(composerText.trimEnd() + nextCompletion) }
                                        .padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                    Text("Continue", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        nextCompletion,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            universalFilePicker.launch(arrayOf("*/*"))
                                        },
                                        modifier = Modifier.testTag("attach_button")
                                    ) {
                                        Icon(Icons.Default.AttachFile, contentDescription = "Attach media", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(
                                        onClick = onToggleSlashMenu,
                                        modifier = Modifier.testTag("slash_tools_button")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Open tools menu", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(
                                        onClick = {
                                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                            if (granted) onStartVoiceInput() else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        },
                                        modifier = Modifier.testTag("voice_input_button")
                                    ) {
                                        Icon(
                                            Icons.Default.Mic,
                                            contentDescription = "Voice input",
                                            tint = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (liveVoiceModeEnabled) {
                                                onToggleLiveVoiceMode()
                                            } else {
                                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                                if (granted) onToggleLiveVoiceMode() else liveVoicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        modifier = Modifier.testTag("live_voice_mode_button")
                                    ) {
                                        Icon(
                                            Icons.Default.Headphones,
                                            contentDescription = if (liveVoiceModeEnabled) "Exit hands-free Voice Mode" else "Start hands-free Voice Mode",
                                            tint = if (liveVoiceModeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (liveVoiceModeEnabled) {
                                        Text(
                                            text = when {
                                                isListening -> "Live · Listening"
                                                isSpeaking -> "Live · Speaking"
                                                else -> "Live"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else if (isListening) {
                                        Text("Listening...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("send_button")
                                        .clip(CircleShape)
                                        .clickable(onClick = onSendOrStop)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isStreaming) Icons.Default.Stop else Icons.Default.ArrowUpward,
                                            contentDescription = if (isStreaming) "Stop generating" else "Send message",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }

                    Text(
                        text = "AURORA is powered by Google Gemini via Firebase AI. Verify critical outputs.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CanvasArtifactDrawer(
    artifact: CanvasArtifact,
    onClose: () -> Unit,
    onRefineSlides: (String) -> Unit,
    onDeepDivePrompt: (String) -> Unit,
    slidesExportStatus: String? = null,
    onExportSlides: (CanvasArtifact.SlidesArtifact, String) -> Unit = { _, _ -> }
) {
    val ext = LocalAuroraColors.current
    val clipboard = LocalClipboardManager.current
    var showCodeTab by remember { mutableStateOf(false) }
    var refineInput by remember { mutableStateOf("") }
    var selectedCodeFileIndex by remember(artifact) { mutableIntStateOf(0) }

    val headerTitle = when (artifact) {
        is CanvasArtifact.SlidesArtifact -> artifact.title
        is CanvasArtifact.FlowCardDetail -> "${artifact.item.title} · ${artifact.item.source}"
        is CanvasArtifact.SpatialMapDetail -> artifact.data.title
        is CanvasArtifact.CodeWorkspaceArtifact -> artifact.title
    }

    val codeString = when (artifact) {
        is CanvasArtifact.SlidesArtifact -> artifact.slides.joinToString("\n\n---\n\n") { s ->
            "## Slide ${s.num}: ${s.title}\n_${s.subtitle}_\n" + s.bullets.joinToString("\n") { "- $it" }
        }
        is CanvasArtifact.FlowCardDetail -> "${artifact.item.title}\nSource: ${artifact.item.source}\nPrice: ${artifact.item.price}\n${artifact.item.snippet}"
        is CanvasArtifact.SpatialMapDetail -> "${artifact.data.title}\n${artifact.data.distance} · ${artifact.data.eta}\n" +
            artifact.data.steps.joinToString("\n") { "${it.id}. ${it.title} (${it.distance})" }
        is CanvasArtifact.CodeWorkspaceArtifact -> {
            val activeFile = artifact.files.getOrNull(selectedCodeFileIndex)
            activeFile?.content ?: artifact.previewHtml
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ext.surfaceLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(headerTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ext.surfaceHigh)
                        .padding(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(if (!showCodeTab) ext.surfaceLowest else Color.Transparent)
                            .clickable { showCodeTab = false }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Preview",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!showCodeTab) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(if (showCodeTab) ext.surfaceLowest else Color.Transparent)
                            .clickable { showCodeTab = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Code",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (showCodeTab) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { clipboard.setText(AnnotatedString(codeString)) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy artifact", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close canvas drawer", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showCodeTab) {
                if (artifact is CanvasArtifact.CodeWorkspaceArtifact && artifact.files.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        artifact.files.forEachIndexed { idx, file ->
                            val selected = idx == selectedCodeFileIndex
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary else ext.surfaceHigh,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { selectedCodeFileIndex = idx }
                            ) {
                                Text(
                                    text = file.path,
                                    style = MonoTextStyle.copy(fontSize = 11.sp),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.surfaceLowest,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Text(
                        text = codeString,
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                when (artifact) {
                    is CanvasArtifact.SlidesArtifact -> {
                        artifact.slides.forEach { slide ->
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = ext.surfaceLowest,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("SLIDE ${slide.num}", style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.primary)
                                    Text(slide.title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text(slide.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    slide.bullets.forEach { bullet ->
                                        Text("• $bullet", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                    is CanvasArtifact.FlowCardDetail -> {
                        val item = artifact.item
                        Text(item.title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = ext.surfaceHigh, contentColor = MaterialTheme.colorScheme.onSurface) {
                                Text(item.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                            if (item.price.isNotEmpty()) {
                                Text(item.price, style = MonoTextStyle, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(item.rating, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(item.snippet, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = ext.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("KEY SPECIFICATIONS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                item.specs.forEach { spec ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.success, modifier = Modifier.size(16.dp))
                                        Text(spec, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                        Button(onClick = { onDeepDivePrompt("Compare ${item.title} against alternatives in detail") }, shape = CircleShape) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Deep dive on ${item.title}")
                        }
                    }
                    is CanvasArtifact.SpatialMapDetail -> {
                        val mapData = artifact.data
                        val mapContext = LocalContext.current
                        val mapScope = rememberCoroutineScope()
                        val routingClient = remember { AuroraRoutingClient() }
                        var mode by remember { mutableStateOf(mapData.initialMode) }
                        var stepId by remember { mutableIntStateOf(1) }
                        var mapSearchQuery by remember(mapData) { mutableStateOf("") }
                        var cameraTarget by remember(mapData) { mutableStateOf<MapPoint?>(null) }
                        var mapSearchMessage by remember(mapData) { mutableStateOf("") }
                        var roadRoute by remember(mapData) { mutableStateOf<AuroraRoadRoute?>(null) }
                        var routeLoading by remember(mapData) { mutableStateOf(false) }
                        var routeMessage by remember(mapData) { mutableStateOf("") }
                        var liveLocation by remember(mapData) { mutableStateOf<RouteCoordinate?>(null) }
                        var isNavigating by remember(mapData) { mutableStateOf(false) }
                        var currentRouteStepIndex by remember(mapData) { mutableIntStateOf(0) }
                        var lastRerouteAt by remember(mapData) { mutableStateOf(0L) }
                        val locationPermissionLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.RequestMultiplePermissions()
                        ) { grants ->
                            val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                            if (granted) {
                                runCatching {
                                    val location = lastKnownDeviceLocation(mapContext)
                                    if (location != null) {
                                        liveLocation = RouteCoordinate(location.latitude, location.longitude)
                                        cameraTarget = MapPoint("Your location", location.latitude, location.longitude)
                                        mapSearchMessage = "Location permission granted. Tap Start navigation again."
                                    } else {
                                        mapSearchMessage = "Permission granted. Waiting for a GPS fix…"
                                    }
                                }.onFailure { mapSearchMessage = "Location services are unavailable" }
                            } else {
                                mapSearchMessage = "Location permission was not granted"
                            }
                        }
                        DisposableEffect(isNavigating, roadRoute, mode) {
                            val fine = ContextCompat.checkSelfPermission(
                                mapContext,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED
                            val coarse = ContextCompat.checkSelfPermission(
                                mapContext,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!isNavigating || (!fine && !coarse)) {
                                onDispose { }
                            } else {
                                val manager = mapContext.getSystemService(android.content.Context.LOCATION_SERVICE) as? LocationManager
                                val listener = LocationListener { location ->
                                    val current = RouteCoordinate(location.latitude, location.longitude)
                                    liveLocation = current
                                    if (mode != "3d") {
                                        cameraTarget = MapPoint("Live location", location.latitude, location.longitude)
                                    }
                                    val activeRoute = roadRoute
                                    if (activeRoute != null) {
                                        val offRouteMeters = distanceToRouteMeters(current, activeRoute.geometry)
                                        if (offRouteMeters > 80.0 && location.accuracy <= 60f) {
                                            val now = System.currentTimeMillis()
                                            if (now - lastRerouteAt > 20_000L) {
                                                lastRerouteAt = now
                                                routeMessage = "You left the planned route. Recalculating…"
                                                mapScope.launch {
                                                    routingClient.getDrivingRoute(
                                                        current,
                                                        RouteCoordinate(mapData.destination.lat, mapData.destination.lon)
                                                    ).fold(
                                                        onSuccess = {
                                                            roadRoute = it
                                                            currentRouteStepIndex = 0
                                                            routeMessage = "Route updated from your current location"
                                                        },
                                                        onFailure = {
                                                            routeMessage = "Rerouting failed: ${it.message ?: "check your connection"}"
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        val steps = activeRoute.steps
                                        var nextIndex = currentRouteStepIndex
                                        while (nextIndex < steps.lastIndex) {
                                            val maneuver = steps[nextIndex].maneuverLocation ?: break
                                            if (distanceBetweenMeters(current, maneuver) <= 35.0) nextIndex++ else break
                                        }
                                        if (nextIndex != currentRouteStepIndex) currentRouteStepIndex = nextIndex
                                    }
                                }
                                val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                                var registered = false
                                @SuppressLint("MissingPermission")
                                fun requestUpdatesSafely(provider: String) {
                                    if (manager?.isProviderEnabled(provider) == true) {
                                        manager.requestLocationUpdates(provider, 3_000L, 8f, listener, Looper.getMainLooper())
                                        registered = true
                                    }
                                }
                                providers.forEach { provider ->
                                    runCatching { requestUpdatesSafely(provider) }
                                }
                                if (!registered) {
                                    routeMessage = "Waiting for location. Turn on device location services."
                                }
                                onDispose {
                                    runCatching { manager?.removeUpdates(listener) }
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("3d" to "3D Globe", "2d" to "2D Map", "tilted" to "3D Tilted").forEach { (k, lbl) ->
                                Surface(
                                    shape = CircleShape,
                                    color = if (mode == k) MaterialTheme.colorScheme.primary else ext.surfaceHigh,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable { mode = k }
                                ) {
                                    Text(
                                        text = lbl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (mode == k) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = mapSearchQuery,
                                    onValueChange = { mapSearchQuery = it },
                                    singleLine = true,
                                    placeholder = { Text("Search a place or address", style = MaterialTheme.typography.bodySmall) },
                                    textStyle = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape
                                )
                                IconButton(
                                    onClick = {
                                        val query = mapSearchQuery.trim()
                                        if (query.isNotEmpty()) {
                                            mapScope.launch {
                                                mapSearchMessage = "Searching…"
                                                val result = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        @Suppress("DEPRECATION")
                                                        Geocoder(mapContext, Locale.getDefault()).getFromLocationName(query, 1)
                                                            ?.firstOrNull()
                                                    }.getOrNull()
                                                }
                                                if (result != null) {
                                                    cameraTarget = MapPoint(query, result.latitude, result.longitude)
                                                    mapSearchMessage = "Showing $query"
                                                } else {
                                                    mapSearchMessage = "No matching place found. Try a fuller address."
                                                }
                                            }
                                        }
                                    },
                                    enabled = mapSearchQuery.isNotBlank()
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = "Search map")
                                }
                                IconButton(onClick = {
                                    val fine = ContextCompat.checkSelfPermission(mapContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                    val coarse = ContextCompat.checkSelfPermission(mapContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                    if (fine || coarse) {
                                        runCatching {
                                            lastKnownDeviceLocation(mapContext)?.let { location ->
                                                liveLocation = RouteCoordinate(location.latitude, location.longitude)
                                                cameraTarget = MapPoint("Your location", location.latitude, location.longitude)
                                                mapSearchMessage = "Showing your last known location"
                                            } ?: run { mapSearchMessage = "Location unavailable right now." }
                                        }.onFailure { mapSearchMessage = "Location services are unavailable" }
                                    } else {
                                        locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                    }
                                }) {
                                    Icon(Icons.Default.MyLocation, contentDescription = "Use current location")
                                }
                            }
                            if (mapSearchMessage.isNotBlank()) {
                                Text(mapSearchMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Button(
                            onClick = {
                                mapScope.launch {
                                    routeLoading = true
                                    routeMessage = "Calculating the driving route…"
                                    roadRoute = null
                                    val result = routingClient.getDrivingRoute(
                                        RouteCoordinate(mapData.origin.lat, mapData.origin.lon),
                                        RouteCoordinate(mapData.destination.lat, mapData.destination.lon)
                                    )
                                    result.fold(
                                        onSuccess = {
                                            roadRoute = it
                                            routeMessage = "Driving route ready"
                                        },
                                        onFailure = {
                                            routeMessage = it.message ?: "Could not calculate a route. Try again."
                                        }
                                    )
                                    routeLoading = false
                                }
                            },
                            enabled = !routeLoading,
                            modifier = Modifier.fillMaxWidth(),
                            shape = CircleShape
                        ) {
                            Text(if (routeLoading) "Calculating route…" else "Get real driving route")
                        }
                        if (routeMessage.isNotBlank()) {
                            Text(routeMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (roadRoute != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        val fine = ContextCompat.checkSelfPermission(mapContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                        val coarse = ContextCompat.checkSelfPermission(mapContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                        if (!fine && !coarse) {
                                            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                            routeMessage = "Allow location access, then start navigation."
                                        } else {
                                            val location = runCatching { lastKnownDeviceLocation(mapContext) }.getOrNull()
                                            if (location != null) {
                                                val current = RouteCoordinate(location.latitude, location.longitude)
                                                liveLocation = current
                                                cameraTarget = MapPoint("Live location", location.latitude, location.longitude)
                                                routeLoading = true
                                                routeMessage = "Preparing navigation from your current location…"
                                                mapScope.launch {
                                                    routingClient.getDrivingRoute(current, RouteCoordinate(mapData.destination.lat, mapData.destination.lon)).fold(
                                                        onSuccess = {
                                                            roadRoute = it
                                                            currentRouteStepIndex = 0
                                                            isNavigating = true
                                                            routeMessage = "Live navigation active"
                                                        },
                                                        onFailure = {
                                                            routeMessage = "Could not start navigation: ${it.message ?: "routing unavailable"}"
                                                        }
                                                    )
                                                    routeLoading = false
                                                }
                                            } else {
                                                isNavigating = true
                                                routeMessage = "Waiting for a GPS fix to start live navigation…"
                                            }
                                        }
                                    },
                                    enabled = !routeLoading && !isNavigating,
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape
                                ) {
                                    Text(if (routeLoading) "Preparing…" else "Start live navigation")
                                }
                                if (isNavigating) {
                                    TextButton(onClick = {
                                        isNavigating = false
                                        routeMessage = "Navigation stopped"
                                    }) { Text("Stop") }
                                }
                            }
                            if (isNavigating) {
                                val nextStep = roadRoute!!.steps.getOrNull(currentRouteStepIndex)
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.large,
                                    color = ext.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("LIVE NAVIGATION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        Text(nextStep?.instruction ?: "Continue to your destination", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            liveLocation?.let { "GPS active · ${"%.5f".format(it.latitude)}, ${"%.5f".format(it.longitude)}" } ?: "Waiting for GPS location…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text("Route monitoring is active. A new route is requested if you move more than 80 m away.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = ext.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "${roadRoute!!.distanceLabel} · ${roadRoute!!.durationLabel}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "Driving estimate · route supplied by OSRM-compatible routing",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    roadRoute!!.steps.forEachIndexed { index, routeStep ->
                                        val distance = if (routeStep.distanceMeters >= 1000) "%.1f km".format(routeStep.distanceMeters / 1000.0) else "${routeStep.distanceMeters.toInt()} m"
                                        Text("${index + 1}. ${routeStep.instruction} · $distance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(MaterialTheme.shapes.large)
                        ) {
                            if (mode == "3d") {
                                AuroraCesiumGlobeView(
                                    mapData = mapData,
                                    cameraTarget = cameraTarget,
                                    roadRoute = roadRoute?.geometry,
                                    liveLocation = liveLocation,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                AuroraOpenMapViewport(
                                    mapData = mapData,
                                    activeStepId = stepId,
                                    tilted = mode == "tilted",
                                    cameraTarget = cameraTarget,
                                    roadRoute = roadRoute?.geometry,
                                    liveLocation = liveLocation,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        mapData.steps.forEach { step ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (stepId == step.id) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else ext.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { stepId = step.id }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${step.id}. ${step.title}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                    Text(step.distance, style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    is CanvasArtifact.CodeWorkspaceArtifact -> {
                        if (artifact.activeSkillBadges.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                artifact.activeSkillBadges.forEach { badge ->
                                    Surface(shape = CircleShape, color = ext.surfaceHigh) {
                                        Text(
                                            text = badge,
                                            style = MonoTextStyle.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                        AuroraCodePreviewSandbox(
                            html = artifact.previewHtml,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(420.dp)
                        )
                        if (artifact.files.isNotEmpty()) {
                            Text(
                                text = "WORKSPACE FILES (${artifact.files.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                artifact.files.forEachIndexed { idx, f ->
                                    Surface(
                                        shape = CircleShape,
                                        color = ext.surfaceContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable {
                                                selectedCodeFileIndex = idx
                                                showCodeTab = true
                                            }
                                    ) {
                                        Text(
                                            text = f.path,
                                            style = MonoTextStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = { onDeepDivePrompt("/code Improve and enhance ${artifact.title}") },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Iterate in Coding Agent")
                        }
                    }
                }
            }
        }

        if (artifact is CanvasArtifact.SlidesArtifact) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ext.surfaceContainer)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onExportSlides(artifact, "pptx") },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).testTag("export_slides_pptx_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export PPTX")
                    }
                    Button(
                        onClick = { onExportSlides(artifact, "pdf") },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).testTag("export_slides_pdf_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export PDF")
                    }
                }
                if (!slidesExportStatus.isNullOrBlank()) {
                    Text(
                        text = slidesExportStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = refineInput,
                        onValueChange = { refineInput = it },
                        placeholder = { Text("Refine artifact (e.g., Add GTM slide)...", style = MaterialTheme.typography.bodyMedium) },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onRefineSlides(refineInput)
                            refineInput = ""
                        },
                        shape = CircleShape
                    ) {
                        Text("Refine")
                    }
                }
            }
        }
    }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AuroraCodePreviewSandbox(
    html: String,
    modifier: Modifier = Modifier
) {
    var webViewRef by remember(html) { mutableStateOf<WebView?>(null) }
    var rendererFailed by remember(html) { mutableStateOf(false) }
    var reloadKey by remember(html) { mutableIntStateOf(0) }
    DisposableEffect(html, reloadKey) {
        onDispose {
            runCatching {
                webViewRef?.apply {
                    (parent as? ViewGroup)?.removeView(this)
                    stopLoading()
                    loadUrl("about:blank")
                    removeAllViews()
                    destroy()
                }
            }
            webViewRef = null
        }
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = Color(0xFF090D16),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.clip(MaterialTheme.shapes.large)
    ) {
        if (rendererFailed) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Preview renderer restarted",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "The embedded preview ran low on graphics memory.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        rendererFailed = false
                        reloadKey++
                    },
                    modifier = Modifier.testTag("retry_code_preview_button")
                ) {
                    Text("Reload Preview")
                }
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setLayerType(View.LAYER_TYPE_NONE, null)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        webViewClient = object : WebViewClient() {
                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                webViewRef = null
                                view?.let { deadView ->
                                    runCatching {
                                        (deadView.parent as? ViewGroup)?.removeView(deadView)
                                        deadView.destroy()
                                    }
                                }
                                rendererFailed = true
                                return true
                            }
                        }
                        tag = html
                        loadDataWithBaseURL("https://aurora.local/", html, "text/html", "UTF-8", null)
                        webViewRef = this
                    }
                },
                update = { view ->
                    if (!rendererFailed && view.tag != html) {
                        view.tag = html
                        view.loadDataWithBaseURL("https://aurora.local/", html, "text/html", "UTF-8", null)
                    }
                },
                onRelease = { view ->
                    if (webViewRef === view) webViewRef = null
                    runCatching {
                        (view.parent as? ViewGroup)?.removeView(view)
                        view.stopLoading()
                        view.loadUrl("about:blank")
                        view.removeAllViews()
                        view.destroy()
                    }
                }
            )
        }
    }
}

@Composable
private fun ResearchTrailCard(info: ResearchInfo) {
    var expanded by remember(info) { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { expanded = !expanded },
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "Research trail · " + info.branchCount + " branches · " + info.subBranchCount + " follow-ups · " + info.sourceCount + " sources",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse research details" else "Expand research details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    info.branchNames.forEachIndexed { index, name ->
                        Text(
                            text = (index + 1).toString() + ". " + name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Sources are attached below. The answer above is written by your selected AI provider using this research as context.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun distanceBetweenMeters(first: RouteCoordinate, second: RouteCoordinate): Double {
    val results = FloatArray(1)
    Location.distanceBetween(first.latitude, first.longitude, second.latitude, second.longitude, results)
    return results[0].toDouble()
}

private fun distanceToRouteMeters(point: RouteCoordinate, route: List<RouteCoordinate>): Double {
    if (route.isEmpty()) return Double.MAX_VALUE
    return route.minOf { distanceBetweenMeters(point, it) }
}

@SuppressLint("MissingPermission")
private fun lastKnownDeviceLocation(context: android.content.Context): Location? {
    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) return null
    val manager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
    return providers.firstNotNullOfOrNull { provider ->
        runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
    }
}
private fun nextAuroraCompletion(prompt: String): String? {
    val text = prompt.trimEnd()
    if (text.length < 8 || text.endsWith("?") || text.endsWith(".") || text.endsWith("!")) return null
    val lower = text.lowercase(Locale.ROOT)
    return when {
        lower.startsWith("compare ") || lower.contains(" vs ") -> " with a clear comparison table and key differences"
        lower.startsWith("research ") || lower.contains("research on") -> " using reliable sources, recent evidence, and a concise summary"
        lower.startsWith("explain ") || lower.startsWith("what is ") -> " in simple terms, with an example and step-by-step explanation"
        lower.startsWith("write ") || lower.startsWith("draft ") -> " in a clear, natural tone with a strong opening and conclusion"
        lower.startsWith("plan ") -> " with practical steps, a realistic timeline, and useful checkpoints"
        else -> " step by step, with practical examples and a concise summary"
    }
}
