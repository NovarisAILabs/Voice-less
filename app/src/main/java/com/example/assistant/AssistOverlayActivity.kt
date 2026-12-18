package com.example.assistant

import android.Manifest
import android.app.SearchManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.MainActivity
import com.example.di.AuroraAppContainer
import com.example.domain.model.OverlayWidgetKind
import com.example.firebase.configureAppCheck
import com.example.ui.AuroraViewModel
import com.example.ui.auth.authStateFlow
import com.example.ui.overlay.AuroraAmbientOverlay
import com.example.ui.theme.AuroraTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * Translucent Android Default Assistant / Voice Command System Overlay Activity.
 * Displays over other apps when invoked via ACTION_ASSIST, ACTION_VOICE_COMMAND,
 * Quick Settings Tile, Persistent Shade Shortcut, or any AURORA "Overlay" button.
 */
class AssistOverlayActivity : ComponentActivity() {
    private var incomingAssistQuery by mutableStateOf<String?>(null)
    private var requestedWidgetKind by mutableStateOf<OverlayWidgetKind?>(null)
    private var launchEpoch by mutableStateOf(0)
    private var screenCaptureResultHandler: ((String?, String?) -> Unit)? = null
    private var screenCaptureFrameHandler: ((String) -> Unit)? = null
    private var screenCaptureAudioHandler: ((String) -> Unit)? = null
    private var liveScreenShareRequested by mutableStateOf(false)

