package com.example.ui.overlay

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.example.data.preferences.UserSettings
import com.example.domain.model.DeviceTelemetryState
import com.example.domain.model.DynamicLiveCard
import com.example.domain.model.OrbState
import com.example.domain.model.OverlaySheetMode
import com.example.domain.model.PinnedUtilityTemplate
import com.example.domain.model.VoiceCommandUiState
import com.example.ui.OverlayUiState
import com.example.ui.components.AuroraAccessibilityMenu
import com.example.ui.components.AuroraCallReminderStage
import com.example.ui.components.DynamicLiveCardItem
import com.example.ui.components.FluidAuroraOrb
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.MonoTextStyle

@Composable
fun AuroraAmbientOverlay(
    overlayState: OverlayUiState,
    settings: UserSettings = UserSettings(),
    telemetry: DeviceTelemetryState = DeviceTelemetryState(),
    orbState: OrbState,
    audioLevel: Float,
    liveTranscript: String,
    statusMessage: String,
    voiceCommandState: VoiceCommandUiState = VoiceCommandUiState(),
    isWakeWordListening: Boolean = false,
    utilityCatalog: List<PinnedUtilityTemplate> = emptyList(),
    isPresenterCardPinned: (DynamicLiveCard) -> Boolean = { false },
    onClose: () -> Unit,
    onOpenSheet: (OverlaySheetMode) -> Unit = {},
    onCloseSheet: () -> Unit = {},
    onNextSlide: () -> Unit = {},
    onPrevSlide: () -> Unit = {},
    onGoToSlide: (Int) -> Unit = {},
    onTogglePinPresenterCard: (DynamicLiveCard) -> Unit = {},
    onToggleUtilityPin: (String) -> Unit = {},
    onLaunchUtility: (PinnedUtilityTemplate) -> Unit = {},
    onLaunchCustomPinnedCard: (DynamicLiveCard) -> Unit = {},
    onDismissPresenter: () -> Unit = {},
    onSelectCity: (String) -> Unit,
    onOrbClick: (Boolean) -> Unit,
    onStartListening: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onExecuteDeviceAction: (String, String) -> Unit = { _, _ -> },
    onRefreshLiveData: () -> Unit = {},
    onToggleLargeText: (Boolean) -> Unit = {},
    onToggleHighContrast: (Boolean) -> Unit = {},
    onToggleAutoRead: (Boolean) -> Unit = {},
    onToggleWakeHaptics: (Boolean) -> Unit = {},
    onToggleWakeWord: (Boolean, Boolean) -> Unit = { _, _ -> },
    onToggleQuickOverlayNotif: (Boolean) -> Unit = {},
    onReadScreenAloud: (String) -> Unit = {},
    onTranslateScreen: (String) -> Unit = {},
    onAnalyzeScreen: (String) -> Unit = {},
    onOpenAssistantSettings: () -> Unit = {},
    onOpenSystemAccessibilitySettings: () -> Unit = {},
    onAnswerCall: () -> Unit = {},
    onDeclineCall: () -> Unit = {},
    onSnoozeCall: () -> Unit = {},
    onEndCall: () -> Unit = {},
    onToggleCallMute: () -> Unit = {},
    onHandoffToApp: (String) -> Unit
) {
    val context = LocalContext.current
    var quickAskText by remember { mutableStateOf("") }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartListening()
    }

    val hasAudioPermission = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    fun readClipboardSnippet(): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip: ClipData? = cm?.primaryClip
        return clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    }

    BackHandler {
        when {
            overlayState.activeCallSession != null -> onDeclineCall()
            overlayState.activeSheet != OverlaySheetMode.NONE -> onCloseSheet()
            overlayState.isPresenterVisible -> onDismissPresenter()
            else -> onClose()
        }
    }

    val dockSurface = Color(0xEE0D1220)
    val glassBorder = Color(0x5594A3B8)
    val primaryText = Color(0xFFF8FAFC)
    val secondaryText = Color(0xFFCBD5E1)
    val totalPinnedCount = settings.pinnedUtilityIds.size + overlayState.customPinnedCards.size

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle bottom-only vignette gradient leaving 85-90% of screen crystal clear & unobstructed
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x66060914),
                            Color(0xBA060914)
                        )
                    )
                )
        )

        // Full-Screen Siri / Apple Intelligence Rainbow Edge Glow
        AuroraEdgeGlowFrame(
            orbState = orbState,
            audioLevel = audioLevel,
            modifier = Modifier.fillMaxSize()
        )

        // Unobtrusive Top-Right Exit Control
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xAA0F1322),
                border = BorderStroke(1.dp, glassBorder),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("overlay_close_button")
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close AURORA overlay",
                        tint = primaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Bottom Presenter Stage + Spoken Caption + Minimalist Dock
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 580.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Slide-Up Drawers ("Pin Anything" Drawer or Android Accessibility Menu)
                AnimatedVisibility(
                    visible = overlayState.activeSheet != OverlaySheetMode.NONE,
                    enter = slideInVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        initialOffsetY = { it / 3 }
                    ) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut()
                ) {
                    Box(modifier = Modifier.padding(bottom = 10.dp)) {
                        when (overlayState.activeSheet) {
                            OverlaySheetMode.PINNED_DRAWER -> {
                                PinnedCardsDrawerSheet(
                                    utilityCatalog = utilityCatalog,
                                    pinnedUtilityIds = settings.pinnedUtilityIds,
                                    customPinnedCards = overlayState.customPinnedCards,
                                    onToggleUtilityPin = onToggleUtilityPin,
                                    onUnpinCustomCard = onTogglePinPresenterCard,
                                    onLaunchUtility = onLaunchUtility,
                                    onLaunchCustomCard = onLaunchCustomPinnedCard,
                                    onCloseDrawer = onCloseSheet
                                )
                            }
                            OverlaySheetMode.ACCESSIBILITY_MENU -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 520.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    AuroraAccessibilityMenu(
                                        settings = settings,
                                        telemetry = telemetry,
                                        onExecuteCommand = onExecuteDeviceAction,
                                        onToggleLargeText = onToggleLargeText,
                                        onToggleHighContrast = onToggleHighContrast,
                                        onToggleAutoRead = onToggleAutoRead,
                                        onToggleWakeHaptics = onToggleWakeHaptics,
                                        onToggleQuickOverlayNotif = onToggleQuickOverlayNotif,
                                        onOpenAssistantSettings = onOpenAssistantSettings,
                                        onOpenSystemAccessibilitySettings = onOpenSystemAccessibilitySettings,
                                        onTriggerVoiceWake = {
                                            onCloseSheet()
                                            if (hasAudioPermission) {
                                                onStartListening()
                                            } else {
                                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        isWakeWordListening = isWakeWordListening,
                                        onToggleWakeWord = onToggleWakeWord,
                                        onReadScreenAloud = { onReadScreenAloud(readClipboardSnippet()) },
                                        onTranslateScreen = { onTranslateScreen(readClipboardSnippet()) },
                                        onAnalyzeScreen = { onAnalyzeScreen(readClipboardSnippet()) },
                                        onOpenFullStudio = { onHandoffToApp("") },
                                        onCloseMenu = onCloseSheet,
                                        darkGlassStyle = true
                                    )
                                }
                            }
                            OverlaySheetMode.NONE -> Unit
                        }
                    }
                }

                // Single-Card Presenter Stage (shows ONLY when triggered & no drawer open)
                val cards = overlayState.presenterCards
                val showPresenter = overlayState.isPresenterVisible &&
                    cards.isNotEmpty() &&
                    overlayState.activeSheet == OverlaySheetMode.NONE

                AnimatedVisibility(
                    visible = showPresenter,
                    enter = fadeIn() + scaleIn(initialScale = 0.94f),
                    exit = fadeOut() + scaleOut(targetScale = 0.94f)
                ) {
                    val safeIdx = overlayState.presenterIndex.coerceIn(0, (cards.size - 1).coerceAtLeast(0))
                    var dragDelta by remember(safeIdx, cards.size) { mutableFloatStateOf(0f) }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .pointerInput(safeIdx, cards.size) {
                                if (cards.size > 1) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            if (dragDelta < -70f) onNextSlide()
                                            else if (dragDelta > 70f) onPrevSlide()
                                            dragDelta = 0f
                                        },
                                        onDragCancel = { dragDelta = 0f },
                                        onHorizontalDrag = { _, delta -> dragDelta += delta }
                                    )
                                }
                            }
                            .testTag("presenter_card_stage")
                    ) {
                        AnimatedContent(
                            targetState = safeIdx,
                            transitionSpec = {
                                val forward = targetState >= initialState
                                (slideInHorizontally(
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ) { width -> if (forward) width / 2 else -width / 2 } + fadeIn() + scaleIn(initialScale = 0.95f))
                                    .togetherWith(
                                        slideOutHorizontally { width -> if (forward) -width / 2 else width / 2 } +
                                            fadeOut() + scaleOut(targetScale = 0.95f)
                                    )
                            },
                            label = "presenter_slide_transition"
                        ) { slideIdx ->
                            val currentCard = cards[slideIdx]
                            DynamicLiveCardItem(
                                card = currentCard,
                                telemetry = telemetry,
                                focusSecondsRemaining = overlayState.focusSecondsRemaining,
                                onExecuteAction = onExecuteDeviceAction,
                                onRefresh = onRefreshLiveData,
                                onHandoff = onHandoffToApp,
                                darkGlassStyle = true,
                                isPinned = isPresenterCardPinned(currentCard),
                                onTogglePin = { onTogglePinPresenterCard(currentCard) },
                                onDismiss = onDismissPresenter,
                                onSelectCity = onSelectCity,
                                footerContent = if (cards.size > 1) {
                                    {
                                        PresenterSlideControlsRow(
                                            currentIndex = slideIdx,
                                            totalCount = cards.size,
                                            onPrev = onPrevSlide,
                                            onNext = onNextSlide,
                                            onSelectDot = onGoToSlide,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }

                // Live Spoken Subtitle / Voice Transcript Caption above Orb
                val captionText = when {
                    orbState == OrbState.LISTENING && liveTranscript.isNotBlank() -> "\"$liveTranscript\""
                    overlayState.spokenCaption.isNotBlank() -> overlayState.spokenCaption
                    else -> statusMessage
                }
                Surface(
                    shape = CircleShape,
                    color = Color(0xDC0B1020),
                    border = BorderStroke(1.dp, glassBorder),
                    modifier = Modifier.padding(horizontal = 20.dp)
                ) {
                    Text(
                        text = captionText,
                        style = if (overlayState.spokenCaption.isNotBlank() || liveTranscript.isNotBlank()) {
                            MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp)
                        } else {
                            MonoTextStyle.copy(fontSize = 11.sp)
                        },
                        color = if (orbState == OrbState.LISTENING && liveTranscript.isNotBlank()) {
                            AuroraColors.OrbCyan
                        } else {
                            primaryText.copy(alpha = 0.94f)
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                            .testTag("overlay_spoken_caption")
                    )
                }

                Spacer(Modifier.height(2.dp))

                // Orb straddling the top edge of the minimalist dock (matching mockup)
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    // Minimalist Bottom Glass Dock (Pinned Cards + Compact Composer Pill + Accessibility)
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = dockSurface,
                        border = BorderStroke(1.dp, glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp)
                            .testTag("overlay_bottom_dock")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // 1. Pinned Cards Drawer Trigger Icon + Badge
                            DockMenuButton(
                                icon = Icons.Default.FolderCopy,
                                label = "Pinned Cards",
                                badgeCount = totalPinnedCount,
                                isActive = overlayState.activeSheet == OverlaySheetMode.PINNED_DRAWER,
                                isCyanAccent = true,
                                testTag = "overlay_pinned_drawer_button",
                                onClick = { onOpenSheet(OverlaySheetMode.PINNED_DRAWER) }
                            )

                            // 2. Compact Glass Composer Pill ("Ask AURORA... or talk")
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    1.dp,
                                    if (orbState == OrbState.LISTENING) AuroraColors.OrbCyan.copy(alpha = 0.7f) else glassBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (quickAskText.isEmpty()) {
                                            Text(
                                                text = "Ask AURORA... or talk",
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                                color = secondaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = quickAskText,
                                            onValueChange = { quickAskText = it },
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 13.sp,
                                                color = primaryText
                                            ),
                                            cursorBrush = SolidColor(AuroraColors.OrbCyan),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                            keyboardActions = KeyboardActions(
                                                onSend = {
                                                    if (quickAskText.isNotBlank()) {
                                                        onSubmitQuery(quickAskText)
                                                        quickAskText = ""
                                                    }
                                                }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("overlay_quick_ask_input")
                                        )
                                    }

                                    if (quickAskText.isNotBlank()) {
                                        IconButton(
                                            onClick = {
                                                onSubmitQuery(quickAskText)
                                                quickAskText = ""
                                            },
                                            modifier = Modifier.testTag("overlay_ask_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = "Send query",
                                                tint = AuroraColors.OrbCyan,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {
                                                if (hasAudioPermission) {
                                                    onStartListening()
                                                } else {
                                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            modifier = Modifier.testTag("overlay_mic_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Mic,
                                                contentDescription = "Listen for voice command",
                                                tint = if (orbState == OrbState.LISTENING) AuroraColors.OrbCyan else secondaryText,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. Android Accessibility & Wake-Word Menu Icon
                            DockMenuButton(
                                icon = Icons.Default.AccessibilityNew,
                                label = "Accessibility",
                                badgeCount = if (settings.wakeWordEnabled) 1 else 0,
                                isWakeBadge = settings.wakeWordEnabled,
                                isActive = overlayState.activeSheet == OverlaySheetMode.ACCESSIBILITY_MENU,
                                isCyanAccent = false,
                                testTag = "overlay_accessibility_shortcut",
                                onClick = { onOpenSheet(OverlaySheetMode.ACCESSIBILITY_MENU) }
                            )
                        }
                    }

                    // Centered Fluid Aurora Orb straddling the top edge of the dock
                    FluidAuroraOrb(
                        orbState = orbState,
                        audioLevel = audioLevel,
                        onClick = {
                            if (!hasAudioPermission && orbState == OrbState.IDLE) {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                onOrbClick(hasAudioPermission)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-14).dp)
                            .zIndex(2f)
                    )
                }
            }
        }

        val callSession = overlayState.activeCallSession
        if (callSession != null) {
            AuroraCallReminderStage(
                session = callSession,
                audioLevel = audioLevel,
                isMuted = overlayState.isCallMuted,
                onAnswer = onAnswerCall,
                onDecline = onDeclineCall,
                onSnooze = onSnoozeCall,
                onEndCall = onEndCall,
                onToggleMute = onToggleCallMute,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(10f)
            )
        }
    }
}

@Composable
private fun DockMenuButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    badgeCount: Int,
    isActive: Boolean,
    isCyanAccent: Boolean,
    isWakeBadge: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) AuroraColors.OrbCobalt.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, if (isActive) AuroraColors.OrbCyan.copy(alpha = 0.7f) else Color(0x2894A3B8)),
        modifier = Modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (isActive) AuroraColors.OrbCyan else Color(0xFFE2E8F0),
                        modifier = Modifier.size(20.dp)
                    )
                    if (isWakeBadge) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-2).dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(AuroraColors.OrbEmerald)
                        )
                    } else if (badgeCount > 0 && isCyanAccent) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 6.dp, y = (-4).dp)
                                .size(15.dp)
                                .clip(CircleShape)
                                .background(AuroraColors.OrbCyan)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "$badgeCount pinned",
                                tint = Color(0xFF04101D),
                                modifier = Modifier.size(9.dp)
                            )
                        }
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = Color(0xFFCBD5E1),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PresenterSlideControlsRow(
    currentIndex: Int,
    totalCount: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSelectDot: (Int) -> Unit,
    primaryText: Color,
    secondaryText: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPrev,
            enabled = currentIndex > 0,
            modifier = Modifier.testTag("presenter_prev_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Previous slide",
                tint = if (currentIndex > 0) primaryText else secondaryText.copy(alpha = 0.55f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(totalCount) { idx ->
                    val selected = idx == currentIndex
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(if (selected) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else secondaryText.copy(alpha = 0.6f))
                            .clickable { onSelectDot(idx) }
                    )
                }
            }
            Text(
                text = "${currentIndex + 1} of $totalCount",
                style = MonoTextStyle.copy(fontSize = 10.sp),
                color = secondaryText
            )
        }

        IconButton(
            onClick = onNext,
            enabled = currentIndex < totalCount - 1,
            modifier = Modifier.testTag("presenter_next_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Next slide",
                tint = if (currentIndex < totalCount - 1) primaryText else secondaryText.copy(alpha = 0.35f)
            )
        }
    }
}
