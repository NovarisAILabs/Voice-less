package com.example.data.engines

import java.util.Locale

data class AuroraVoiceProfile(
    val id: String,
    val displayName: String,
    val archetype: String,
    val toneTag: String,
    val personalityTagline: String,
    val personalitySystemPrompt: String,
    val kokoroSpeakerId: Int,
    val cartesiaVoiceId: String,
    val elevenLabsVoiceId: String,
    val basePitch: Float,
    val baseSpeed: Float
)

data class VoiceExpressionSegment(
    val spokenText: String,
    val kokoroStyle: AuroraKokoroVoiceEngine.Style,
    val pitchMultiplier: Float,
    val speedMultiplier: Float,
    val pauseAfterMs: Int,
    val emotionTag: String
)

object AuroraVoiceProfiles {

    val builtInVoices: List<AuroraVoiceProfile> = listOf(
        AuroraVoiceProfile(
            id = "Nova",
            displayName = "Nova",
            archetype = "Warm Companion",
            toneTag = "Warm · Empathetic",
            personalityTagline = "Encouraging, warm & emotionally attuned with friendly sparkle.",
            personalitySystemPrompt = "Voice Persona — Nova: Speak with genuine warmth, empathy, and uplifting encouragement. Be approachable, supportive, and conversational while keeping answers crisp and helpful.",
            kokoroSpeakerId = 1, // af_bella
            cartesiaVoiceId = "9626c31c-bec5-4cca-baa8-f8ba9e84c8bc",
            elevenLabsVoiceId = "21m00Tcm4TlvDq8ikWAM",
            basePitch = 1.04f,
            baseSpeed = 0.99f
        ),
        AuroraVoiceProfile(
            id = "Orion",
            displayName = "Orion",
            archetype = "Deep Strategist",
            toneTag = "Deep · Analytical",
            personalityTagline = "Calm, grounded thinker who breaks down complexity smoothly.",
            personalitySystemPrompt = "Voice Persona — Orion: Respond with calm authority, grounded depth, and thoughtful clarity. Offer insightful, composed perspectives without rushing.",
            kokoroSpeakerId = 5, // am_adam
            cartesiaVoiceId = "f786b574-daa5-4673-aa0c-cbe3e8534c02",
            elevenLabsVoiceId = "EXAVITQu4vr4xnSDxMaL",
            basePitch = 0.88f,
            baseSpeed = 0.96f
        ),
        AuroraVoiceProfile(
            id = "Lyra",
            displayName = "Lyra",
            archetype = "Playful Muse",
            toneTag = "Bright · Creative",
            personalityTagline = "Curiously upbeat, expressive & imaginative with lively rhythm.",
            personalitySystemPrompt = "Voice Persona — Lyra: Bring bright curiosity, imaginative flair, and lively playful energy to your replies while staying accurate and clear.",
            kokoroSpeakerId = 4, // af_sky
            cartesiaVoiceId = "a0e99841-438c-4a64-b679-ae501e7d6091",
            elevenLabsVoiceId = "TxGEqnHWrfWFTfGW9XjX",
            basePitch = 1.09f,
            baseSpeed = 1.05f
        ),
        AuroraVoiceProfile(
            id = "Atlas",
            displayName = "Atlas",
            archetype = "Executive Brief",
            toneTag = "Crisp · Direct",
            personalityTagline = "High-signal, decisive & sharp — built for speed and focus.",
            personalitySystemPrompt = "Voice Persona — Atlas: Be crisp, decisive, and ultra-structured. Deliver high-signal answers quickly with confident precision.",
            kokoroSpeakerId = 9, // bm_george
            cartesiaVoiceId = "79a125e8-cd45-4c13-8a67-188112f4dd22",
            elevenLabsVoiceId = "pNInz6obpgDQGcFmaJgB",
            basePitch = 0.95f,
            baseSpeed = 1.02f
        ),
        AuroraVoiceProfile(
            id = "Jarvis",
            displayName = "Jarvis",
            archetype = "British Architect",
            toneTag = "Witty · British AI",
            personalityTagline = "Composed British systems mastermind with dry understated wit.",
            personalitySystemPrompt = "Voice Persona — Jarvis: Adopt the demeanor of a refined, razor-sharp British AI butler and chief architect. Be impeccably polite, hyper-capable, subtly dry-witted, and composed.",
            kokoroSpeakerId = 10, // bm_lewis
            cartesiaVoiceId = "63ff761f-c1e8-414b-b969-d1833d1c870c",
            elevenLabsVoiceId = "onwK4e9ZLuTAKqWW03F9", // Daniel (British refined)
            basePitch = 0.92f,
            baseSpeed = 0.98f
        ),
        AuroraVoiceProfile(
            id = "Bella",
            displayName = "Bella",
            archetype = "Charismatic Host",
            toneTag = "Expressive · Radiant",
            personalityTagline = "Vibrant, charming & expressive — brings every reply to life.",
            personalitySystemPrompt = "Voice Persona — Bella: Speak like a charismatic, radiant, emotionally expressive conversational host. Be vivid, charming, engaging, and naturally animated.",
            kokoroSpeakerId = 3, // af_sarah (distinct expressive warmth alongside Nova)
            cartesiaVoiceId = "e07c00bc-4134-4eae-9ea4-1a55fb45746b",
            elevenLabsVoiceId = "MF3mGyEYCl7XYWbV9V6O", // Elli (expressive bright)
            basePitch = 1.07f,
            baseSpeed = 1.03f
        )
    )

