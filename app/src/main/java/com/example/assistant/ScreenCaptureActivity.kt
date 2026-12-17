package com.example.assistant

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Shows Android's system-owned screen-capture consent prompt. Once approved, the
 * foreground service captures one frame and stops; the underlying assistant activity
 * receives the package-scoped completion broadcast.
 */
class ScreenCaptureActivity : ComponentActivity() {
    companion object { const val EXTRA_CONTINUOUS = "aurora_live_view" }
    private val consentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            broadcastError("Screen capture was not approved.")
            finish()
            return@registerForActivityResult
        }
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
            putExtra(ScreenCaptureService.EXTRA_CONTINUOUS, intent.getBooleanExtra(EXTRA_CONTINUOUS, false))
        }
        try {
            ContextCompat.startForegroundService(this, serviceIntent)
            // Return to the assistant/underlying app before the first frame is captured.
            finish()
        } catch (error: Exception) {
            broadcastError(error.message ?: "Could not start screen capture.")
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            broadcastError("Android screen capture is unavailable on this device.")
            finish()
            return
        }
        consentLauncher.launch(manager.createScreenCaptureIntent())
    }

    private fun broadcastError(message: String) {
        sendBroadcast(
            Intent(ScreenCaptureService.ACTION_CAPTURE_COMPLETE)
                .setPackage(packageName)
                .putExtra(ScreenCaptureService.EXTRA_ERROR, message)
        )
    }
}
