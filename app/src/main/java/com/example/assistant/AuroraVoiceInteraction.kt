package com.example.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.util.Log

private const val TAG = "AuroraAssistService"

/**
 * Android System VoiceInteractionService allowing AURORA to be selected as the
 * device's Default Digital Assistant in Android Settings.
 */
class AuroraVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        Log.i(TAG, "AuroraVoiceInteractionService ready as default assistant.")
    }
}

class AuroraVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return AuroraVoiceInteractionSession(this)
    }
}

class AuroraVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val query = args?.getString(android.app.SearchManager.QUERY)
            ?: args?.getString(Intent.EXTRA_TEXT)
        val launched = runCatching {
            val intent = Intent(context, AssistOverlayActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
                if (!query.isNullOrBlank()) {
                    putExtra(android.app.SearchManager.QUERY, query)
                }
            }
            startAssistantActivity(intent)
        }.isSuccess

        if (!launched) {
            // Fallback to context.startActivity if startAssistantActivity is unavailable on device
            runCatching {
                launchAuroraSystemOverlay(context = context, query = query)
            }.onFailure { err ->
                Log.e(TAG, "Failed to launch AURORA assist overlay from session", err)
            }
        }
        hide()
    }
}
