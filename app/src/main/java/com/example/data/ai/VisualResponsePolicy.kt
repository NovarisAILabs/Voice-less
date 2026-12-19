package com.example.data.ai

import java.util.Locale

/**
 * Deterministic policy layer for deciding whether a conversational answer benefits from
 * a visual response and, when it does, selecting an appropriate visual composition.
 *
 * The model still writes the answer. This policy supplies a stable, request-specific
 * contract so the model does not turn every answer into a card or map.
 */
internal object VisualResponsePolicy {

    private enum class Intent {
        PLAIN, PLACE, OBJECT, COMPARISON, HOW_TO, CONCEPT, DATA, IMAGE_REQUEST
    }

    private enum class Layout {
        NONE, PLACE_EDITORIAL, HERO_COLLAGE, BENTO, COMPARISON, STEP_SEQUENCE, DIAGRAM
    }

    private data class Decision(
        val intent: Intent,
        val layout: Layout,
        val reason: String,
        val imageCount: Int,
        val mapAllowed: Boolean
    )

    private val plainSignals = listOf(
        Regex("\\b(hi|hello|hey|good morning|good afternoon|good evening|thanks|thank you|okay|ok|alright)\\b"),
        Regex("\\b(define|definition of|meaning of|what does .* mean)\\b"),
        Regex("\\b(solve|calculate|compute|what is \\d|\\d\\s*[+*/-]\\s*\\d)\\b"),
        Regex("\\b(write|rewrite|draft|proofread|translate|summarize this|fix this sentence)\\b")
    )
    private val placeSignals = Regex(
        "\\b(palace|museum|landmark|monument|building|church|mosque|temple|castle|bridge|stadium|park|waterfall|beach|city|town|village|university|airport|hotel|restaurant|market|historic site)\\b"
    )
    private val visualSignals = Regex(
        "\\b(show me|picture of|photo of|image of|what does .* look like|visual|illustrate|identify this|architecture|interior|exterior|design|artwork|painting|sculpture|animal|plant|flower|food|dish|car|phone|laptop|outfit|fashion)\\b"
    )
    private val compareSignals = Regex(
        "\\b(compare|comparison|versus|vs\\.?|difference between|similarities|pros and cons|which is better)\\b"
    )
    private val howToSignals = Regex(
        "\\b(how to|steps to|step-by-step|tutorial|walk me through|process of|how does .* work)\\b"
    )
    private val conceptSignals = Regex(
        "\\b(explain|understand|break down|visualize|structure of|parts of|anatomy|solar system|water cycle|life cycle|architecture of)\\b"
    )
    private val dataSignals = Regex(
        "\\b(chart|graph|plot|trend|statistics|data|dashboard|timeline|map of|route|directions)\\b"
    )

