package com.example.assistant

import java.io.File

/**
 * Adapter contract for Puter.js-backed speech.
 *
 * Android does not ship a native Puter SDK. An app-side adapter must provide the
 * authenticated Puter.js bridge and must return true from hasFreeAllowance() only
 * when it can positively verify free quota remains. If quota is unknown or exhausted,
 * the router will not call synthesize().
 */
interface PuterVoiceProvider {
    fun isAuthenticated(): Boolean
    suspend fun hasFreeAllowance(): Boolean
    suspend fun synthesize(text: String): Result<File>
}

internal enum class AuroraVoiceProvider {
    KOKORO,
    PUTER,
    ANDROID
}

internal object AuroraVoiceRoutingPolicy {
    fun orderedProviders(
        kokoroInstalled: Boolean,
        puterProviderReady: Boolean,
        puterConsentGranted: Boolean,
        puterFreeAllowanceVerified: Boolean,
        androidAvailable: Boolean
    ): List<AuroraVoiceProvider> = buildList {
        if (kokoroInstalled) add(AuroraVoiceProvider.KOKORO)
        if (puterProviderReady && puterConsentGranted && puterFreeAllowanceVerified) {
            add(AuroraVoiceProvider.PUTER)
        }
        if (androidAvailable) add(AuroraVoiceProvider.ANDROID)
    }
}
