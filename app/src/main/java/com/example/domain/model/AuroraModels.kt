package com.example.domain.model

enum class WorkspaceView {
    CHAT, EXPLORE, PLUGINS, SETTINGS, THEMES, UNIVERSAL, LEARNING, AUDIO_OVERVIEW
}

enum class OrbState {
    IDLE, LISTENING, THINKING, SPEAKING
}

enum class OverlayWidgetKind {
    EARTH_WEATHER, ROUTE_LAGOS, STOCK_TIMER, FLASHCARD_PEEK, VOICE_RESPONSE, LIVE_CARDS, ACCESSIBILITY_MENU
}

enum class OverlaySheetMode {
    NONE, PINNED_DRAWER, ACCESSIBILITY_MENU
}

enum class LiveCardKind {
    WEATHER, MARKET_QUOTE, DEVICE_CONTROL, FOCUS_TIMER, ROUTE_MAP, FLASHCARD, ACTION_SHORTCUT, WEB_INSIGHT, EARTH_3D, QUICK_NOTE
}

enum class VoiceCallStatus {
    RINGING,
    CONNECTED,
    COMPLETED,
    DISMISSED
}

data class VoiceCallSession(
    val id: String = "call_${System.currentTimeMillis()}",
    val callerName: String = "AURORA AI",
    val callerTitle: String = "Personal Intelligence Assistant",
    val reminderMessage: String,
    val status: VoiceCallStatus = VoiceCallStatus.RINGING,
    val durationSeconds: Int = 0,
    val scheduledTimeEpoch: Long = System.currentTimeMillis(),
    val isDemo: Boolean = false
)

enum class UtilityCategory(val label: String) {
    DEVICE_SYSTEM("Device & System"),
    LIVE_TELEMETRY("Live Telemetry & Location"),
    PRODUCTIVITY_FOCUS("Productivity & Focus")
}

data class PinnedUtilityTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: UtilityCategory,
    val card: DynamicLiveCard
)