    fun buildDirective(prompt: String, responseStyle: String): String {
        val decision = classify(prompt)
        val verbosity = when (responseStyle.lowercase(Locale.US)) {
            "concise" -> "Keep the explanation compact; retain only the most useful facts."
            "detailed" -> "Give a thorough explanation with clear hierarchy, but avoid repetitive sections."
            else -> "Use a balanced, conversational explanation."
        }
        val layoutRule = when (decision.layout) {
            Layout.NONE -> "Return normal conversational Markdown only. Do not create an aurora-widget, image gallery, map, or decorative card."
            Layout.PLACE_EDITORIAL -> "Use one compact place-editorial widget: accurate subject heading, a clean hero-led photo collage only if suitable photos exist, 3-5 verified facts, and a concise location line. A map is allowed only with verified coordinates already available in context."
            Layout.HERO_COLLAGE -> "Use a clean image-first hero collage with 1-3 distinct, relevant photos. No outer wrapper/header box around the collage. Put a concise explanation outside or immediately after it."
            Layout.BENTO -> "Use a ranked Bento composition: one dominant representative image, up to two supporting images, and at most one context tile. Captions must be short and informative."
            Layout.COMPARISON -> "Use a comparison layout with equally weighted subjects, matching image scale, parallel labels, and a compact Markdown comparison table. Do not imply a winner unless evidence supports it."
            Layout.STEP_SEQUENCE -> "Use a numbered step sequence. Add one relevant visual per major step only when the visual materially clarifies the action; do not create decorative galleries."
            Layout.DIAGRAM -> "Use a simple labeled explanatory diagram or structured visual breakdown when supported. Keep labels readable and explain the important relationships in text."
        }
        val imageRule = if (decision.imageCount == 0) {
            "Do not request images."
        } else {
            "Request at most ${decision.imageCount} distinct images. Each query must identify a different useful view or subject; avoid duplicates, generic stock imagery, logos, and unrelated search matches. If an image cannot be reliably sourced, omit it."
        }
        val mapRule = if (decision.mapAllowed) {
            "A map may be included only if the answer concerns a real physical place and verified coordinates are present. Never infer or invent coordinates."
        } else {
            "Do not include a map."
        }
        return """
            [AURORA VISUAL RESPONSE POLICY]
            Intent: ${decision.intent.name}
            Selected composition: ${decision.layout.name}
            Decision: ${decision.reason}
            $layoutRule
            $imageRule
            $mapRule
            $verbosity
            Visual design system:
            - Use a restrained, theme-aware palette: readable foreground, muted secondary text, one accent for links and meaningful emphasis. Respect the app's light/dark theme; never hardcode a light-only or dark-only surface.
            - Establish typography hierarchy with a clear subject title, smaller section headings, readable body copy, and compact metadata. Keep line lengths comfortable and avoid oversized all-caps labels.
            - Use spacing and weight before adding borders or background panels. Keep ordinary prose unboxed; reserve surfaces for genuinely interactive or grouped content.
            - Make controls visibly tappable with clear labels, adequate touch targets, keyboard focus states where applicable, and a clear pressed/expanded state.
            - Use real interactions only: gallery navigation, map expansion, source links, copy controls, and follow-up actions. Never imply a control works unless the app provides its handler.
            - Keep animations subtle and short; respect reduced-motion preferences. Preserve responsive layouts on narrow phone screens.
            Quality gates:
            - Answer the actual question first; visuals support the answer and never replace essential explanation.
            - Do not repeat the prompt, pad the reply, or force a visual component.
            - Distinguish verified facts from uncertainty. Do not invent dates, locations, image provenance, coordinates, prices, or citations.
            - Use semantic headings, short paragraphs, and lists only when they improve scanning.
            - Keep one visual widget per response unless a second independent visual is genuinely necessary.
            - If visual retrieval fails, preserve a complete text answer and omit empty visual shells.
            - Avoid visual widgets for code, writing artifacts, simple calculations, greetings, confirmations, and short definitions.
        """.trimIndent()
    }

    private fun classify(rawPrompt: String): Decision {
        val prompt = rawPrompt.trim()
        val text = prompt.lowercase(Locale.US)
        if (text.isBlank() || text.length < 3 || plainSignals.any { it.containsMatchIn(text) } &&
            !visualSignals.containsMatchIn(text) && !placeSignals.containsMatchIn(text)) {
            return Decision(Intent.PLAIN, Layout.NONE, "The request is conversational or is better answered directly as text.", 0, false)
        }
        if (Regex("\\b(no images?|without (images?|pictures?|photos?)|text only|don't show (me )?(images?|pictures?|photos?))\\b").containsMatchIn(text)) {
            return Decision(Intent.PLAIN, Layout.NONE, "The user explicitly requested a text-only response.", 0, false)
        }
        if (compareSignals.containsMatchIn(text)) {
            return Decision(Intent.COMPARISON, Layout.COMPARISON, "The request asks to compare multiple subjects.", 2, false)
        }
        if (howToSignals.containsMatchIn(text)) {
            return Decision(Intent.HOW_TO, Layout.STEP_SEQUENCE, "The request is procedural and benefits from ordered steps.", 2, false)
        }
        if (placeSignals.containsMatchIn(text) && (visualSignals.containsMatchIn(text) ||
                Regex("\\b(show|visit|where|location|history|architecture|inside|exterior|photos?)\\b").containsMatchIn(text))) {
            return Decision(Intent.PLACE, Layout.PLACE_EDITORIAL, "The request is about a real-world place or landmark.", 3, true)
        }
        if (dataSignals.containsMatchIn(text)) {
            return Decision(Intent.DATA, Layout.DIAGRAM, "The request asks for spatial, temporal, or data relationships.", 0, text.contains("map") || text.contains("route"))
        }
        if (visualSignals.containsMatchIn(text)) {
            return Decision(Intent.IMAGE_REQUEST, Layout.HERO_COLLAGE, "The user explicitly asks for visual material or a visually identifiable subject.", 3, false)
        }
        if (conceptSignals.containsMatchIn(text)) {
            return Decision(Intent.CONCEPT, Layout.DIAGRAM, "The concept has relationships or structure that a diagram can clarify.", 0, false)
        }
        return Decision(Intent.PLAIN, Layout.NONE, "No strong signal shows that a visual would improve the answer.", 0, false)
    }
}
