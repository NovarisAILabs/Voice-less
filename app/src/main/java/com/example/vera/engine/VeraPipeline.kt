package com.example.vera.engine

import com.example.domain.model.GenerativeBlock
import com.example.domain.model.GlobeFlyTarget
import com.example.domain.model.SourceItem
import com.example.vera.contracts.ClaimRecord
import com.example.vera.contracts.ClaimSupportStatus
import com.example.vera.contracts.ContentKind
import com.example.vera.contracts.ImageCompositionMode
import com.example.vera.contracts.ResponseSegment
import com.example.vera.contracts.ResponseStatus
import com.example.vera.contracts.SegmentPayload
import com.example.vera.contracts.SourceRecord
import com.example.vera.contracts.SourceType
import com.example.vera.contracts.SourceVerification
import com.example.vera.contracts.UserIntent
import com.example.vera.contracts.VERAAction
import com.example.vera.contracts.VERAActionType
import com.example.vera.contracts.VERAErrorCode
import com.example.vera.contracts.VERAFeatureFlags
import com.example.vera.contracts.VERAMetadata
import com.example.vera.contracts.VERAResponse
import com.example.vera.contracts.ViewportDevice
import java.net.URI
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * VERA Intelligence, Evidence, Opportunity, Registry, Conflict, Layout & Quality Engine.
 * Adapted directly from the AURORA VERA engineering specification.
 */

// ---------------------------------------------------------------------------
// Section 6: Visual Opportunity Detection & Scoring
// ---------------------------------------------------------------------------

data class OpportunityFeatures(
    val intentRelevance: Double,
    val contentComplexity: Double,
    val dataAvailability: Double,
    val interactionValue: Double,
    val evidenceAvailability: Double,
    val redundancyPenalty: Double,
    val renderingCost: Double
)

data class OpportunityScore(
    val score: Double,
    val eligible: Boolean,
    val reasons: List<String> = emptyList()
)

data class VisualCandidate(
    val segmentId: String,
    val componentType: String,
    val features: OpportunityFeatures,
    val entityIds: List<String> = emptyList(),
    val dataFingerprint: String = "",
    val score: Double = scoreOpportunity(features).score
)

fun scoreOpportunity(f: OpportunityFeatures): OpportunityScore {
    val raw =
        f.intentRelevance * 0.25 +
            f.contentComplexity * 0.15 +
            f.dataAvailability * 0.20 +
            f.interactionValue * 0.15 +
            f.evidenceAvailability * 0.15 -
            f.redundancyPenalty * 0.07 -
            f.renderingCost * 0.03

    val score = max(0.0, min(1.0, raw))
    val reasons = mutableListOf<String>()
    if (f.dataAvailability < 0.5) reasons.add("Insufficient grounded data")
    if (score < 0.58) reasons.add("Below visual usefulness threshold")

    return OpportunityScore(
        score = score,
        eligible = score >= 0.58 && f.dataAvailability >= 0.5,
        reasons = reasons
    )
}

// ---------------------------------------------------------------------------
// Section 7: Component Registry
// ---------------------------------------------------------------------------

data class ComponentDefinition(
    val type: String,
    val category: String,
    val requiredFields: List<String>,
    val supportedLayouts: List<String>,
    val supportedDevices: Set<ViewportDevice> = setOf(
        ViewportDevice.MOBILE,
        ViewportDevice.TABLET,
        ViewportDevice.DESKTOP
    ),
    val fallbackType: String? = "text",
    val priority: Int = 50,
    val validate: (SegmentPayload) -> Boolean
)

class VeraComponentRegistry {
    private val definitions = LinkedHashMap<String, ComponentDefinition>()

    fun register(definition: ComponentDefinition) {
        definitions[definition.type] = definition
    }

    fun get(type: String): ComponentDefinition? = definitions[type]

    fun list(): List<ComponentDefinition> = definitions.values.toList()

