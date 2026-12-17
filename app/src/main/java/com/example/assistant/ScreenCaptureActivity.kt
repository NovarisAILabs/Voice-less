package com.example.assistant

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Launches Android's mandatory consent UI, then waits for a single-frame foreground
 * capture service result. The caller receives a private cache-file path, never raw pixels.
 */
class ScreenCaptureActivity : ComponentActivity() {
    private var receiverRegistered = false
    private var completed = false

    private val completionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (completed) return
            completed = true
            val path = intent?.getStringExtra(ScreenCaptureService.EXTRA_FILE_PATH)
            val error = intent?.getStringExtra(ScreenCaptureService.EXTRA_ERROR)
            val result = Intent().apply {
                if (!path.isNullOrBlank()) putExtra(ScreenCaptureService.EXTRA_FILE_PATH, path)
                if (!error.isNullOrBlank()) putExtra(ScreenCaptureService.EXTRA_ERROR, error)
            }
            setResult(if (!path.isNullOrBlank()) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
            finish()
        }
    }

    private val consentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            setResult(Activity.RESULT_CANCELED, Intent().putExtra(
                ScreenCaptureService.EXTRA_ERROR,
                "Screen capture was not approved."
            ))
            finish()
            return@registerForActivityResult
        }
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
        }
        try {
            ContextCompat.startForegroundService(this, serviceIntent)
        } catch (error: Exception) {
            setResult(Activity.RESULT_CANCELED, Intent().putExtra(
                ScreenCaptureService.EXTRA_ERROR,
                error.message ?: "Could not start screen capture."
            ))
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val filter = IntentFilter(ScreenCaptureService.ACTION_CAPTURE_COMPLETE)
        ContextCompat.registerReceiver(
            this,
            completionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            setResult(Activity.RESULT_CANCELED, Intent().putExtra(
                ScreenCaptureService.EXTRA_ERROR,
                "Android screen capture is unavailable on this device."
            ))
            finish()
            return
        }
        consentLauncher.launch(manager.createScreenCaptureIntent())
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(completionReceiver) }
            receiverRegistered = false
        }
        super.onDestroy()
    }
}
