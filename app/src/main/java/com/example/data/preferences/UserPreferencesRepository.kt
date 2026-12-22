package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.auroraDataStore: DataStore<Preferences> by preferencesDataStore(name = "aurora_settings")

data class UserSettings(
    val themeMode: String = "dark", // "dark", "light", "system"
    val themePreset: String = "aurora",
    val selectedProviderId: String = "gemini",
    val routingStrategy: String = "smart",
    val responseStyle: String = "balanced",
    val language: String = "en-US",
    val selectedVoice: String = "Nova",
    val speechSpeed: Float = 1.0f,
    val autoReadResponses: Boolean = true,
    val screenContextEnabled: Boolean = true,
    val wakeHapticsEnabled: Boolean = true,
    val overlayTheme: String = "Glassmorphic Dark",
    val savedMemoriesEnabled: Boolean = true,
    val largeTextEnabled: Boolean = false,
    val highContrastEnabled: Boolean = false,
    val quickOverlayNotificationEnabled: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val replyFontFamily: String = "instrument_sans",
    val replyTextSizeSp: Float = 16.0f,
    val replyTextColorKey: String = "default",
    val emojisEnabled: Boolean = true,
    val pinnedUtilityIds: Set<String> = DEFAULT_PINNED_UTILITY_IDS,
    val providerOrder: List<String> = emptyList(),
    val disabledProviderIds: Set<String> = emptySet()
) {
    companion object {
        val DEFAULT_PINNED_UTILITY_IDS = setOf(
            "util_weather",
            "util_earth_3d",
            "util_torch_device",
            "util_market_btc"
        )
    }
}

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val SELECTED_PROVIDER = stringPreferencesKey("selected_provider")
        val ROUTING_STRATEGY = stringPreferencesKey("routing_strategy")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val LANGUAGE = stringPreferencesKey("language")
        val SELECTED_VOICE = stringPreferencesKey("selected_voice")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val AUTO_READ = booleanPreferencesKey("auto_read")
        val SCREEN_CONTEXT = booleanPreferencesKey("screen_context")
        val WAKE_HAPTICS = booleanPreferencesKey("wake_haptics")
        val OVERLAY_THEME = stringPreferencesKey("overlay_theme")
        val SAVED_MEMORIES = booleanPreferencesKey("saved_memories")
        val LARGE_TEXT = booleanPreferencesKey("large_text")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val QUICK_OVERLAY_NOTIF = booleanPreferencesKey("quick_overlay_notif")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val REPLY_FONT_FAMILY = stringPreferencesKey("reply_font_family")
        val REPLY_TEXT_SIZE_SP = floatPreferencesKey("reply_text_size_sp")
        val REPLY_TEXT_COLOR_KEY = stringPreferencesKey("reply_text_color_key")
        val EMOJIS_ENABLED = booleanPreferencesKey("emojis_enabled")
        val PINNED_UTILITIES = stringSetPreferencesKey("pinned_utility_ids")
        val PROVIDER_ORDER = stringPreferencesKey("provider_order")
        val DISABLED_PROVIDERS = stringSetPreferencesKey("disabled_providers")
    }

    val settings: Flow<UserSettings> = context.auroraDataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[Keys.THEME_MODE] ?: "dark",
            themePreset = prefs[Keys.THEME_PRESET] ?: "aurora",
            selectedProviderId = prefs[Keys.SELECTED_PROVIDER] ?: "gemini",
            routingStrategy = prefs[Keys.ROUTING_STRATEGY] ?: "smart",
            responseStyle = prefs[Keys.RESPONSE_STYLE] ?: "balanced",
            language = prefs[Keys.LANGUAGE] ?: "en-US",
            selectedVoice = prefs[Keys.SELECTED_VOICE] ?: "Nova",
            speechSpeed = prefs[Keys.SPEECH_SPEED] ?: 1.0f,
            autoReadResponses = prefs[Keys.AUTO_READ] ?: true,
            screenContextEnabled = prefs[Keys.SCREEN_CONTEXT] ?: true,
            wakeHapticsEnabled = prefs[Keys.WAKE_HAPTICS] ?: true,
            overlayTheme = prefs[Keys.OVERLAY_THEME] ?: "Glassmorphic Dark",
            savedMemoriesEnabled = prefs[Keys.SAVED_MEMORIES] ?: true,
            largeTextEnabled = prefs[Keys.LARGE_TEXT] ?: false,
            highContrastEnabled = prefs[Keys.HIGH_CONTRAST] ?: false,
            quickOverlayNotificationEnabled = prefs[Keys.QUICK_OVERLAY_NOTIF] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            replyFontFamily = prefs[Keys.REPLY_FONT_FAMILY] ?: "instrument_sans",
            replyTextSizeSp = (prefs[Keys.REPLY_TEXT_SIZE_SP] ?: 16.0f).coerceIn(13f, 22f),
            replyTextColorKey = prefs[Keys.REPLY_TEXT_COLOR_KEY] ?: "default",
            emojisEnabled = prefs[Keys.EMOJIS_ENABLED] ?: true,
            pinnedUtilityIds = prefs[Keys.PINNED_UTILITIES] ?: UserSettings.DEFAULT_PINNED_UTILITY_IDS,
            providerOrder = prefs[Keys.PROVIDER_ORDER]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty(),
            disabledProviderIds = prefs[Keys.DISABLED_PROVIDERS].orEmpty()
        )
    }

    suspend fun setThemePreset(preset: String) {
        val allowed = setOf("aurora", "spring", "summer", "autumn", "winter", "sunrise", "daylight", "sunset", "midnight", "ocean", "forest", "cosmic", "neon", "amoled")
        context.auroraDataStore.edit { it[Keys.THEME_PRESET] = preset.takeIf(allowed::contains) ?: "aurora" }
    }

    suspend fun setThemeMode(mode: String) {
        context.auroraDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setSelectedProvider(providerId: String) {
        context.auroraDataStore.edit { it[Keys.SELECTED_PROVIDER] = providerId }
    }

    suspend fun setRoutingStrategy(strategy: String) {
        context.auroraDataStore.edit { it[Keys.ROUTING_STRATEGY] = strategy }
    }

    suspend fun setResponseStyle(style: String) {
        context.auroraDataStore.edit { it[Keys.RESPONSE_STYLE] = style }
    }

    suspend fun setLanguage(language: String) {
        context.auroraDataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setSelectedVoice(voice: String) {
        context.auroraDataStore.edit { it[Keys.SELECTED_VOICE] = voice }
    }

    suspend fun setSpeechSpeed(speed: Float) {
        context.auroraDataStore.edit { it[Keys.SPEECH_SPEED] = speed }
    }

    suspend fun setAutoReadResponses(enabled: Boolean) {
        context.auroraDataStore.edit { it[Keys.AUTO_READ] = enabled }
    }

    suspend fun setScreenContextEnabled(enabled: Boolean) {
        context.auroraDataStore.edit { it[Keys.SCREEN_CONTEXT] = enabled }
    }

    suspend fun setWakeHapticsEnabled(enabled: Boolean) {
        context.auroraDataStore.edit { it[Keys.WAKE_HAPTICS] = enabled }
    }

    suspend fun setOverlayTheme(theme: String) {
        context.auroraDataStore.edit { it[Keys.OVERLAY_THEME] = theme }
    }

    suspend fun setSavedMemoriesEnabled(enabled: Boolean) {
        context.auroraDataStore.edit { it[Keys.SAVED_MEMORIES] = enabled }
    }

    suspend fun setLargeTextEnabled(enabled: Boolean) {
        context.auroraDataStore.edit { it[Keys.LARGE_TEXT] = enabled }
    }

    suspend fun setHighContrastEnabled(enabled: Boolean) {
        context.auroraDataStore.edit { it[Keys.HIGH_CONTRAST] = enabled }
    }

    suspend fun setQuickOverlayNotificationEnabled(enabled: Boolean) {
        context.auroraDataStore.edit { it[Keys.QUICK_OVERLAY_NOTIF] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.auroraDataStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setReplyFontFamily(fontKey: String) {
        context.auroraDataStore.edit { it[Keys.REPLY_FONT_FAMILY] = fontKey }
    }

    suspend fun setReplyTextSizeSp(sizeSp: Float) {
        context.auroraDataStore.edit { it[Keys.REPLY_TEXT_SIZE_SP] = sizeSp.coerceIn(13f, 22f) }
    }

    suspend fun setReplyTextColorKey(colorKey: String) {
        context.auroraDataStore.edit { it[Keys.REPLY_TEXT_COLOR_KEY] = colorKey }
    }

    suspend fun setEmojisEnabled(enabled: Boolean) {
        context.auroraDataStore.edit { it[Keys.EMOJIS_ENABLED] = enabled }
    }

    suspend fun togglePinnedUtility(utilityId: String) {
        context.auroraDataStore.edit { prefs ->
            val current = (prefs[Keys.PINNED_UTILITIES] ?: UserSettings.DEFAULT_PINNED_UTILITY_IDS).toMutableSet()
            if (!current.add(utilityId)) {
                current.remove(utilityId)
            }
            prefs[Keys.PINNED_UTILITIES] = current
        }
    }

    suspend fun setUtilityPinned(utilityId: String, pinned: Boolean) {
        context.auroraDataStore.edit { prefs ->
            val current = (prefs[Keys.PINNED_UTILITIES] ?: UserSettings.DEFAULT_PINNED_UTILITY_IDS).toMutableSet()
            if (pinned) current.add(utilityId) else current.remove(utilityId)
            prefs[Keys.PINNED_UTILITIES] = current
        }
    }

    suspend fun setProviderOrder(order: List<String>) {
        context.auroraDataStore.edit { it[Keys.PROVIDER_ORDER] = order.joinToString(",") }
    }

    suspend fun setDisabledProviders(disabledIds: Set<String>) {
        context.auroraDataStore.edit { it[Keys.DISABLED_PROVIDERS] = disabledIds }
    }
}
