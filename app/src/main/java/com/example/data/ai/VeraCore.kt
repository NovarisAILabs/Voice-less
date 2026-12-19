package com.example.data.ai

import java.net.URI
import java.time.Instant
import java.util.Locale
import java.util.UUID

/** Provider-neutral contracts used by VERA before Android-specific rendering. */
internal object VeraCore {
    const val SCHEMA_VERSION = "1.0"

    enum class Status { STREAMING, COMPLETE, PARTIAL, FAILED }
    enum class Kind { TEXT, IMAGE, GALLERY, BUSINESS, PRODUCT, PLACE, MAP, CHART, TABLE, NEWS, VIDEO, AUDIO, DOCUMENT, CITATION, INTERACTIVE, UNKNOWN }
    enum class Verification { VERIFIED, UNVERIFIED, UNAVAILABLE }
    enum class Intent { EXPLAIN, DISCOVER, COMPARE, NAVIGATE, RESEARCH, CALCULATE, SUMMARIZE, CREATE, TROUBLESHOOT, RECOMMEND, MONITOR, UNKNOWN }
    enum class Layout { TEXT, STACK, HERO, COLLAGE, BENTO, CAROUSEL, COMPARISON, TABLE, CHART, MAP_WITH_DETAILS, STEPS, DIAGRAM }
    enum class Device { MOBILE, TABLET, DESKTOP }

    data class Source(
        val id: String, val title: String, val url: String, val type: String = "other",
        val verification: Verification = Verification.UNVERIFIED, val publisher: String? = null
    )
    data class Segment(
        val id: String, val order: Int, val kind: Kind, val payload: Map<String, String> = emptyMap(),
        val sourceIds: List<String> = emptyList(), val ready: Boolean = true, val importance: Double = 0.5
    )
    data class Response(
        val id: String, val status: Status, val provider: String? = null,
        val segments: List<Segment>, val sources: List<Source> = emptyList(),
        val schemaVersion: String = SCHEMA_VERSION, val updatedAt: String = Instant.now().toString()
    )
    data class Features(
        val intentRelevance: Double, val complexity: Double, val dataAvailability: Double,
        val interactionValue: Double, val evidenceAvailability: Double,
        val redundancyPenalty: Double = 0.0, val renderingCost: Double = 0.0
    )
    data class Candidate(val type: Kind, val segmentId: String, val score: Double, val reason: String)
    data class Claim(
        val id: String, val text: String, val sourceIds: List<String>,
        val status: String = "supported", val confidence: Double? = null
    )
    enum class ActionType { OPEN_URL, EXPAND, SELECT, COPY, DOWNLOAD, SUBMIT, MEDIA_CONTROL }
    data class Action(
        val id: String, val type: ActionType, val label: String, val enabled: Boolean,
        val payload: Map<String, String> = emptyMap(), val requiresConfirmation: Boolean = false
    )
    data class Viewport(val widthDp: Int, val heightDp: Int, val device: Device, val reducedMotion: Boolean = false)
    data class RenderPlan(val intent: Intent, val layout: Layout, val selected: List<Candidate>, val fallbackToText: Boolean, val sourceIds: List<String>)

    interface Renderer {
        val kind: Kind
        fun supports(payload: Map<String, String>): Boolean
    }
    class Registry(renderers: List<Renderer>) {
        private val byKind = renderers.associateBy { it.kind }.also {
            require(it.size == renderers.size) { "Duplicate VERA renderer registration" }
        }
        fun supports(segment: Segment): Boolean = byKind[segment.kind]?.supports(segment.payload) == true
        fun registeredKinds(): Set<Kind> = byKind.keys
    }

    /** Default adapter for providers that return ordinary assistant text/Markdown. */
    fun fromMarkdown(markdown: String, provider: String? = null, status: Status = Status.COMPLETE): Response {
        val now = Instant.now().toString()
        return Response(
            id = "vera-" + UUID.randomUUID().toString(),
            status = status,
            provider = provider,
            segments = listOf(Segment(
                id = "text-0",
                order = 0,
                kind = Kind.TEXT,
                payload = mapOf("markdown" to markdown),
                ready = status != Status.STREAMING
            )),
            updatedAt = now
        )
    }

    fun score(f: Features): Double {
        val values = listOf(f.intentRelevance, f.complexity, f.dataAvailability, f.interactionValue,
            f.evidenceAvailability, f.redundancyPenalty, f.renderingCost)
        require(values.all { it.isFinite() && it in 0.0..1.0 }) { "VERA feature values must be normalized to 0..1" }
        val score = .25*f.intentRelevance + .15*f.complexity + .20*f.dataAvailability +
            .15*f.interactionValue + .15*f.evidenceAvailability - .07*f.redundancyPenalty - .03*f.renderingCost
        return score.coerceIn(0.0, 1.0)
    }

