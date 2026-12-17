package com.example.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/**
 * Android System VoiceInteractionService allowing AURORA to be selected as the
 * device's Default Digital Assistant in Android Settings.
 */
class AuroraVoiceInteractionService : VoiceInteractionService()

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
        launchAuroraSystemOverlay(
            context = context,
            query = query
        )
        hide()
    }
}
