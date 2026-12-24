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

/** Blocks browser automation that could help bypass age gates or access restricted services. */
internal fun isRestrictedBrowserTarget(target: String): Boolean {
    val value = target.lowercase()
    val restrictedTerms = listOf(
        "age verification", "verify age", "date of birth", "birthdate", "18+", "21+",
        "i am 18", "i am 21", "over 18", "over 21", "adult only",
        "alcohol", "casino", "gambling", "sportsbook", "betting", "vape", "nicotine",
        "porn", "adult content", "marijuana", "cannabis", "weed",
        "delete account", "close account", "remove account", "log out", "sign out",
        "place order", "add to cart", "purchase", "checkout", "pay now", "send message",
        "publish", "post now", "accept terms", "agree to terms", "submit form"
    )
    return Regex("""\\bage\\b|\\bdob\\b""", RegexOption.IGNORE_CASE).containsMatchIn(target) || restrictedTerms.any(value::contains)
}