    fun validateSources(response: Response): Response {
        // A source ID must resolve to exactly one safe source. Keeping the first safe
        // occurrence avoids ambiguous citation targets when provider output repeats IDs.
        // Resolve duplicate IDs before URL validation: an unsafe first occurrence must
        // not be silently replaced by a later record with the same identity.
        val safeSources = response.sources.asSequence()
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
            .filter { isSafeHttpUrl(it.url) }
            .toList()
        val safeIds = safeSources.map { it.id }.toSet()
        val segments = response.segments.map { segment ->
            segment.copy(sourceIds = segment.sourceIds.filter { it in safeIds }.distinct())
        }
        return response.copy(segments = segments, sources = safeSources)
    }

    /** Referential integrity only; semantic claim support still requires source assessment. */
    fun validateClaims(claims: List<Claim>, sources: List<Source>): List<Claim> {
        val sourceIds = sources.filter { isSafeHttpUrl(it.url) }.map { it.id }.toSet()
        return claims.map { claim ->
            val valid = claim.sourceIds.filter { it in sourceIds }.distinct()
            claim.copy(sourceIds = valid, status = if (valid.isEmpty()) "unsupported" else "unverified")
        }
    }

    /** Allowlisted action validation. The UI must still enforce authentication and authorization. */
    fun validateActions(actions: List<Action>, permissions: Set<String>): List<Action> =
        actions.map { action ->
            val permission = action.type.name.lowercase(Locale.US)
            val urlRequired = action.type == ActionType.OPEN_URL || action.type == ActionType.DOWNLOAD
            val urlValid = !urlRequired || action.payload["url"]?.let(::isSafeHttpUrl) == true
            val payloadValid = when (action.type) {
                ActionType.EXPAND, ActionType.SELECT -> !action.payload["targetId"].isNullOrBlank()
                ActionType.COPY -> action.payload.containsKey("text")
                ActionType.SUBMIT -> !action.payload["formId"].isNullOrBlank()
                ActionType.MEDIA_CONTROL -> action.payload["command"] in setOf("play", "pause", "stop")
                ActionType.OPEN_URL, ActionType.DOWNLOAD -> urlValid
            }
            action.copy(
                enabled = action.enabled && payloadValid && permission in permissions,
                requiresConfirmation = action.requiresConfirmation ||
                    action.type == ActionType.SUBMIT || action.type == ActionType.DOWNLOAD
            )
        }

