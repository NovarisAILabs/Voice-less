package com.example

/**
 * Small, deterministic command grammar for the in-app page assistant.
 * It never evaluates user-supplied JavaScript or submits forms.
 */
internal sealed interface AuroraBrowserCommand {
    data object ReadPage : AuroraBrowserCommand
    data class Click(val label: String) : AuroraBrowserCommand
    data class Fill(val field: String, val value: String) : AuroraBrowserCommand
}

internal object AuroraBrowserCommandParser {
    private val clickPattern = Regex("^click\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val fillPattern = Regex("^fill\\s+(.+?)\\s+with\\s+(.+)$", RegexOption.IGNORE_CASE)

    fun parse(raw: String): AuroraBrowserCommand? {
        val input = raw.trim()
        if (input.equals("read page", true) || input.equals("summarize page", true) ||
            input.equals("what is on this page", true)) return AuroraBrowserCommand.ReadPage
        clickPattern.matchEntire(input)?.let { match ->
            return match.groupValues[1].trim().takeIf { label -> label.isNotBlank() }?.let(AuroraBrowserCommand::Click)
        }
        fillPattern.matchEntire(input)?.let { match ->
            val field = match.groupValues[1].trim()
            val value = match.groupValues[2].trim()
            if (field.isNotBlank() && value.isNotBlank()) return AuroraBrowserCommand.Fill(field, value)
        }
        return null
    }
}
