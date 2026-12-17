package com.example.assistant

import java.io.File

/**
 * Adapter contract for Puter.js-backed speech.
 *
 * Puter uses a user-pays allowance. Implementations must fail closed unless they can
 * verify that the complete requested synthesis is covered by the user's unused free
 * monthly allowance. Purchased credits, paid plans, unknown rates, stale usage, and
 * uncertain estimates must never qualify as free.
 */
interface PuterVoiceProvider {
    fun isAuthenticated(): Boolean

    /**
     * Returns true only when this exact text can be synthesized without using purchased
     * credits or triggering a paid upgrade. Unknown or unprovable cost must return false.
     */
    suspend fun canSynthesizeWithoutPaidCredits(text: String): Boolean

    suspend fun synthesize(text: String): Result<File>
}

internal enum class AuroraVoiceProvider {
    KOKORO,
    PUTER,
    ANDROID
}

internal object AuroraVoiceRoutingPolicy {
    fun shouldUsePuterFallback(
        puterProviderReady: Boolean,
        puterConsentGranted: Boolean,
        puterFreeAllowanceVerified: Boolean
    ): Boolean = puterProviderReady && puterConsentGranted && puterFreeAllowanceVerified

    fun orderedProviders(
        kokoroInstalled: Boolean,
        puterProviderReady: Boolean,
        puterConsentGranted: Boolean,
        puterFreeAllowanceVerified: Boolean,
        androidAvailable: Boolean
    ): List<AuroraVoiceProvider> = buildList {
        if (kokoroInstalled) add(AuroraVoiceProvider.KOKORO)
        if (shouldUsePuterFallback(puterProviderReady, puterConsentGranted, puterFreeAllowanceVerified)) {
            add(AuroraVoiceProvider.PUTER)
        }
        if (androidAvailable) add(AuroraVoiceProvider.ANDROID)
    }
}
