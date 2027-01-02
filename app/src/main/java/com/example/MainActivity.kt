package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.onboarding.AuroraOnboardingActivity
import com.example.assistant.launchAuroraSystemOverlay
import com.example.di.AuroraAppContainer
import com.example.domain.model.OrbState
import com.example.domain.model.OverlayWidgetKind
import com.example.domain.model.WorkspaceView
import com.example.firebase.configureAppCheck
import com.example.ui.AuroraViewModel
import com.example.ui.auth.AuroraAuthScreen
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOut
import com.example.ui.components.AuroraCallReminderStage
import com.example.ui.components.AuroraSidebarContent
import com.example.ui.components.AuroraMobileBottomDock
import com.example.ui.components.AuroraTopHeader
import com.example.ui.components.WorkspaceMemoryDialog
import com.example.ui.overlay.AuroraEdgeGlowFrame
import com.example.ui.screens.ChatWorkspaceScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.PluginsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ThemeStudioScreen
import com.example.ui.screens.UniversalWorkspaceScreen
import com.example.ui.theme.AuroraTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_HANDOFF_PROMPT = "extra_handoff_prompt"
        private const val CRASH_PREFS = "aurora_crash_report"
        private const val KEY_LAST_CRASH = "last_crash_message"
    }

    private var pendingHandoffPrompt by mutableStateOf<String?>(null)
    private var pendingMcpOAuthCallbackUri by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // First-run welcome experience is skippable and shown once per installation.
        // The onboarding Activity records completion before returning to the main app.
        val onboardingPrefs = getSharedPreferences("aurora_onboarding", MODE_PRIVATE)
        val isOnboardingComplete = onboardingPrefs.getBoolean("welcome_seen", false)
        val isOnboardingLaunch = intent?.component?.className == AuroraOnboardingActivity::class.java.name
        if (!isOnboardingComplete && !isOnboardingLaunch) {
            startActivity(Intent(this, AuroraOnboardingActivity::class.java))
            finish()
            return
        }

        val crashPrefs = getSharedPreferences(CRASH_PREFS, MODE_PRIVATE)
        val previousCrash = crashPrefs.getString(KEY_LAST_CRASH, null)

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val message = buildString {
                    append(throwable.javaClass.simpleName)
                    val detail = throwable.localizedMessage ?: throwable.message
                    if (!detail.isNullOrBlank()) append(": ").append(detail)
                }
                crashPrefs.edit().putString(KEY_LAST_CRASH, message).commit()
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }

        val firebaseReady = configureAppCheck(this, intent)
        enableEdgeToEdge()
        extractHandoffPrompt(intent)

        setContent {
            var crashReport by remember { mutableStateOf(previousCrash) }
            if (crashReport != null) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "AURORA Recovered From a Crash",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(12.dp))
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = crashReport.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                        Button(
                            onClick = {
                                crashPrefs.edit().remove(KEY_LAST_CRASH).apply()
                                crashReport = null
                            },
                            modifier = Modifier.testTag("error_fallback_restart")
                        ) {
                            Text("Continue to App")
                        }
                    }
                }
            } else {
                val appCtx = applicationContext
                val container = remember(appCtx) { AuroraAppContainer.getInstance(appCtx) }
                val firebaseAuth = remember(firebaseReady) {
                    if (firebaseReady) runCatching { Firebase.auth }.getOrNull() else null
                }
                val currentUser by if (firebaseAuth != null) {
                    remember(firebaseAuth) { firebaseAuth.authStateFlow() }
                        .collectAsStateWithLifecycle(initialValue = firebaseAuth.currentUser)
                } else {
                    remember { mutableStateOf<com.google.firebase.auth.FirebaseUser?>(null) }
                }

                val themeSettings by container.preferencesRepository.settings
                    .collectAsStateWithLifecycle(initialValue = com.example.data.preferences.UserSettings())

                var isGuestMode by rememberSaveable { mutableStateOf(!firebaseReady) }

                val user = currentUser
                LaunchedEffect(user?.uid) {
                    if (user != null && isGuestMode) {
                        isGuestMode = false
                    }
                }

                if (user == null && !isGuestMode) {
                    AuroraTheme(
                        themeMode = themeSettings.themeMode,
                        largeTextEnabled = themeSettings.largeTextEnabled,
                        highContrastEnabled = themeSettings.highContrastEnabled
                    ) {
                        AuroraAuthScreen(
                            onAuthSuccess = { isGuestMode = false },
                            onContinueAsGuest = { isGuestMode = true }
                        )
                    }
                } else {
                    val activeUid = user?.uid
                    val vmKey = activeUid ?: "guest_workspace"
                    key(vmKey) {
                        val viewModel: AuroraViewModel = viewModel(
                            key = vmKey,
                            factory = AuroraViewModel.factory(appCtx, container, activeUid)
                        )
                        val prompt = pendingHandoffPrompt
                        LaunchedEffect(vmKey, prompt) {
                            if (!prompt.isNullOrBlank()) {
                                pendingHandoffPrompt = null
                                viewModel.sendPrompt(prompt)
                            }
                        }
                        val oauthCallbackUri = pendingMcpOAuthCallbackUri
                        LaunchedEffect(vmKey, oauthCallbackUri) {
                            if (!oauthCallbackUri.isNullOrBlank()) {
                                pendingMcpOAuthCallbackUri = null
                                viewModel.handleMcpOAuthCallback(oauthCallbackUri)
                            }
                        }
                        AuroraApp(
                            viewModel = viewModel,
                            userDisplayName = if (user != null) {
                                user.displayName ?: user.email ?: "Personal Workspace"
                            } else {
                                "Guest Session"
                            },
                            userEmail = user?.email.orEmpty(),
                            isGuest = user == null,
                            onSignOutComplete = { isGuestMode = false },
                            onGuestSignIn = { isGuestMode = false }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractHandoffPrompt(intent)
    }

    private fun extractHandoffPrompt(intent: Intent?) {
        val dataUri = intent?.data
        if (dataUri != null &&
            dataUri.scheme.equals("aurora", ignoreCase = true) &&
            dataUri.host.equals("mcp-oauth", ignoreCase = true)
        ) {
            pendingMcpOAuthCallbackUri = dataUri.toString()
            intent.data = null
        }
        val handoffPrompt = intent?.getStringExtra(EXTRA_HANDOFF_PROMPT)?.trim().orEmpty()
        if (handoffPrompt.isNotEmpty()) {
            intent?.removeExtra(EXTRA_HANDOFF_PROMPT)
            pendingHandoffPrompt = handoffPrompt
        }
    }
}

@Composable
fun AuroraApp(
    viewModel: AuroraViewModel,
    userDisplayName: String = "Personal Workspace",
    userEmail: String = "",
    isGuest: Boolean = false,
    onSignOutComplete: () -> Unit = {},
    onGuestSignIn: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val latestUserPromptForWorkground = uiState.messages.lastOrNull { it.isUser }?.text.orEmpty()
    val userMessageCountForWorkground = uiState.messages.count { it.isUser }
    LaunchedEffect(latestUserPromptForWorkground, userMessageCountForWorkground) {
        if (AuroraWorkgroundIntent.matches(latestUserPromptForWorkground)) {
            viewModel.switchView(WorkspaceView.UNIVERSAL)
        }
    }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val plugins by viewModel.plugins.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val agencyAgents by viewModel.agencyAgents.collectAsStateWithLifecycle()
    val workspaceFiles by viewModel.workspaceFiles.collectAsStateWithLifecycle()
    val phoneCapabilities by viewModel.phoneCapabilities.collectAsStateWithLifecycle()

    val orbState by viewModel.voiceEngine.orbState.collectAsStateWithLifecycle()
    val audioLevel by viewModel.voiceEngine.audioLevel.collectAsStateWithLifecycle()
    val liveTranscript by viewModel.voiceEngine.liveTranscript.collectAsStateWithLifecycle()
    val kokoroStatus by viewModel.kokoroVoiceStatus.collectAsStateWithLifecycle()
    val clonedVoices by viewModel.clonedVoices.collectAsStateWithLifecycle()
    val voiceCloneRecorderState by viewModel.voiceCloneRecorderState.collectAsStateWithLifecycle()
    val pendingOAuthUrl by viewModel.pendingMcpOAuthLaunchUrl.collectAsStateWithLifecycle()

    LaunchedEffect(pendingOAuthUrl) {
        val targetUrl = pendingOAuthUrl
        if (!targetUrl.isNullOrBlank()) {
            viewModel.consumePendingMcpOAuthLaunchUrl()
            val parsed = runCatching { Uri.parse(targetUrl) }.getOrNull()
            if (parsed != null && (parsed.scheme == "https" || parsed.scheme == "http")) {
                val browserIntent = Intent(Intent.ACTION_VIEW, parsed).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(browserIntent) }
            }
        }
    }

    val allProviders = listOf(
        com.example.domain.model.AiProviderSpec("auto", "Auto-Route", "Adaptive Router", "Smart routing across Google Gemini, live cards & device tools", true)
    ) + uiState.providerOrder
    val selectedProviderLabel = allProviders.find { it.id == settings.selectedProviderId }?.label ?: "Google Gemini"
    val activePluginCount = plugins.count { it.enabled }

    val initials = remember(userDisplayName) {
        val parts = userDisplayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "AU"
        }
    }

    AuroraTheme(
        themeMode = settings.themeMode,
        themePreset = settings.themePreset,
        largeTextEnabled = settings.largeTextEnabled,
        highContrastEnabled = settings.highContrastEnabled
    ) {
        val isDark = MaterialTheme.colorScheme.surface.red < 0.5f

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 900.dp
            val drawerState = rememberDrawerState(DrawerValue.Closed)

            if (uiState.activeView != WorkspaceView.CHAT) {
                BackHandler { viewModel.switchView(WorkspaceView.CHAT) }
            }

            val sidebarContent: @Composable ((() -> Unit)?) -> Unit = { closeDrawer ->
                AuroraSidebarContent(
                    activeView = uiState.activeView,
                    selectedProviderId = settings.selectedProviderId,
                    providers = allProviders,
                    activePluginCount = activePluginCount,
                    conversations = conversations,
                    historySearchQuery = uiState.historySearchQuery,
                    onHistorySearchChange = viewModel::updateHistorySearch,
                    onNewChat = {
                        viewModel.startNewChat()
                        closeDrawer?.invoke()
                    },
                    onSelectProvider = viewModel::setSelectedProvider,
                    onSelectView = { view ->
                        viewModel.switchView(view)
                        closeDrawer?.invoke()
                    },
                    onLaunchStudio = { prompt ->
                        viewModel.sendPrompt(prompt)
                        closeDrawer?.invoke()
                    },
                    onOpenConversation = { conv ->
                        viewModel.openConversation(conv)
                        closeDrawer?.invoke()
                    },
                    onTogglePin = viewModel::togglePinConversation,
                    onDeleteConversation = viewModel::deleteConversation,
                    userDisplayName = userDisplayName,
                    userInitials = initials,
                    isGuest = isGuest,
                    onGuestSignIn = {
                        closeDrawer?.invoke()
                        onGuestSignIn()
                    },
                    onCloseSidebar = closeDrawer
                )
            }

            val workspaceMain: @Composable () -> Unit = {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.End) {
                        androidx.compose.material3.TextButton(onClick = { context.startActivity(Intent(context, com.example.ui.identity.AuroraIdentityStudioActivity::class.java)) }) {
                            Text("✦ Identity Studio", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    AuroraTopHeader(
                        activeView = uiState.activeView,
                        selectedProviderLabel = selectedProviderLabel,
                        showMenuButton = !isWideScreen,
                        showMemoryPill = uiState.showMemoryPill,
                        hasArtifact = uiState.activeArtifact != null && uiState.activeView == WorkspaceView.CHAT,
                        isDarkTheme = isDark,
                        onOpenMenu = { scope.launch { drawerState.open() } },
                        onOpenMemoryDialog = { viewModel.setMemoryDialogVisible(true) },
                        onDismissMemoryPill = viewModel::dismissMemoryPill,
                        onOpenOverlay = {
                            launchAuroraSystemOverlay(context)
                        },
                        onOpenAccessibility = {
                            launchAuroraSystemOverlay(context, openAccessibilityMenu = true)
                        },
                        onOpenBrowser = {
                            viewModel.sendPrompt("Open web workground")
                        },
                        onToggleCanvas = viewModel::toggleDrawer,
                        onToggleTheme = viewModel::toggleLightDarkTheme
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        Box(modifier = Modifier.fillMaxSize()) {
                        val hasWorkspaceRun = uiState.messages.any { it.isUser } &&
                            uiState.messages.any { !it.isUser }
                        if (uiState.activeView != WorkspaceView.UNIVERSAL && hasWorkspaceRun) {
                            Button(
                                onClick = { viewModel.switchView(WorkspaceView.UNIVERSAL) },
                                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                            ) {
                                Text(if (uiState.isStreaming) "View live workspace" else "Open workspace")
                            }
                        }
                        when (uiState.activeView) {
                            WorkspaceView.UNIVERSAL -> {
                                val latestUserPrompt = uiState.messages.lastOrNull { it.isUser }?.text.orEmpty()
                                val latestAssistant = uiState.messages.lastOrNull { !it.isUser }
                                UniversalWorkspaceScreen(
                                    taskPrompt = latestUserPrompt,
                                    liveResponse = latestAssistant?.text.orEmpty(),
                                    thinkingLabel = latestAssistant?.thinkingLabel.orEmpty(),
                                    isWorking = uiState.isStreaming,
                                    onBackToChat = { viewModel.switchView(WorkspaceView.CHAT) },
                                    block = latestAssistant?.block,
                                    telemetry = telemetry,
                                    onOpenArtifact = viewModel::openCanvasArtifact,
                                    onFollowUpPrompt = { prompt -> viewModel.sendPrompt(prompt) },
                                    onSpeakText = { text ->
                                        viewModel.voiceEngine.speak(
                                            text = text,
                                            speed = settings.speechSpeed,
                                            autoRead = true,
                                            voiceName = settings.selectedVoice
                                        )
                                    },
                                    onExecuteDeviceAction = { cmd, param ->
                                        viewModel.executeDeviceCommand(cmd, param, speakResult = true)
                                    },
                                    onRefreshLiveCards = {
                                        latestAssistant?.id?.let(viewModel::refreshChatLiveCards)
                                    },
                                    routeInfo = latestAssistant?.routeInfo,
                                    sources = latestAssistant?.sources.orEmpty(),
                                    followups = latestAssistant?.followups.orEmpty(),
                                    onOpenSource = { url ->
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    },
                                    conversations = conversations,
                                    memories = memories,
                                    plugins = plugins,
                                    agents = agencyAgents,
                                    workspaceFiles = workspaceFiles,
                                    phoneCapabilities = phoneCapabilities,
                                    onRefreshCapabilities = { viewModel.refreshPhoneCapabilities() },
                                    onOpenConversation = viewModel::openConversation
                                )
                            }
                            WorkspaceView.CHAT -> {
                                ChatWorkspaceScreen(
                                    messages = uiState.messages,
                                    composerText = uiState.composerText,
                                    attachedFiles = uiState.attachedFiles,
                                    isStreaming = uiState.isStreaming,
                                    showSlashMenu = uiState.showSlashMenu,
                                    orbState = orbState,
                                    liveVoiceTranscript = liveTranscript,
                                    liveVoiceModeEnabled = uiState.liveVoiceModeEnabled,
                                    replyFontFamilyKey = settings.replyFontFamily,
                                    replyTextSizeSp = settings.replyTextSizeSp,
                                    replyTextColorKey = settings.replyTextColorKey,
                                    onSetReplyFontFamily = viewModel::setReplyFontFamily,
                                    onSetReplyTextSizeSp = viewModel::setReplyTextSizeSp,
                                    onSetReplyTextColorKey = viewModel::setReplyTextColorKey,
                                    deviceTelemetry = telemetry,
                                    activeArtifact = uiState.activeArtifact,
                                    isDrawerOpen = uiState.isDrawerOpen,
                                    isWideScreen = isWideScreen,
                                    onComposerChange = viewModel::updateComposerText,
                                    onSendPrompt = { viewModel.sendPrompt(it) },
                                    onStopStreaming = viewModel::stopStreaming,
                                    onStarterOverlayClick = {
                                        launchAuroraSystemOverlay(context, widgetKind = OverlayWidgetKind.EARTH_WEATHER)
                                    },
                                    onToggleSlashMenu = { viewModel.toggleSlashMenu() },
                                    onSelectSlashCommand = viewModel::selectSlashCommand,
                                    onAddAttachment = viewModel::addAttachment,
                                    onRemoveAttachment = viewModel::removeAttachment,
                                    onStartVoiceInput = {
                                        viewModel.voiceEngine.startListening(settings.language, settings.wakeHapticsEnabled)
                                    },
                                    onToggleLiveVoiceMode = viewModel::toggleLiveVoiceMode,
                                    onInterruptVoice = viewModel::interruptVoicePlayback,
                                    onOpenArtifact = viewModel::openCanvasArtifact,
                                    onCloseDrawer = viewModel::closeDrawer,
                                    onRefineSlides = viewModel::refineSlidesArtifact,
                                    onRegenerate = viewModel::regenerateMessage,
                                    onSpeakText = { text ->
                                        viewModel.voiceEngine.speak(
                                            text = text,
                                            speed = settings.speechSpeed,
                                            autoRead = true,
                                            voiceName = settings.selectedVoice
                                        )
                                    },
                                    onExecuteDeviceAction = { cmd, param ->
                                        viewModel.executeDeviceCommand(cmd, param, speakResult = true)
                                    },
                                    onRefreshLiveCards = { msgId -> viewModel.refreshChatLiveCards(msgId) },
                                    slidesExportStatus = viewModel.slidesExportStatus.collectAsStateWithLifecycle().value,
                                    onExportSlides = viewModel::exportSlidesDeck,
                                    agencyAgents = viewModel.agencyAgents.collectAsStateWithLifecycle().value,
                                    agencyUserId = viewModel.signedInUserId,
                                    agencySyncState = viewModel.agencySyncState.collectAsStateWithLifecycle().value,
                                    squadRunState = viewModel.squadRunState.collectAsStateWithLifecycle().value,
                                    agencySquadModeEnabled = viewModel.agencySquadModeEnabled.collectAsStateWithLifecycle().value,
                                    onToggleSquadMode = viewModel::toggleAgencySquadMode,
                                    onDismissSquadProgress = viewModel::dismissSquadProgress,
                                    onSyncAgencyAgents = viewModel::syncAgencyAgents,
                                    onDismissAgencySyncStatus = viewModel::dismissAgencySyncStatus,
                                    onCreateCustomAgent = viewModel::createCustomAgent,
                                    onDeleteCustomAgent = viewModel::deleteCustomAgent
                                )
                            }

                            WorkspaceView.EXPLORE -> {
                                ExploreScreen(
                                    templates = viewModel.exploreTemplates,
                                    trending = viewModel.trendingWorkflows,
                                    searchQuery = uiState.exploreSearchQuery,
                                    activeCategory = uiState.activeExploreCategory,
                                    onSearchChange = viewModel::updateExploreSearch,
                                    onCategoryChange = viewModel::selectExploreCategory,
                                    onTryInChat = { prompt -> viewModel.sendPrompt(prompt) }
                                )
                            }

                            WorkspaceView.PLUGINS -> {
                                val mcpServers by viewModel.mcpServers.collectAsStateWithLifecycle()
                                val workspaceFiles by viewModel.workspaceFiles.collectAsStateWithLifecycle()
                                val mcpActionStatus by viewModel.mcpActionStatus.collectAsStateWithLifecycle()
                                PluginsScreen(
                                    plugins = plugins,
                                    mcpServers = mcpServers,
                                    builtInTools = viewModel.builtInMcpTools,
                                    essentialPresets = viewModel.essentialMcpPresets,
                                    workspaceFiles = workspaceFiles,
                                    mcpActionStatus = mcpActionStatus,
                                    searchQuery = uiState.pluginsSearchQuery,
                                    activeCategory = uiState.activePluginCategory,
                                    showMcpDialog = uiState.showMcpDialog,
                                    onSearchChange = viewModel::updatePluginsSearch,
                                    onCategoryChange = viewModel::selectPluginCategory,
                                    onTogglePlugin = viewModel::togglePlugin,
                                    onOpenMcpDialog = { viewModel.setMcpDialogVisible(true) },
                                    onCloseMcpDialog = { viewModel.setMcpDialogVisible(false) },
                                    onAddCustomMcp = viewModel::addCustomMcp,
                                    onConnectPreset = viewModel::connectMcpPreset,
                                    onImportMcpJson = viewModel::importMcpServersJson,
                                    onExportMcpJson = viewModel::getExportedMcpServersJson,
                                    onSetMcpLoadingMode = viewModel::setMcpLoadingMode,
                                    onOpenWorkspacePreview = viewModel::openWorkspacePreview,
                                    onClearWorkspace = viewModel::clearWorkspace,
                                    onDismissMcpStatus = viewModel::clearMcpActionStatus,
                                    onTestMcpServer = viewModel::testMcpServer,
                                    onToggleMcpServer = viewModel::toggleMcpServer,
                                    onRemoveMcpServer = viewModel::removeMcpServer,
                                    onTryToolPrompt = { prompt -> viewModel.sendPrompt(prompt) }
                                )
                            }

                            WorkspaceView.THEMES -> {
                                ThemeStudioScreen(themeMode = settings.themeMode, selectedPreset = settings.themePreset, onSetThemeMode = viewModel::setThemeMode, onSetThemePreset = viewModel::setThemePreset)
                            }

                            WorkspaceView.SETTINGS -> {
                                SettingsScreen(
                                    settings = settings,
                                    telemetry = telemetry,
                                    activeTab = if (isWideScreen && uiState.activeSettingsTab == "overview") "router" else uiState.activeSettingsTab,
                                    providers = uiState.providerOrder,
                                    conversations = conversations,
                                    onSelectTab = viewModel::selectSettingsTab,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSetThemePreset = viewModel::setThemePreset,
                                    onSetResponseStyle = viewModel::setResponseStyle,
                                    onSetRoutingStrategy = viewModel::setRoutingStrategy,
                                    onToggleProvider = viewModel::toggleProviderEnabled,
                                    onMoveProvider = viewModel::moveProvider,
                                    onSetVoice = viewModel::setSelectedVoice,
                                    onSetSpeechSpeed = viewModel::setSpeechSpeed,
                                    onSetAutoRead = viewModel::setAutoReadResponses,
                                    onSetScreenContext = viewModel::setScreenContextEnabled,
                                    onSetWakeHaptics = viewModel::setWakeHapticsEnabled,
                                    onSetSavedMemories = viewModel::setSavedMemoriesEnabled,
                                    onSetLargeText = viewModel::setLargeTextEnabled,
                                    onSetHighContrast = viewModel::setHighContrastEnabled,
                                    onSetQuickOverlayNotif = { enabled ->
                                        viewModel.setQuickOverlayNotificationEnabled(context, enabled)
                                    },
                                    onExecuteDeviceAction = { cmd, param ->
                                        viewModel.executeDeviceCommand(cmd, param, speakResult = true)
                                    },
                                    onLaunchOverlayTest = {
                                        launchAuroraSystemOverlay(context)
                                    },
                                    onOpenOverlayAccessibility = {
                                        launchAuroraSystemOverlay(context, openAccessibilityMenu = true)
                                    },
                                    onOpenAssistantSystemSettings = { viewModel.openAndroidAssistantSettings(context) },
                                    onOpenSystemAccessibilitySettings = { context.startActivity(Intent(context, com.example.assistant.AuroraPermissionCenterActivity::class.java)) },
                                    onClearHistory = viewModel::clearHistory,
                                    userEmail = userEmail,
                                    isGuest = isGuest,
                                    onSignOut = {
                                        signOut(credentialManager, scope, onSignOutComplete)
                                    },
                                    onGuestSignIn = onGuestSignIn,
                                    kokoroStatus = kokoroStatus,
                                    onDownloadKokoroVoice = viewModel::prepareKokoroVoice,
                                    onRemoveKokoroVoice = viewModel::removeKokoroVoice,
                                    onTestNeuralVoice = viewModel::testKokoroVoice,
                                    onSetReplyFontFamily = viewModel::setReplyFontFamily,
                                    onSetReplyTextSizeSp = viewModel::setReplyTextSizeSp,
                                    onSetReplyTextColorKey = viewModel::setReplyTextColorKey,
                                    onSetEmojisEnabled = viewModel::setEmojisEnabled,
                                    clonedVoices = clonedVoices,
                                    voiceCloneRecorderState = voiceCloneRecorderState,
                                    onStartVoiceCloneRecording = viewModel::startVoiceCloneRecording,
                                    onStopVoiceCloneRecordingAndSave = { name -> viewModel.stopVoiceCloneRecordingAndSave(name) },
                                    onCancelVoiceCloneRecording = viewModel::cancelVoiceCloneRecording,
                                    onDeleteClonedVoice = viewModel::deleteClonedVoice,
                                    onPreviewClonedVoice = viewModel::previewClonedVoiceSample,
                                    onOpenThemeStudio = { viewModel.switchView(WorkspaceView.THEMES) }
                                )
                            }
                        }
                        }
                        if (!isWideScreen && uiState.activeView != WorkspaceView.UNIVERSAL) {
                            AuroraMobileBottomDock(
                                activeView = uiState.activeView,
                                onSelectView = viewModel::switchView,
                                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)
                            )
                        }
                    }
                }
            }

            if (isWideScreen) {
                Row(modifier = Modifier.fillMaxSize()) {
                    sidebarContent(null)
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        workspaceMain()
                    }
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet {
                            sidebarContent {
                                scope.launch { drawerState.close() }
                            }
                        }
                    }
                ) {
                    workspaceMain()
                }
            }

            if (uiState.showMemoryDialog) {
                WorkspaceMemoryDialog(
                    memories = memories,
                    onDismiss = { viewModel.setMemoryDialogVisible(false) },
                    onSave = viewModel::saveWorkspaceMemory,
                    onDelete = viewModel::deleteWorkspaceMemory
                )
            }

            uiState.pendingPhoneAction?.let { pending ->
                AlertDialog(
                    onDismissRequest = viewModel::rejectPendingPhoneAction,
                    title = { Text("Approve AURORA action?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(pending.policy.label, style = MaterialTheme.typography.titleMedium)
                            Text(pending.details, style = MaterialTheme.typography.bodyMedium)
                            Text(pending.policy.confirmationReason, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Nothing happens until you approve.",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    },
                    confirmButton = {
                        Button(onClick = viewModel::approvePendingPhoneAction) {
                            Text("Approve")
                        }
                    },
                    dismissButton = {
                        Button(onClick = viewModel::rejectPendingPhoneAction) {
                            Text("Cancel")
                        }
                    }
                )
            }

            val callSession = uiState.overlay.activeCallSession
            val showEdgeGlow = orbState == OrbState.LISTENING ||
                orbState == OrbState.SPEAKING ||
                callSession != null ||
                uiState.overlay.isVisible

            if (callSession != null) {
                AuroraCallReminderStage(
                    session = callSession,
                    audioLevel = audioLevel,
                    isMuted = uiState.overlay.isCallMuted,
                    onAnswer = { viewModel.answerVoiceCall() },
                    onDecline = { viewModel.declineVoiceCall() },
                    onSnooze = { viewModel.snoozeVoiceCall(5) },
                    onEndCall = { viewModel.endVoiceCall() },
                    onToggleMute = { viewModel.toggleCallMute() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            AnimatedVisibility(
                visible = showEdgeGlow,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                AuroraEdgeGlowFrame(
                    orbState = orbState,
                    audioLevel = audioLevel,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