    fun isSafeHttpUrl(raw: String): Boolean = try {
        val uri = URI(raw.trim())
        val host = uri.host?.lowercase(Locale.US)?.removePrefix("[")?.removeSuffix("]") ?: ""
        val privateHost = host == "localhost" || host.endsWith(".local") ||
            host == "0.0.0.0" || host.startsWith("127.") || host.startsWith("10.") ||
            host.startsWith("192.168.") || host.startsWith("169.254.") ||
            host == "::1" || host == "0:0:0:0:0:0:0:1" ||
            (host.contains(":") && (host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:"))) ||
            Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..+").matches(host)
        (uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) &&
            host.isNotBlank() && !privateHost && uri.userInfo == null
    } catch (_: Exception) { false }

    private fun hasGroundedMapCoordinates(payload: Map<String, String>): Boolean {
        val latitude = payload["lat"]?.toDoubleOrNull() ?: return false
        val longitude = payload["lng"]?.toDoubleOrNull() ?: return false
        return latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
    }

    fun classify(request: String): Intent {
        val q = request.lowercase(Locale.US)
        return when {
            Regex("\\b(compare|versus|\\bvs\\.?|difference between|pros and cons)\\b").containsMatchIn(q) -> Intent.COMPARE
            Regex("\\b(route|directions|navigate|map to)\\b").containsMatchIn(q) -> Intent.NAVIGATE
            Regex("\\b(latest|recent|research|sources|news|current)\\b").containsMatchIn(q) -> Intent.RESEARCH
            Regex("\\b(debug|fix|error|not working|broken|troubleshoot)\\b").containsMatchIn(q) -> Intent.TROUBLESHOOT
            Regex("\\b(recommend|suggest|which should|best)\\b").containsMatchIn(q) -> Intent.RECOMMEND
            Regex("\\b(summarize|summary|tl;dr)\\b").containsMatchIn(q) -> Intent.SUMMARIZE
            Regex("\\b(calculate|solve|equation|\\d+\\s*[+*/-]\\s*\\d+)\\b").containsMatchIn(q) -> Intent.CALCULATE
            Regex("\\b(how to|steps|tutorial|walk me through)\\b").containsMatchIn(q) -> Intent.CREATE
            Regex("\\b(explain|why|how does|what is)\\b").containsMatchIn(q) -> Intent.EXPLAIN
            Regex("\\b(show me|find|where is|discover)\\b").containsMatchIn(q) -> Intent.DISCOVER
            else -> Intent.UNKNOWN
        }
    }

    fun plan(response: Response, request: String, viewport: Viewport, registry: Registry): RenderPlan {
        val safe = validateSources(response)
        val intent = classify(request)
        val sourceIds = safe.sources.map { it.id }.toSet()
        val candidates = safe.segments.filter { segment ->
            segment.ready && registry.supports(segment) &&
                (segment.kind != Kind.MAP || hasGroundedMapCoordinates(segment.payload))
        }.mapNotNull { segment ->
            val evidence = if (segment.sourceIds.any { it in sourceIds }) 1.0 else 0.0
            val data = if (segment.payload.isNotEmpty()) 1.0 else 0.0
            val relevance = when (intent) {
                Intent.COMPARE -> if (segment.kind in setOf(Kind.TABLE, Kind.PRODUCT, Kind.IMAGE, Kind.GALLERY)) .95 else .35
                Intent.NAVIGATE -> if (segment.kind in setOf(Kind.MAP, Kind.PLACE)) 1.0 else .2
                Intent.RESEARCH -> if (segment.kind in setOf(Kind.CITATION, Kind.NEWS, Kind.TABLE)) .9 else .4
                Intent.DISCOVER -> if (segment.kind in setOf(Kind.IMAGE, Kind.GALLERY, Kind.PLACE, Kind.BUSINESS)) .9 else .4
                else -> if (segment.kind == Kind.TEXT) .25 else .7
            }
            val interactionValue = when (segment.kind) {
                Kind.MAP, Kind.GALLERY, Kind.INTERACTIVE -> .8
                Kind.CHART, Kind.TABLE, Kind.DOCUMENT, Kind.PRODUCT, Kind.BUSINESS, Kind.PLACE -> .75
                else -> .2
            }
            val score = score(Features(relevance, segment.importance.coerceIn(0.0,1.0), data,
                interactionValue,
                evidence, renderingCost = if (viewport.device == Device.MOBILE && segment.kind in setOf(Kind.CHART, Kind.MAP)) .25 else .05))
            if (score >= .58 && data >= .5) Candidate(segment.kind, segment.id, score, "Validated payload; intent=$intent") else null
        }.sortedByDescending { it.score }
        val deduped = candidates.distinctBy { it.type to it.segmentId }.take(if (viewport.device == Device.MOBILE) 4 else 8)
        val layout = when {
            deduped.isEmpty() -> Layout.TEXT
            intent == Intent.COMPARE -> Layout.COMPARISON
            intent == Intent.NAVIGATE && deduped.any { it.type == Kind.MAP } -> Layout.MAP_WITH_DETAILS
            deduped.count { it.type == Kind.IMAGE || it.type == Kind.GALLERY } >= 3 ||
                deduped.any { candidate ->
                    candidate.type == Kind.GALLERY &&
                        (safe.segments.firstOrNull { it.id == candidate.segmentId }
                            ?.payload?.get("conceptCount")?.toIntOrNull() ?: 0) >= 3
                } -> if (viewport.widthDp < 600) Layout.CAROUSEL else Layout.COLLAGE
            deduped.any { it.type == Kind.CHART } -> Layout.CHART
            deduped.any { it.type == Kind.TABLE } -> Layout.TABLE
            deduped.size == 1 -> Layout.HERO
            else -> Layout.STACK
        }
        return RenderPlan(intent, layout, deduped, deduped.isEmpty(), deduped.flatMap { candidate ->
            safe.segments.firstOrNull { it.id == candidate.segmentId }?.sourceIds.orEmpty()
        }.distinct())
    }

    /** Prompt-side guardrails connect deterministic VERA policy to the existing provider stream. */
    fun promptDirective(request: String, responseStyle: String): String {
        val intent = classify(request)
        val mobile = "Prioritize a phone-first layout; stack or horizontally scroll dense content instead of shrinking text."
        val policy = when (intent) {
            Intent.COMPARE -> "Use parallel comparison fields and a compact table only when comparable data is present."
            Intent.NAVIGATE -> "Only render maps/routes from real tool-provided locations or coordinates; otherwise provide text."
            Intent.RESEARCH -> "Keep claim-to-source attribution; cite only actual source records and never infer a source from a URL-like string."
            Intent.DISCOVER -> "Use image/entity visuals only when real validated results exist; retain descriptive text fallback."
            Intent.TROUBLESHOOT -> "Prefer ordered diagnostic steps and safe fallbacks; do not claim a fix before verification."
            Intent.CALCULATE -> "Keep calculations text-first and show units and checked arithmetic."
            Intent.SUMMARIZE -> "Preserve source claims and qualifications without adding facts."
            Intent.CREATE -> "Use clear ordered steps where procedural; do not fabricate controls."
            Intent.EXPLAIN -> "Use a concise explanation and a diagram only when structured relationships are available."
            else -> "Keep ordinary conversation text-first; do not force a visual card."
        }
        val detail = when (responseStyle.lowercase(Locale.US)) {
            "concise" -> "Keep the response compact without omitting required facts."
            "detailed" -> "Provide complete, organized detail without duplicated components."
            else -> "Use balanced detail and descriptive hierarchy."
        }
        return "[VERA PIPELINE DIRECTIVE]\nIntent=$intent\n$policy\n$mobile\n$detail\n" +
            "Never execute model HTML/JavaScript. Do not fabricate citations, coordinates, prices, ratings, images or actions. " +
            "Validate required data and capability availability; if unavailable, render useful text instead. " +
            "Keep sources adjacent to supported claims, preserve stable component identity, and avoid duplicate visuals."
    }
}
