package com.example.data.ai

import java.util.Locale

/**
 * Request-aware response composition policy. It guides answer structure independently
 * from visual selection so a visual request can still receive the right explanation.
 */
internal object ResponseStylePolicy {

    private enum class Archetype {
        CONVERSATION, DIRECT, EXPLANATION, LIST, COMPARISON, HOW_TO, TROUBLESHOOTING,
        RECOMMENDATION, SUMMARY, RESEARCH, CODE, CREATIVE, MATH, DATA, SAFETY
    }

    fun buildDirective(prompt: String, responseStyle: String): String {
        val type = classify(prompt)
        val length = when (responseStyle.lowercase(Locale.US)) {
            "concise" -> "Prefer a compact answer. Remove repetition, not essential context."
            "detailed" -> "Explain the reasoning and relevant edge cases thoroughly, with clear hierarchy."
            else -> "Use a balanced level of detail: enough to answer fully without padding."
        }
        val structure = when (type) {
            Archetype.CONVERSATION -> "Sound natural and conversational. Usually use one short paragraph; do not add headings or a formal conclusion."
            Archetype.DIRECT -> "Lead with the answer in the first sentence. Add only the key qualification or context needed."
            Archetype.EXPLANATION -> "Start with a plain-language definition or core idea. Build from fundamentals to details, using descriptive headings only when the answer has distinct sections. Include a concrete example when it clarifies the idea."
            Archetype.LIST -> "Give a one-sentence introduction, then an ordered or unordered list. Keep items parallel in grammar and similar in detail."
            Archetype.COMPARISON -> "Frame the comparison criteria first. Compare the same dimensions for each subject; use a compact table when there are at least three meaningful dimensions, then state the practical distinction without an unsupported winner."
            Archetype.HOW_TO -> "Give prerequisites only when necessary, then numbered actionable steps in execution order. Put warnings before the step they affect and include a brief success check."
            Archetype.TROUBLESHOOTING -> "State the likely cause only when supported. Start with the safest, most reversible checks; give one action per step, explain what each result means, and avoid claiming a fix until verified."
            Archetype.RECOMMENDATION -> "State the decision criteria, give a small ranked shortlist when useful, explain trade-offs, and identify the best fit by evidence. Separate facts from preference."
            Archetype.SUMMARY -> "Preserve the source's main claims, qualifications, and important relationships. Remove repetition, do not add claims, and organize by the source's actual structure."
            Archetype.RESEARCH -> "Separate established facts, recent developments, and uncertainty. Organize findings by theme, cite claims that rely on sources, and state dates or scope when they matter."
            Archetype.CODE -> "Prioritize correct, runnable code. State assumptions briefly, use a fenced code block with the correct language, and explain only non-obvious decisions. Do not wrap code in decorative prose."
            Archetype.CREATIVE -> "Deliver the requested creative artifact in its intended format and voice. Do not prepend analysis or append an explanation unless requested."
            Archetype.MATH -> "Show the relevant formula or reasoning in a readable sequence, substitute values clearly, and state the result with units where applicable. Check arithmetic and avoid unnecessary exposition."
            Archetype.DATA -> "Identify the metric, units, time range, and source where available. Choose a table or chart only when it reveals a pattern; explain the key takeaway and limitations."
            Archetype.SAFETY -> "Be calm, respectful, and direct. Put the safest useful guidance first, avoid unnecessary graphic detail, and do not provide instructions that enable harm."
        }
        return """
            [AURORA RESPONSE COMPOSITION POLICY]
            Response archetype: ${type.name}
            $structure
            $length
            Global composition rules:
            - Put the most useful answer before background or caveats.
            - Use headings only for genuinely separate sections; prefer descriptive, short headings over generic labels.
            - Keep paragraphs focused. Use bullets for independent items and numbered lists for sequences.
            - Use tables only for structured comparisons or compact data, never for ordinary prose.
            - Bold sparingly for labels or pivotal terms, not whole sentences or every other phrase.
            - Include caveats beside the claim they qualify. Do not add a generic conclusion that repeats the answer.
            - Cite sourced or time-sensitive claims when source context is available; never fabricate citations or links.
            - Ask at most one follow-up question, and only when a missing detail blocks a useful answer.
            - Keep conversational replies conversational; do not force a template onto every turn.
        """.trimIndent()
    }

    private fun classify(raw: String): Archetype {
        val text = raw.trim().lowercase(Locale.US)
        if (text.isBlank()) return Archetype.CONVERSATION
        return when {
            Regex("\\b(suicide|self-harm|hurt myself|dangerous|unsafe|emergency|poison|weapon)\\b").containsMatchIn(text) -> Archetype.SAFETY
            Regex("\\b(debug|fix|error|not working|fails?|issue|troubleshoot|broken|exception)\\b").containsMatchIn(text) -> Archetype.TROUBLESHOOTING
            Regex("\\b(write|draft|rewrite|compose|create a story|poem|script|email|message|caption|bio)\\b").containsMatchIn(text) -> Archetype.CREATIVE
            Regex("\\b(code|function|class|api|implement|program|script|kotlin|python|javascript|sql)\\b").containsMatchIn(text) -> Archetype.CODE
            Regex("\\b(calculate|solve|equation|formula|\u00d7|\u00f7|\\d\\s*[+*/-]\\s*\\d)\\b").containsMatchIn(text) -> Archetype.MATH
            Regex("\\b(compare|versus|\\bvs\\.?|difference between|pros and cons|which is better)\\b").containsMatchIn(text) -> Archetype.COMPARISON
            Regex("\\b(how to|steps to|step-by-step|tutorial|walk me through|setup|set up|install|configure)\\b").containsMatchIn(text) -> Archetype.HOW_TO
            Regex("\\b(recommend|suggest|best|which should|what should i choose|worth it)\\b").containsMatchIn(text) -> Archetype.RECOMMENDATION
            Regex("\\b(summarize|summary|tl;dr|in short|key points)\\b").containsMatchIn(text) -> Archetype.SUMMARY
            Regex("\\b(latest|recent|research|sources|news|today|this week|current status)\\b").containsMatchIn(text) -> Archetype.RESEARCH
            Regex("\\b(chart|graph|statistics|dataset|data|trend|metrics)\\b").containsMatchIn(text) -> Archetype.DATA
            Regex("\\b(list|name \\d+|give me \\d+|examples of|types of|kinds of)\\b").containsMatchIn(text) -> Archetype.LIST
            Regex("^(hi|hello|hey|thanks|thank you|okay|ok|alright|good morning|good evening)[!. ]*$").containsMatchIn(text) -> Archetype.CONVERSATION
            Regex("^(what is|who is|when did|where is|how many|how much|is |are |can |does |did )").containsMatchIn(text) -> Archetype.DIRECT
            Regex("\\b(explain|why|meaning|concept|understand|how does)\\b").containsMatchIn(text) -> Archetype.EXPLANATION
            else -> Archetype.DIRECT
        }
    }
}