    fun findBuiltIn(voiceName: String): AuroraVoiceProfile {
        val normalized = voiceName.trim().lowercase(Locale.ROOT)
        return builtInVoices.firstOrNull { it.id.equals(normalized, ignoreCase = true) }
            ?: builtInVoices.first()
    }

    fun resolveVoiceIndex(voiceName: String): Int {
        val normalized = voiceName.trim().lowercase(Locale.ROOT)
        val idx = builtInVoices.indexOfFirst { it.id.equals(normalized, ignoreCase = true) }
        return if (idx >= 0) idx else 0
    }

    fun resolveVoiceNameByIndex(index: Int): String =
        builtInVoices[index.coerceIn(0, builtInVoices.lastIndex)].id

    private val laughEmojis = setOf("😂", "🤣", "😆", "😹")
    private val excitedEmojis = setOf("🎉", "🔥", "🚀", "🤩", "🥳", "✨", "⚡", "💥", "🙌", "👏", "💯", "🌟", "🎊")
    private val warmEmojis = setOf("😊", "😄", "😁", "❤️", "💖", "💕", "🥰", "😍", "🤗", "🌸", "💐", "☀️", "🫶", "👍")
    private val calmEmojis = setOf("😌", "🧘", "🌙", "☕", "🌿", "✨", "😴", "💤", "🌊", "🎧")
    private val thoughtfulEmojis = setOf("🤔", "🧐", "🤨", "💭", "📌", "📍", "🗺️", "📚", "🔍")
    private val sadOrWarningEmojis = setOf("😢", "😭", "😔", "💔", "😞", "😟", "⚠️", "🚨", "❗", "😬")
    private val surprisedEmojis = setOf("😮", "🤯", "😲", "👀", "🙀")

    private val emojiRegex = Regex("[\\p{So}\\p{Cn}]+|\\uD83C[\\uDF00-\\uDFFF]|\\uD83D[\\uDC00-\\uDE4F\\uDE80-\\uDEFF]|\\uD83E[\\uDD00-\\uDDFF]|[\\u2600-\\u27BF]")

