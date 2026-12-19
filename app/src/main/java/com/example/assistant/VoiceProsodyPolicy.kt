package com.example.assistant

/**
 * Converts conversational signals into a provider-neutral speech plan.
 * The visible chat response is never modified: only the private TTS copy changes.
 * All providers receive natural language and punctuation, never literal stage directions.
 */
internal object VoiceProsodyPolicy {
    enum class Mood { NEUTRAL, LAUGHING, CURIOUS, SURPRISED, EMPATHETIC, CELEBRATORY }

    data class SpeechPlan(val text: String, val mood: Mood, val speedMultiplier: Float)

    private val spokenCues = linkedMapOf(
        "🤣" to "Ha ha ha!", "😂" to "Ha ha!", "😆" to "Haha!", "😄" to "Heh!",
        "😊" to "", "🙂" to "", "😉" to "", "😮" to "Oh!", "😲" to "Oh!",
        "🤔" to "Hmm...", "😅" to "Heh...", "🥳" to "That's great!",
        "🎉" to "That's wonderful!", "👏" to "Well done!", "👍" to "",
        "❤️" to "", "💛" to "", "🙏" to "", "🔥" to "", "✨" to ""
    )

    fun createPlan(raw: String, baseSpeed: Float = 1f): SpeechPlan {
        val mood = when {
            raw.contains("🤣") || raw.contains("😂") || raw.contains("😆") || raw.contains("😄") -> Mood.LAUGHING
            raw.contains("🤔") -> Mood.CURIOUS
            raw.contains("😮") || raw.contains("😲") -> Mood.SURPRISED
            raw.contains("🥳") || raw.contains("🎉") || raw.contains("👏") -> Mood.CELEBRATORY
            raw.contains("😔") || raw.contains("😢") || raw.contains("🥺") || raw.contains("😟") -> Mood.EMPATHETIC
            else -> Mood.NEUTRAL
        }
        val trailingVisualCue = spokenCues.any { (emoji, cue) ->
            cue.isBlank() && raw.trimEnd().endsWith(emoji)
        }
        var speech = raw
        // Laughter marks the end of the preceding spoken thought before the laugh cue.
        listOf("🤣", "😂", "😆", "😄").forEach { emoji ->
            val cue = spokenCues.getValue(emoji)
            speech = Regex("([\\p{L}\\p{N}])\\s*${Regex.escape(emoji)}(?=\\s+\\S)")
                .replace(speech) { match -> "${match.groupValues[1]}. $cue" }
        }
        spokenCues.forEach { (emoji, cue) ->
            speech = speech.replace(emoji, if (cue.isBlank()) " " else " $cue ")
        }
        speech = speech
            .replace(Regex("\\s+"), " ")
            .replace(Regex(" +([,.;!?])"), "$1")
            .replace(Regex("([!?]){3,}"), "$1$1")
            .trim()
        // A terminal decorative emoji often replaces the user's final punctuation.
        // Restore a natural sentence ending only when that emoji was removed.
        if (trailingVisualCue && speech.isNotEmpty() && speech.last() !in ".!?") {
            speech += "."
        }

        // Small, bounded pace changes are applied only to engines with a speed control.
        val multiplier = when (mood) {
            Mood.LAUGHING -> 1.04f
            Mood.CURIOUS, Mood.EMPATHETIC -> 0.96f
            Mood.SURPRISED, Mood.CELEBRATORY -> 1.02f
            Mood.NEUTRAL -> 1f
        }
        return SpeechPlan(speech, mood, (baseSpeed * multiplier).coerceIn(0.6f, 2f))
    }

    fun toSpeechText(raw: String): String = createPlan(raw).text
}
