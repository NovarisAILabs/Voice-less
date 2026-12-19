package com.example.data.ai

import java.util.Locale

/**
 * Builds route labels only from estimates supplied for the selected transport mode.
 * Driving values must never be reused as flight or transit estimates.
 */
internal object RouteSummaryPolicy {
    fun summarize(mode: String, distance: String, eta: String): String {
        return when (mode.trim().lowercase(Locale.US)) {
            "drive" -> listOf(distance.trim(), eta.trim())
                .filter(String::isNotEmpty)
                .joinToString(" · ")
                .ifEmpty { "Live route estimate unavailable" }
            "flight" -> "Flight estimate unavailable"
            "transit" -> "Transit estimate unavailable"
            else -> "Live route estimate unavailable"
        }
    }
}