    private val screenCaptureReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ScreenCaptureService.ACTION_FRAME_AVAILABLE -> {
                    intent.getStringExtra(ScreenCaptureService.EXTRA_FILE_PATH)?.let { path ->
                        screenCaptureFrameHandler?.invoke(path)
                    }
                }
                ScreenCaptureService.ACTION_AUDIO_AVAILABLE -> {
                    intent.getStringExtra(ScreenCaptureService.EXTRA_AUDIO_FILE_PATH)?.let { path ->
                        screenCaptureAudioHandler?.invoke(path)
                    }
                }
                ScreenCaptureService.ACTION_CAPTURE_COMPLETE -> {
                    if (intent.getBooleanExtra(ScreenCaptureService.EXTRA_SESSION_STOPPED, false)) {
                        val error = intent.getStringExtra(ScreenCaptureService.EXTRA_ERROR)
                        screenCaptureResultHandler?.invoke(null, error)
                        screenCaptureResultHandler = null
                        screenCaptureFrameHandler = null
                        screenCaptureAudioHandler = null
                        liveScreenShareRequested = false
                    } else {
                        screenCaptureResultHandler?.invoke(
                            intent.getStringExtra(ScreenCaptureService.EXTRA_FILE_PATH),
                            intent.getStringExtra(ScreenCaptureService.EXTRA_ERROR)
                        )
                        screenCaptureResultHandler = null
                    }
                }
            }
        }
    }
    private var screenCaptureReceiverRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(
            this,
            screenCaptureReceiver,
            IntentFilter().apply {
                addAction(ScreenCaptureService.ACTION_FRAME_AVAILABLE)
                addAction(ScreenCaptureService.ACTION_AUDIO_AVAILABLE)
                addAction(ScreenCaptureService.ACTION_CAPTURE_COMPLETE)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        screenCaptureReceiverRegistered = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        }
        val firebaseReady = configureAppCheck(this, intent)
        enableEdgeToEdge()
        captureAssistIntent(intent)

        setContent {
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

            val uid = currentUser?.uid
            key(uid ?: "assist_guest") {
                val viewModel: AuroraViewModel = viewModel(
                    key = uid ?: "assist_guest",
                    factory = AuroraViewModel.factory(appCtx, container, uid)
                )

                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(uiState.overlay.isVisible, liveScreenShareRequested) {
                    val passthroughFlags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    if (liveScreenShareRequested && !uiState.overlay.isVisible) {
                        window.addFlags(passthroughFlags)
                    } else {
                        window.clearFlags(passthroughFlags)
                    }
                }
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
                val orbState by viewModel.voiceEngine.orbState.collectAsStateWithLifecycle()
                val audioLevel by viewModel.voiceEngine.audioLevel.collectAsStateWithLifecycle()
                val liveTranscript by viewModel.voiceEngine.liveTranscript.collectAsStateWithLifecycle()
                val statusMessage by viewModel.voiceEngine.statusMessage.collectAsStateWithLifecycle()
                val voiceCommandState by viewModel.voiceCommandState.collectAsStateWithLifecycle()
                val isWakeWordListening by viewModel.voiceEngine.isWakeWordListening.collectAsStateWithLifecycle()

                LaunchedEffect(launchEpoch, uid) {
                    val q = incomingAssistQuery
                    val requestedWidget = requestedWidgetKind
                    if (!q.isNullOrBlank()) {
                        incomingAssistQuery = null
                        requestedWidgetKind = null
                        viewModel.handleOverlayQuery(q)
                    } else {
                        requestedWidgetKind = null
                        val hasMic = ContextCompat.checkSelfPermission(
                            this@AssistOverlayActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        viewModel.openOverlay(
                            widget = requestedWidget,
                            startMic = hasMic && requestedWidget == null && !settings.wakeWordEnabled
                        )
                    }
                }

                AuroraTheme(
                    themeMode = "dark",
                    largeTextEnabled = settings.largeTextEnabled,
                    highContrastEnabled = settings.highContrastEnabled
                ) {
                    AuroraAmbientOverlay(
                        overlayState = uiState.overlay,
                        settings = settings,
                        telemetry = telemetry,
                        orbState = orbState,
                        audioLevel = audioLevel,
                        liveTranscript = liveTranscript,
                        statusMessage = statusMessage,
                        voiceCommandState = voiceCommandState,
                        isWakeWordListening = isWakeWordListening,
                        utilityCatalog = viewModel.utilityCatalog,
                        isPresenterCardPinned = { card ->
                            viewModel.isPresenterCardPinned(card, settings.pinnedUtilityIds)
                        },
                        onClose = {
                            viewModel.closeOverlay()
                            finish()
                        },
                        onOpenSheet = { viewModel.openOverlaySheet(it) },
                        onCloseSheet = { viewModel.closeOverlaySheet() },
                        onNextSlide = { viewModel.nextPresenterCard() },
                        onPrevSlide = { viewModel.prevPresenterCard() },
                        onGoToSlide = { viewModel.goToPresenterCard(it) },
                        onTogglePinPresenterCard = { viewModel.togglePinPresenterCard(it) },
                        onToggleUtilityPin = { viewModel.toggleUtilityPinned(it) },
                        onLaunchUtility = { viewModel.launchUtilityTemplate(it) },
                        onLaunchCustomPinnedCard = { viewModel.launchPinnedCardOnPresenter(it) },
                        onDismissPresenter = { viewModel.dismissPresenterStage() },
                        onSelectCity = { viewModel.selectOverlayCity(it) },
                        onOrbClick = { hasPermission -> viewModel.cycleOrbStateOrListen(hasPermission) },
                        onStartListening = {
                            viewModel.voiceEngine.startListening(settings.language, settings.wakeHapticsEnabled)
                        },
                        onSubmitQuery = { viewModel.handleOverlayQuery(it) },
                        onExecuteDeviceAction = { cmd, param ->
                            viewModel.executeDeviceCommand(cmd, param, speakResult = true)
                        },
                        onRefreshLiveData = { viewModel.refreshOverlayLiveDataNow() },
                        onToggleLargeText = { viewModel.setLargeTextEnabled(it) },
                        onToggleHighContrast = { viewModel.setHighContrastEnabled(it) },
                        onToggleAutoRead = { viewModel.setAutoReadResponses(it) },
                        onToggleWakeHaptics = { viewModel.setWakeHapticsEnabled(it) },
                        onToggleWakeWord = { enabled, hasPerm ->
                            viewModel.setWakeWordEnabled(enabled, hasPerm)
                        },
                        onToggleQuickOverlayNotif = { viewModel.setQuickOverlayNotificationEnabled(appCtx, it) },
                        onReadScreenAloud = { viewModel.readActiveScreenAloud(it) },
                        onTranslateScreen = { viewModel.analyzeOrTranslateScreen(translate = true, clipboardText = it) },
                        onAnalyzeScreen = {
                            liveScreenShareRequested = true
                            screenCaptureFrameHandler = { path -> viewModel.setLiveScreenFrame(path) }
                            screenCaptureAudioHandler = { path -> viewModel.setLiveScreenAudio(path) }
                            screenCaptureResultHandler = { _, error ->
                                liveScreenShareRequested = false
                                screenCaptureAudioHandler = null
                                viewModel.endLiveScreenView(error)
                                if (error.isNullOrBlank()) finish()
                            }
                            viewModel.closeOverlay()
                            startActivity(
                                Intent(this@AssistOverlayActivity, ScreenCaptureActivity::class.java)
                                    .putExtra(ScreenCaptureActivity.EXTRA_CONTINUOUS, true)
                            )
                        },
                        onOpenAssistantSettings = { viewModel.openAndroidAssistantSettings(this@AssistOverlayActivity) },
                        onOpenSystemAccessibilitySettings = { viewModel.openAndroidAccessibilitySettings(this@AssistOverlayActivity) },
                        onAnswerCall = { viewModel.answerVoiceCall() },
                        onDeclineCall = { viewModel.declineVoiceCall() },
                        onSnoozeCall = { viewModel.snoozeVoiceCall(5) },
                        onEndCall = { viewModel.endVoiceCall() },
                        onToggleCallMute = { viewModel.toggleCallMute() },
                        onHandoffToApp = { prompt ->
                            viewModel.closeOverlay()
                            val mainIntent = Intent(this@AssistOverlayActivity, MainActivity::class.java).apply {
                                if (prompt.isNotBlank()) {
                                    putExtra(MainActivity.EXTRA_HANDOFF_PROMPT, prompt)
                                }
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            startActivity(mainIntent)
                            finish()
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        if (screenCaptureReceiverRegistered) {
            runCatching { unregisterReceiver(screenCaptureReceiver) }
            screenCaptureReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureAssistIntent(intent)
    }

    private fun captureAssistIntent(intent: Intent?) {
        val query = intent?.getStringExtra(SearchManager.QUERY)
            ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent?.getStringExtra(Intent.EXTRA_SUBJECT)
        val openAccess = intent?.getBooleanExtra(EXTRA_OPEN_ACCESSIBILITY, false) == true
        val widgetName = intent?.getStringExtra(EXTRA_OVERLAY_WIDGET)
        val parsedWidget = when {
            openAccess -> OverlayWidgetKind.ACCESSIBILITY_MENU
            !widgetName.isNullOrBlank() -> runCatching { OverlayWidgetKind.valueOf(widgetName) }.getOrNull()
            else -> null
        }
        incomingAssistQuery = query?.trim()?.takeIf { it.isNotEmpty() }
        requestedWidgetKind = parsedWidget
        launchEpoch++
    }
}
