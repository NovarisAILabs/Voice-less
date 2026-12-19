package com.example.vera.contracts

/**
 * Canonical VERA (Visual Experience & Response Architecture) contracts.
 * Normalized, provider-independent representation consumed by AURORA renderers.
 */

enum class ResponseStatus {
    STREAMING,
    COMPLETE,
    PARTIAL,
    FAILED
}

enum class ContentKind {
    TEXT,
    IMAGE,
    GALLERY,
    BUSINESS,
    PRODUCT,
    PLACE,
    MAP,
    CHART,
    TABLE,
    NEWS,
    VIDEO,
    AUDIO,
    DOCUMENT,
    CITATION,
    INTERACTIVE,
    AUTONOMOUS_WIDGET,
    UNKNOWN
}

enum class UserIntent {
    EXPLAIN,
    DISCOVER,
    COMPARE,
    NAVIGATE,
    RESEARCH,
    CALCULATE,
    SUMMARIZE,
    CREATE,
    TROUBLESHOOT,
    RECOMMEND,
    MONITOR,
    TRANSCRIBE,
    UNKNOWN
}

enum class SourceVerification {
    VERIFIED,
    UNVERIFIED,
    UNAVAILABLE
}

enum class SourceType {
    WEB,
    FILE,
    BUSINESS,
    PRODUCT,
    IMAGE,
    TOOL,
    OTHER
}

enum class ClaimSupportStatus {
    SUPPORTED,
    PARTIALLY_SUPPORTED,
    UNSUPPORTED
}

enum class VERAErrorCode {
    INVALID_PAYLOAD,
    MISSING_REQUIRED_FIELD,
    SOURCE_UNAVAILABLE,
    INVALID_URL,
    UNSUPPORTED_COMPONENT,
    PROVIDER_UNAVAILABLE,
    RENDER_FAILURE,
    LAYOUT_OVERFLOW,
    PERMISSION_DENIED,
    STREAM_INTERRUPTED
}

enum class ViewportDevice {
    MOBILE,
    TABLET,
    DESKTOP
}

enum class ImageCompositionMode {
    HERO,
    ASYMMETRIC_COLLAGE,
    UNIFORM_GRID,
    CAROUSEL
}

data class SourceRecord(
    val id: String,
    val title: String,
    val url: String,
    val publisher: String? = null,
    val publishedAt: String? = null,
    val accessedAt: String? = null,
    val sourceType: SourceType = SourceType.WEB,
    val verification: SourceVerification = SourceVerification.UNVERIFIED,
    val snippet: String? = null
)

data class ClaimRecord(
    val id: String,
    val text: String,
    val sourceIds: List<String>,
    val status: ClaimSupportStatus = ClaimSupportStatus.UNSUPPORTED,
    val confidence: Double? = null
)

sealed interface SegmentPayload {
    data class Text(val markdown: String) : SegmentPayload

    data class Image(
        val imageUrl: String,
        val alt: String,
        val caption: String? = null,
        val sourceId: String? = null,
        val aspectRatio: Float? = null
    ) : SegmentPayload

    data class Gallery(
        val images: List<Image>,
        val preferredLayout: ImageCompositionMode = ImageCompositionMode.ASYMMETRIC_COLLAGE,
        val totalFoundCount: Int = images.size
    ) : SegmentPayload

    data class Place(
        val title: String,
        val subtitle: String? = null,
        val locationLabel: String? = null,
        val lat: Double? = null,
        val lon: Double? = null,
        val facts: List<String> = emptyList(),
        val sourceIds: List<String> = emptyList()
    ) : SegmentPayload

    data class Table(
        val columns: List<TableColumn>,
        val rows: List<List<String>>
    ) : SegmentPayload {
        data class TableColumn(
            val id: String,
            val label: String,
            val dataType: String = "text"
        )
    }

    data class Chart(
        val chartType: String = "bar",
        val title: String? = null,
        val labels: List<String>,
        val series: List<ChartSeriesData>
    ) : SegmentPayload {
        data class ChartSeriesData(
            val label: String,
            val values: List<Double>
        )
    }

    data class InteractiveWidget(
        val widgetId: String,
        val title: String,
        val html: String,
        val photoCount: Int = 0
    ) : SegmentPayload

    data class Unknown(val raw: String) : SegmentPayload
}

data class ResponseSegment(
    val id: String,
    val order: Int,
    val kind: ContentKind,
    val payload: SegmentPayload,
    val sourceIds: List<String> = emptyList(),
    val status: String = "ready", // pending | ready | failed
    val importance: Double = 0.8
)

data class VERAMetadata(
    val locale: String = "en",
    val requestId: String = "",
    val capabilityFlags: List<String> = emptyList(),
    val intent: UserIntent = UserIntent.UNKNOWN,
    val qualityScore: Double = 1.0,
    val recommendedLayout: String = "vertical_stack"
)

data class VERAResponse(
    val id: String,
    val schemaVersion: String = "1.0",
    val status: ResponseStatus = ResponseStatus.COMPLETE,
    val provider: String? = null,
    val model: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val segments: List<ResponseSegment> = emptyList(),
    val sources: List<SourceRecord> = emptyList(),
    val claims: List<ClaimRecord> = emptyList(),
    val metadata: VERAMetadata = VERAMetadata()
)

enum class VERAActionType {
    OPEN_URL,
    OPEN_ENTITY,
    OPEN_MAP,
    OPEN_GALLERY,
    EXPAND,
    SELECT,
    COPY,
    DOWNLOAD,
    MEDIA_CONTROL,
    SUBMIT
}

data class VERAAction(
    val id: String,
    val type: VERAActionType,
    val label: String,
    val enabled: Boolean = true,
    val requiresConfirmation: Boolean = false,
    val payload: Map<String, String> = emptyMap()
)

data class VERAFeatureFlags(
    val enabled: Boolean = true,
    val imageGallery: Boolean = true,
    val imageCollage: Boolean = true,
    val citations: Boolean = true,
    val placeCards: Boolean = true,
    val maps: Boolean = true,
    val charts: Boolean = true,
    val interactiveWidgets: Boolean = true,
    val progressiveRendering: Boolean = true
)