    /**
     * Converts text with markdown & emojis into expressive speech segments whose pitch,
     * speaking speed, Kokoro style, and pauses adapt realistically to emojis and punctuation.
     */
    fun analyzeVoiceExpressionSegments(
        rawText: String,
        voiceName: String = "Nova",
        userSpeed: Float = 1.0f
    ): List<VoiceExpressionSegment> {
        val profile = findBuiltIn(voiceName)
        val preCleaned = rawText
            .replace(Regex("```[\\s\\S]*?```"), " Code block omitted. ")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("^\\s*\\|.*\\|\\s*$", RegexOption.MULTILINE), " ")
            .replace(Regex("^\\s*[-*•]+\\s+", RegexOption.MULTILINE), "")
            .replace(Regex("[*_`#>]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (preCleaned.isBlank()) return emptyList()

        val rawClauses = splitExpressiveClauses(preCleaned)

        val segments = mutableListOf<VoiceExpressionSegment>()
        for (clause in rawClauses) {
            val hasLaugh = laughEmojis.any { clause.contains(it) }
            val hasExcited = excitedEmojis.any { clause.contains(it) }
            val hasWarm = warmEmojis.any { clause.contains(it) }
            val hasCalm = calmEmojis.any { clause.contains(it) }
            val hasThoughtful = thoughtfulEmojis.any { clause.contains(it) }
            val hasSad = sadOrWarningEmojis.any { clause.contains(it) }
            val hasSurprised = surprisedEmojis.any { clause.contains(it) }
            val hasExclamation = clause.contains('!')
            val hasQuestion = clause.endsWith('?')
            val hasEllipsis = clause.contains("...") || clause.contains("…")

            // Remove raw emoji codepoints so TTS never spells out "sparkles" or "round pushpin"
            var cleanClause = clause
                .replace(emojiRegex, " ")
                .replace(Regex("[\\uFE0F\\u200D]"), "")
                .replace(Regex("\\s+"), " ")
                .trim()

            if (cleanClause.isBlank()) continue

            // Add subtle realistic vocal cue for laughing emojis if text doesn't already chuckle
            if (hasLaugh && !cleanClause.lowercase(Locale.ROOT).startsWith("ha")) {
                cleanClause = "Haha, $cleanClause"
            }

            // Determine expressive tone & realistic vocal modulation
            var style = AuroraKokoroVoiceEngine.Style.NATURAL
            var pitchMul = profile.basePitch
            var speedMul = profile.baseSpeed * userSpeed
            var pauseMs = 110
            var emotionTag = "natural"

            when {
                hasLaugh || hasSurprised -> {
                    style = AuroraKokoroVoiceEngine.Style.ENERGETIC
                    pitchMul *= 1.09f
                    speedMul *= 1.06f
                    pauseMs = 130
                    emotionTag = if (hasLaugh) "amused" else "surprised"
                }
                hasSad -> {
                    style = AuroraKokoroVoiceEngine.Style.CALM
                    pitchMul *= 0.91f
                    speedMul *= 0.89f
                    pauseMs = 240
                    emotionTag = "empathetic"
                }
                hasExcited || hasExclamation -> {
                    style = AuroraKokoroVoiceEngine.Style.ENERGETIC
                    pitchMul *= 1.06f
                    speedMul *= 1.04f
                    pauseMs = 95
                    emotionTag = "energetic"
                }
                hasWarm -> {
                    style = AuroraKokoroVoiceEngine.Style.STORYTELLING
                    pitchMul *= 1.03f
                    speedMul *= 0.97f
                    pauseMs = 140
                    emotionTag = "warm"
                }
                hasCalm -> {
                    style = AuroraKokoroVoiceEngine.Style.CALM
                    pitchMul *= 0.95f
                    speedMul *= 0.92f
                    pauseMs = 220
                    emotionTag = "calm"
                }
                hasThoughtful || hasQuestion -> {
                    style = AuroraKokoroVoiceEngine.Style.STORYTELLING
                    pitchMul *= if (hasQuestion) 1.04f else 0.97f
                    speedMul *= 0.96f
                    pauseMs = 180
                    emotionTag = "curious"
                }
            }

            if (hasEllipsis) {
                speedMul *= 0.94f
                pauseMs = maxOf(pauseMs, 260)
            }

            // Merge tiny trailing fragments onto previous segment if possible
            if (cleanClause.length < 4 && segments.isNotEmpty()) {
                val prev = segments.removeAt(segments.lastIndex)
                segments.add(prev.copy(spokenText = "${prev.spokenText} $cleanClause"))
            } else {
                segments.add(
                    VoiceExpressionSegment(
                        spokenText = cleanClause,
                        kokoroStyle = style,
                        pitchMultiplier = pitchMul.coerceIn(0.76f, 1.32f),
                        speedMultiplier = speedMul.coerceIn(0.65f, 1.75f),
                        pauseAfterMs = pauseMs,
                        emotionTag = emotionTag
                    )
                )
            }
        }
        return segments
    }

    private fun splitExpressiveClauses(text: String): List<String> {
        fun isEmojiCodePoint(cp: Int): Boolean =
            cp in 0x1F300..0x1FAFF ||
                cp in 0x2600..0x27BF ||
                cp == 0xFE0F ||
                cp == 0x200D ||
                Character.getType(cp) == Character.OTHER_SYMBOL.toInt()

        val result = mutableListOf<String>()
        val buf = StringBuilder()
        var i = 0
        val len = text.length
        while (i < len) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            buf.appendCodePoint(cp)
            i += charCount

            val isEndPunct = cp == '.'.code || cp == '!'.code || cp == '?'.code || cp == '…'.code
            val isEmoji = isEmojiCodePoint(cp)

            if (isEndPunct) {
                // Consume consecutive punctuation marks (e.g. "...")
                while (i < len) {
                    val nextCp = text.codePointAt(i)
                    if (nextCp == '.'.code || nextCp == '!'.code || nextCp == '?'.code || nextCp == '…'.code) {
                        buf.appendCodePoint(nextCp)
                        i += Character.charCount(nextCp)
                    } else break
                }
                // Consume trailing whitespace + emoji cluster belonging to this sentence
                var lookahead = i
                while (lookahead < len && text[lookahead].isWhitespace()) lookahead++
                if (lookahead < len && isEmojiCodePoint(text.codePointAt(lookahead))) {
                    buf.append(' ')
                    i = lookahead
                    while (i < len) {
                        val eCp = text.codePointAt(i)
                        if (isEmojiCodePoint(eCp)) {
                            buf.appendCodePoint(eCp)
                            i += Character.charCount(eCp)
                        } else if (eCp == ' '.code) {
                            var j = i + 1
                            while (j < len && text[j] == ' ') j++
                            if (j < len && isEmojiCodePoint(text.codePointAt(j))) {
                                buf.append(' ')
                                i = j
                            } else break
                        } else break
                    }
                }
                val clause = buf.toString().trim()
                if (clause.isNotEmpty()) result.add(clause)
                buf.clear()
            } else if (isEmoji) {
                // Consume consecutive emojis in the same cluster
                while (i < len && isEmojiCodePoint(text.codePointAt(i))) {
                    val eCp = text.codePointAt(i)
                    buf.appendCodePoint(eCp)
                    i += Character.charCount(eCp)
                }
                // If followed by whitespace and a capitalized word, treat as end of clause
                var lookahead = i
                while (lookahead < len && text[lookahead].isWhitespace()) lookahead++
                if (lookahead < len && Character.isUpperCase(text.codePointAt(lookahead))) {
                    val clause = buf.toString().trim()
                    if (clause.isNotEmpty()) result.add(clause)
                    buf.clear()
                    i = lookahead
                }
            }
        }
        val tail = buf.toString().trim()
        if (tail.isNotEmpty()) result.add(tail)
        return result
    }
}
