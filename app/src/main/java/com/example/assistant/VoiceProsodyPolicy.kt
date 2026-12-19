package com.example.assistant

/**
 * Converts a small, explicit set of conversational emoji into speakable cues.
 *
 * Emoji remain visible in chat; this policy is applied only to the TTS copy.
 * Cues are deliberately short and lexical (rather than spoken stage directions),
 * so every supported voice engine can render them without special provider APIs.
 */
internal object VoiceProsodyPolicy {
    private val spokenCues = linkedMapOf(
        "🤣" to "Ha ha ha!",
        "😂" to "Ha ha!",
        "😆" to "Haha!",
        "😄" to "Heh!",
        "😊" to "",
        "🙂" to "",
        "😉" to "",
        "😮" to "Oh!",
        "😲" to "Oh!",
        "🤔" to "Hmm...",
        "😅" to "Heh...",
        "🥳" to "That's great!",
        "🎉" to "That's wonderful!",
        "👏" to "Well done!",
        "👍" to "",
        "❤️" to "",
        "💛" to "",
        "🙏" to "",
        "🔥" to "",
        "✨" to ""
    )

    fun toSpeechText(raw: String): String {
        var result = raw
        // Longer/multi-code-point forms are handled before their shorter variants.
        spokenCues.forEach { (emoji, cue) ->
            result = result.replace(emoji, if (cue.isBlank()) " " else " $cue ")
        }
        return result
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex(" +([,.;!?])"), "$1")
            .replace(Regex("([!?]){3,}"), "$1$1")
            .trim()
    }
}