    companion object {
        fun defaultRegistry(): VeraComponentRegistry = VeraComponentRegistry().apply {
            register(
                ComponentDefinition(
                    type = "text",
                    category = "Text",
                    requiredFields = listOf("markdown"),
                    supportedLayouts = listOf("full_width"),
                    priority = 100
                ) { it is SegmentPayload.Text && it.markdown.isNotBlank() }
            )
            register(
                ComponentDefinition(
                    type = "collage",
                    category = "Images",
                    requiredFields = listOf("images"),
                    supportedLayouts = listOf("asymmetric_collage", "carousel"),
                    priority = 92
                ) { it is SegmentPayload.Gallery && it.images.isNotEmpty() }
            )
            register(
                ComponentDefinition(
                    type = "place",
                    category = "Geography",
                    requiredFields = listOf("title"),
                    supportedLayouts = listOf("vertical_stack", "map_with_details"),
                    priority = 90
                ) { it is SegmentPayload.Place && it.title.isNotBlank() }
            )
            register(
                ComponentDefinition(
                    type = "map",
                    category = "Geography",
                    requiredFields = listOf("lat", "lon"),
                    supportedLayouts = listOf("full_width", "map_with_details"),
                    priority = 88
                ) { it is SegmentPayload.Place && it.lat != null && it.lon != null }
            )
            register(
                ComponentDefinition(
                    type = "chart",
                    category = "Data",
                    requiredFields = listOf("labels", "series"),
                    supportedLayouts = listOf("full_width", "two_column"),
                    priority = 85
                ) { it is SegmentPayload.Chart && it.labels.isNotEmpty() && it.series.isNotEmpty() }
            )
            register(
                ComponentDefinition(
                    type = "table",
                    category = "Tables",
                    requiredFields = listOf("columns", "rows"),
                    supportedLayouts = listOf("responsive_table"),
                    priority = 82
                ) { it is SegmentPayload.Table && it.columns.isNotEmpty() }
            )
            register(
                ComponentDefinition(
                    type = "autonomous_widget",
                    category = "Interactive",
                    requiredFields = listOf("html"),
                    supportedLayouts = listOf("full_width", "inline_seamless"),
                    priority = 80
                ) { it is SegmentPayload.InteractiveWidget && it.html.isNotBlank() }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Section 5.2: Deterministic Intent Classifier
// ---------------------------------------------------------------------------

object VeraIntentClassifier {
    fun classify(userRequest: String, markdown: String): UserIntent {
        val q = userRequest.lowercase(Locale.US).trim()
        val m = markdown.lowercase(Locale.US)
        return when {
            q.contains("navigate") || q.contains("directions") || q.contains("route to") || q.contains("route from") ->
                UserIntent.NAVIGATE
            q.contains("compare") || q.contains(" vs ") || q.contains("difference between") || q.contains("best ") ->
                UserIntent.COMPARE
            q.contains("where is") || q.contains("visit") || q.contains("palace") || q.contains("landmark") ||
                q.contains("restaurant") || q.contains("museum") || q.contains("city") || m.contains("📍 location:") ->
                UserIntent.DISCOVER
            q.contains("calculate") || q.contains("percent") || q.contains("formula") || q.contains("equation") ->
                UserIntent.CALCULATE
            q.contains("summarize") || q.contains("tldr") || q.contains("tl;dr") ->
                UserIntent.SUMMARIZE
            q.contains("create") || q.contains("generate") || q.contains("draft") || q.contains("slide") ->
                UserIntent.CREATE
            q.contains("fix") || q.contains("error") || q.contains("debug") || q.contains("issue") ->
                UserIntent.TROUBLESHOOT
            q.contains("research") || q.contains("sources") || q.contains("study") || q.contains("history") ->
                UserIntent.RESEARCH
            q.contains("recommend") || q.contains("suggest") ->
                UserIntent.RECOMMEND
            q.contains("price") || q.contains("weather") || q.contains("battery") || q.contains("status") ->
                UserIntent.MONITOR
            q.isNotBlank() ->
                UserIntent.EXPLAIN
            else -> UserIntent.UNKNOWN
        }
    }
}

// ---------------------------------------------------------------------------
// Section 8: Conflict Resolution & Deduplication
// ---------------------------------------------------------------------------

object VeraConflictResolver {
    fun resolveConflicts(candidates: List<VisualCandidate>): List<VisualCandidate> {
        val seenKeys = HashSet<String>()
        val sorted = candidates.sortedByDescending { it.score }
        val result = mutableListOf<VisualCandidate>()
        for (item in sorted) {
            val key = listOf(
                item.componentType,
                item.entityIds.sorted().joinToString(","),
                item.dataFingerprint
            ).joinToString("|")
            if (seenKeys.add(key)) {
                result.add(item)
            }
        }
        return result
    }
}

// ---------------------------------------------------------------------------
// Section 9: Layout Optimization Engine
// ---------------------------------------------------------------------------

data class LayoutContext(
    val viewportWidthDp: Int = 412,
    val viewportHeightDp: Int = 892,
    val device: ViewportDevice = when {
        viewportWidthDp >= 1024 -> ViewportDevice.DESKTOP
        viewportWidthDp >= 600 -> ViewportDevice.TABLET
        else -> ViewportDevice.MOBILE
    },
    val reducedMotion: Boolean = false
)

data class LayoutCandidate(
    val type: String,
    val minWidthDp: Int,
    val preferredWidthDp: Int,
    val visualPriority: Double
)

object VeraLayoutOptimizer {
    fun scoreLayout(candidate: LayoutCandidate, context: LayoutContext): Double {
        val widthFit = max(
            0.0,
            1.0 - abs(context.viewportWidthDp - candidate.preferredWidthDp).toDouble() /
                max(context.viewportWidthDp, candidate.preferredWidthDp).toDouble()
        )
        val overflowRisk = if (candidate.minWidthDp > context.viewportWidthDp) 1.0 else 0.0
        return 0.40 * widthFit + 0.35 * candidate.visualPriority + 0.25 * (1.0 - overflowRisk)
    }

    fun chooseImageComposition(imageCount: Int): ImageCompositionMode = when {
        imageCount <= 1 -> ImageCompositionMode.HERO
        imageCount == 3 -> ImageCompositionMode.ASYMMETRIC_COLLAGE
        imageCount <= 4 -> ImageCompositionMode.UNIFORM_GRID
        else -> ImageCompositionMode.ASYMMETRIC_COLLAGE
    }

    fun recommendLayout(segments: List<ResponseSegment>, context: LayoutContext): String {
        val hasGallery = segments.any { it.kind == ContentKind.GALLERY }
        val hasPlaceOrMap = segments.any { it.kind == ContentKind.PLACE || it.kind == ContentKind.MAP }
        return when {
            hasGallery && hasPlaceOrMap && context.device != ViewportDevice.MOBILE -> "wide_collage_plus_map"
            hasGallery -> "inline_asymmetric_collage"
            hasPlaceOrMap -> "inline_place_with_minimap"
            segments.any { it.kind == ContentKind.CHART || it.kind == ContentKind.TABLE } -> "chart_and_responsive_table"
            else -> "vertical_stack"
        }
    }
}

// ---------------------------------------------------------------------------
// Section 11 & 12: Evidence Engine, URL Policy & Action Security
// ---------------------------------------------------------------------------

object VeraEvidenceEngine {
    private val localPrivateHostRegex = Regex(
        """^(localhost|127\.\d+\.\d+\.\d+|10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|169\.254\.\d+\.\d+|0\.0\.0\.0|\[::1\])$""",
        RegexOption.IGNORE_CASE
    )

    fun isAllowedSourceUrl(raw: String): Boolean {
        if (raw.isBlank()) return false
        return runCatching {
            val uri = URI(raw.trim())
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return@runCatching false
            if (scheme != "https" && scheme != "http") return@runCatching false
            val host = uri.host?.lowercase(Locale.US) ?: return@runCatching false
            !localPrivateHostRegex.matches(host)
        }.getOrDefault(false)
    }

    fun normalizeAndDeduplicateSources(items: List<SourceItem>): List<SourceRecord> {
        val seen = LinkedHashSet<String>()
        return items.mapIndexedNotNull { idx, item ->
            val validUrl = item.url.trim().takeIf { isAllowedSourceUrl(it) }.orEmpty()
            val dedupeKey = validUrl.ifBlank { item.title.lowercase(Locale.US).trim() }
            if (dedupeKey.isBlank() || !seen.add(dedupeKey)) return@mapIndexedNotNull null
            SourceRecord(
                id = "src_${idx + 1}",
                title = item.title.ifBlank { item.domain },
                url = validUrl,
                publisher = item.domain.ifBlank { null },
                sourceType = SourceType.WEB,
                verification = if (validUrl.isNotBlank()) SourceVerification.VERIFIED else SourceVerification.UNAVAILABLE,
                snippet = item.snippet.takeIf { it.isNotBlank() }
            )
        }
    }

    fun validateClaimSources(
        claims: List<ClaimRecord>,
        sources: List<SourceRecord>
    ): List<ClaimRecord> {
        val validIdsSet = sources.filter { it.verification == SourceVerification.VERIFIED }.map { it.id }.toSet()
        return claims.map { claim ->
            val validIds = claim.sourceIds.filter { it in validIdsSet }
            claim.copy(
                sourceIds = validIds,
                status = if (validIds.isNotEmpty()) claim.status else ClaimSupportStatus.UNSUPPORTED
            )
        }
    }
}

object VeraActionPolicy {
    private val allowedActions = setOf(
        VERAActionType.OPEN_URL,
        VERAActionType.OPEN_ENTITY,
        VERAActionType.OPEN_MAP,
        VERAActionType.OPEN_GALLERY,
        VERAActionType.EXPAND,
        VERAActionType.SELECT,
        VERAActionType.COPY
    )

    fun authorize(action: VERAAction): Boolean {
        if (!action.enabled || action.type !in allowedActions) return false
        if (action.type == VERAActionType.OPEN_URL) {
            val url = action.payload["url"].orEmpty()
            return VeraEvidenceEngine.isAllowedSourceUrl(url)
        }
        return true
    }
}

// ---------------------------------------------------------------------------
// Section 17: Quality Scoring
// ---------------------------------------------------------------------------

data class VERAQualityMetrics(
    val content: Double,
    val evidence: Double,
    val layout: Double,
    val responsive: Double,
    val accessibility: Double,
    val performance: Double,
    val interaction: Double
)

fun calculateQualityScore(m: VERAQualityMetrics): Double {
    return (
        0.20 * m.content +
            0.20 * m.evidence +
            0.15 * m.layout +
            0.15 * m.responsive +
            0.10 * m.accessibility +
            0.10 * m.performance +
            0.10 * m.interaction
        ).coerceIn(0.0, 1.0)
}

// ---------------------------------------------------------------------------
// Section 4 & 21: AURORA Master VERA Pipeline & Adapter
// ---------------------------------------------------------------------------

data class AuroraVeraInput(
    val responseId: String,
    val userRequest: String,
    val markdown: String,
    val block: GenerativeBlock?,
    val sources: List<SourceItem>,
    val flyTarget: GlobeFlyTarget?,
    val provider: String? = "Google Gemini",
    val model: String? = null,
    val status: ResponseStatus = ResponseStatus.COMPLETE,
    val errorCode: VERAErrorCode? = null
)

class AuroraVeraOrchestrator(
    private val registry: VeraComponentRegistry = VeraComponentRegistry.defaultRegistry(),
    private val featureFlags: VERAFeatureFlags = VERAFeatureFlags()
) {
    fun process(
        input: AuroraVeraInput,
        layoutContext: LayoutContext = LayoutContext()
    ): VERAResponse {
        if (!featureFlags.enabled) {
            return VERAResponse(
                id = input.responseId,
                status = input.status,
                provider = input.provider,
                model = input.model,
                segments = listOf(
                    ResponseSegment(
                        id = "${input.responseId}:text:0",
                        order = 0,
                        kind = ContentKind.TEXT,
                        payload = SegmentPayload.Text(input.markdown)
                    )
                )
            )
        }

        // 1. Evidence & Citation normalization
        val normalizedSources = if (featureFlags.citations) {
            VeraEvidenceEngine.normalizeAndDeduplicateSources(input.sources)
        } else {
            emptyList()
        }
        val sourceIds = normalizedSources.map { it.id }

        // 2. Intent & Semantic segmentation
        val intent = VeraIntentClassifier.classify(input.userRequest, input.markdown)
        val rawSegments = buildRawSegments(input, sourceIds)

        // 3. Opportunity Scoring & Conflict Resolution
        val candidates = rawSegments.map { seg ->
            val componentType = when (seg.kind) {
                ContentKind.GALLERY -> "collage"
                ContentKind.PLACE -> "place"
                ContentKind.MAP -> "map"
                ContentKind.CHART -> "chart"
                ContentKind.TABLE -> "table"
                ContentKind.AUTONOMOUS_WIDGET -> "autonomous_widget"
                else -> "text"
            }
            val dataAvail = if (registry.get(componentType)?.validate?.invoke(seg.payload) == true) 1.0 else 0.0
            val features = OpportunityFeatures(
                intentRelevance = if (intent == UserIntent.DISCOVER || intent == UserIntent.COMPARE || intent == UserIntent.NAVIGATE) 0.9 else 0.72,
                contentComplexity = if (rawSegments.size > 1) 0.8 else 0.4,
                dataAvailability = dataAvail,
                interactionValue = if (seg.kind != ContentKind.TEXT) 0.85 else 0.3,
                evidenceAvailability = if (sourceIds.isNotEmpty()) 0.9 else 0.5,
                redundancyPenalty = 0.0,
                renderingCost = if (seg.kind == ContentKind.AUTONOMOUS_WIDGET) 0.35 else 0.1
            )
            VisualCandidate(
                segmentId = seg.id,
                componentType = componentType,
                features = features,
                dataFingerprint = "${seg.kind.name}:${seg.payload.hashCode()}"
            )
        }

        val resolvedIds = VeraConflictResolver.resolveConflicts(candidates)
            .filter { cand ->
                val def = registry.get(cand.componentType)
                val seg = rawSegments.find { it.id == cand.segmentId }
                if (seg?.kind == ContentKind.TEXT) return@filter true
                def != null && seg != null && def.validate(seg.payload) && scoreOpportunity(cand.features).eligible
            }
            .map { it.segmentId }
            .toSet()

        val validSegments = rawSegments.filter { it.id in resolvedIds }
        val recommendedLayout = VeraLayoutOptimizer.recommendLayout(validSegments, layoutContext)

        // 4. Quality scoring
        val quality = calculateQualityScore(
            VERAQualityMetrics(
                content = if (input.markdown.isNotBlank() || validSegments.isNotEmpty()) 1.0 else 0.2,
                evidence = if (input.sources.isEmpty() || normalizedSources.isNotEmpty()) 1.0 else 0.5,
                layout = 0.95,
                responsive = 1.0,
                accessibility = 0.95,
                performance = 0.92,
                interaction = 0.95
            )
        )

        return VERAResponse(
            id = input.responseId,
            status = input.status,
            provider = input.provider,
            model = input.model,
            segments = validSegments,
            sources = normalizedSources,
            claims = emptyList(),
            metadata = VERAMetadata(
                intent = intent,
                qualityScore = quality,
                recommendedLayout = recommendedLayout,
                capabilityFlags = listOfNotNull(
                    if (featureFlags.imageCollage) "collage" else null,
                    if (featureFlags.placeCards) "place_cards" else null,
                    if (featureFlags.maps) "maps" else null,
                    if (featureFlags.citations) "citations" else null
                )
            )
        )
    }

    private fun buildRawSegments(
        input: AuroraVeraInput,
        sourceIds: List<String>
    ): List<ResponseSegment> {
        val segments = mutableListOf<ResponseSegment>()
        var order = 0

        if (input.flyTarget != null) {
            segments.add(
                ResponseSegment(
                    id = "${input.responseId}:place:${order}",
                    order = order++,
                    kind = ContentKind.PLACE,
                    payload = SegmentPayload.Place(
                        title = input.flyTarget.name,
                        locationLabel = input.flyTarget.name,
                        lat = input.flyTarget.lat,
                        lon = input.flyTarget.lng,
                        sourceIds = sourceIds
                    ),
                    sourceIds = sourceIds
                )
            )
        }

        if (input.markdown.isNotBlank()) {
            segments.add(
                ResponseSegment(
                    id = "${input.responseId}:text:${order}",
                    order = order++,
                    kind = ContentKind.TEXT,
                    payload = SegmentPayload.Text(input.markdown),
                    sourceIds = sourceIds
                )
            )
        }

        when (val block = input.block) {
            is GenerativeBlock.AutonomousWidget -> {
                segments.add(
                    ResponseSegment(
                        id = "${input.responseId}:widget:${order}",
                        order = order++,
                        kind = ContentKind.AUTONOMOUS_WIDGET,
                        payload = SegmentPayload.InteractiveWidget(
                            widgetId = block.id,
                            title = block.title,
                            html = block.html,
                            photoCount = block.photoCount
                        ),
                        sourceIds = sourceIds
                    )
                )
            }
            is GenerativeBlock.ChartAndTable -> {
                segments.add(
                    ResponseSegment(
                        id = "${input.responseId}:chart:${order}",
                        order = order++,
                        kind = ContentKind.CHART,
                        payload = SegmentPayload.Chart(
                            title = block.title,
                            labels = block.labels,
                            series = block.series.map {
                                SegmentPayload.Chart.ChartSeriesData(it.label, it.values)
                            }
                        ),
                        sourceIds = sourceIds
                    )
                )
            }
            is GenerativeBlock.FlowCardsAndTable -> {
                segments.add(
                    ResponseSegment(
                        id = "${input.responseId}:table:${order}",
                        order = order++,
                        kind = ContentKind.TABLE,
                        payload = SegmentPayload.Table(
                            columns = block.headers.mapIndexed { idx, label ->
                                SegmentPayload.Table.TableColumn("col_$idx", label)
                            },
                            rows = block.rows
                        ),
                        sourceIds = sourceIds
                    )
                )
            }
            else -> Unit
        }
        return segments
    }
}