data class DeviceTelemetryState(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val networkLabel: String = "Connected",
    val isOnline: Boolean = true,
    val flashlightOn: Boolean = false,
    val mediaVolumePercent: Int = 60,
    val ringerModeLabel: String = "Normal",
    val freeStorageGb: String = "--",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class LiveMarketQuote(
    val symbol: String,
    val name: String,
    val priceFormatted: String,
    val changePercentFormatted: String,
    val isPositive: Boolean = true,
    val sparkline: List<Float> = listOf(0.55f, 0.48f, 0.52f, 0.42f, 0.36f, 0.25f),
    val sourceLabel: String = "Live Feed",
    val isLive: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class DynamicLiveCard(
    val id: String,
    val kind: LiveCardKind,
    val title: String,
    val subtitle: String = "",
    val badge: String = "Live",
    val primaryValue: String = "",
    val secondaryValue: String = "",
    val details: List<String> = emptyList(),
    val queryKey: String = "",
    val actionCommand: String = "",
    val actionLabel: String = "",
    val secondaryActionCommand: String = "",
    val secondaryActionLabel: String = "",
    val weather: LiveWeatherState? = null,
    val market: LiveMarketQuote? = null,
    val route: SpatialMapData? = null,
    val flashcard: FlashcardItem? = null,
    val timerSeconds: Int = 0,
    val sourceUrl: String = "",
    val isLive: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class AiProviderSpec(
    val id: String,
    val label: String,
    val modelName: String,
    val subtitle: String,
    val enabled: Boolean = true
)

data class RouteInfo(
    val providerId: String,
    val label: String,
    val modelName: String,
    val routedVia: String
)

data class FlashcardItem(
    val front: String,
    val back: String
)

data class FlowCardItem(
    val id: String,
    val title: String,
    val price: String,
    val rating: String,
    val snippet: String,
    val source: String,
    val badge: String,
    val specs: List<String>
)

data class ChartSeries(
    val label: String,
    val values: List<Double>
)

data class MapPoint(
    val name: String,
    val lat: Double,
    val lon: Double
)

data class GlobeFlyTarget(
    val name: String,
    val lat: Double,
    val lng: Double,
    val zoom: Double = 6.5
)

data class RouteStep(
    val id: Int,
    val title: String,
    val distance: String,
    val voiceGuidance: String
)

data class MapPin(
    val name: String,
    val tag: String,
    val xFraction: Float,
    val yFraction: Float
)

data class SpatialMapData(
    val title: String,
    val initialMode: String, // "3d", "2d", "tilted"
    val origin: MapPoint,
    val destination: MapPoint,
    val distance: String,
    val eta: String,
    val traffic: String,
    val steps: List<RouteStep>,
    val pins: List<MapPin>,
    val routePolyline: List<MapPoint> = emptyList()
)

data class SlideItem(
    val num: String,
    val title: String,
    val subtitle: String,
    val bullets: List<String>
)

data class VisualConceptItem(
    val title: String,
    val subtitle: String,
    val paletteHint: Long
)

data class SourceItem(
    val domain: String,
    val title: String,
    val snippet: String,
    val url: String = ""
)

data class VoiceCommandUiState(
    val rawTranscript: String = "",
    val parsedIntent: String = "IDLE",
    val actionSummary: String = "",
    val targetWidget: OverlayWidgetKind = OverlayWidgetKind.EARTH_WEATHER,
    val targetCityKey: String = "lagos",
    val isPartialStreaming: Boolean = false,
    val executedDeviceAction: String? = null,
    val lastError: String? = null
)

data class ContextTurn(
    val isUser: Boolean,
    val text: String
)

data class AuroraRuntimeContext(
    val recentMessages: List<ContextTurn> = emptyList(),
    val telemetry: DeviceTelemetryState = DeviceTelemetryState(),
    val memories: List<String> = emptyList(),
    val activeCityKey: String = "lagos",
    val activeOverlayCardSummary: String = "",
    val activeOverlayStatus: String = "",
    val currentDateTimeIso: String = "",
    val screenContextEnabled: Boolean = true,
    val savedMemoriesEnabled: Boolean = true,
    val activeVoiceName: String = "Nova",
    val activeVoicePersonalityPrompt: String = "",
    val emojisEnabled: Boolean = true
)

sealed interface GenerativeBlock {
    data class SpatialMap(val data: SpatialMapData) : GenerativeBlock
    data class FlowCardsAndTable(
        val cards: List<FlowCardItem>,
        val headers: List<String>,
        val rows: List<List<String>>
    ) : GenerativeBlock
    data class Flashcards(
        val title: String,
        val cards: List<FlashcardItem>
    ) : GenerativeBlock
    data class ChartAndTable(
        val title: String,
        val labels: List<String>,
        val series: List<ChartSeries>,
        val headers: List<String>,
        val rows: List<List<String>>
    ) : GenerativeBlock
    data class SlidesPreview(
        val artifactTitle: String,
        val slides: List<SlideItem>
    ) : GenerativeBlock
    data class VisualConcepts(
        val concepts: List<VisualConceptItem>,
        val sources: List<SourceItem>
    ) : GenerativeBlock
    data class LiveCards(
        val title: String,
        val cards: List<DynamicLiveCard>
    ) : GenerativeBlock
    data class AutonomousWidget(
        val id: String,
        val title: String,
        val html: String,
        val photoCount: Int = 0
    ) : GenerativeBlock
    data class CodeWorkspace(
        val title: String,
        val entryFile: String,
        val files: List<CodeWorkspaceFile>,
        val previewHtml: String,
        val activeSkillBadges: List<String> = emptyList()
    ) : GenerativeBlock
}

data class CodeWorkspaceFile(
    val path: String,
    val language: String,
    val content: String
)

sealed interface CanvasArtifact {
    data class SlidesArtifact(
        val title: String,
        val slides: List<SlideItem>
    ) : CanvasArtifact

    data class FlowCardDetail(
        val item: FlowCardItem
    ) : CanvasArtifact

    data class SpatialMapDetail(
        val data: SpatialMapData
    ) : CanvasArtifact

    data class CodeWorkspaceArtifact(
        val title: String,
        val entryFile: String,
        val files: List<CodeWorkspaceFile>,
        val previewHtml: String,
        val activeSkillBadges: List<String> = emptyList()
    ) : CanvasArtifact
}

data class ResearchInfo(
    val branchCount: Int,
    val subBranchCount: Int,
    val sourceCount: Int,
    val branchNames: List<String> = emptyList()
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val attachments: List<String> = emptyList(),
    val thinkingLabel: String = "",
    val routeInfo: RouteInfo? = null,
    val isStreaming: Boolean = false,
    val isWidgetStreaming: Boolean = false,
    val isSampleNotice: Boolean = false,
    val errorMessage: String? = null,
    val sources: List<SourceItem> = emptyList(),
    val block: GenerativeBlock? = null,
    val flyTarget: GlobeFlyTarget? = null,
    val followups: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val researchInfo: ResearchInfo? = null,
    val veraResponse: com.example.vera.contracts.VERAResponse? = null
)

data class ConversationSummary(
    val id: String,
    val title: String,
    val groupLabel: String,
    val iconKey: String,
    val seedPrompt: String,
    val pinned: Boolean,
    val updatedAt: Long
)

data class ExploreTemplate(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val badge: String,
    val iconKey: String,
    val prompt: String
)

data class TrendingWorkflow(
    val title: String,
    val tag: String,
    val prompt: String
)

data class PluginItem(
    val id: String,
    val name: String,
    val category: String,
    val iconKey: String,
    val description: String,
    val enabled: Boolean,
    val endpointUrl: String? = null
)

data class LiveWeatherState(
    val cityKey: String = "lagos",
    val locationLabel: String = "Lagos, NG · Live Weather",
    val temperatureText: String = "29°",
    val conditionText: String = "Partly Cloudy",
    val humidityText: String = "68%",
    val airQualityText: String = "32 · Good",
    val windText: String = "14 km/h",
    val latitude: Double = 6.4541,
    val longitude: Double = 3.3947,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val isLive: Boolean = false
)
