package com.example

import android.app.Application
import android.util.Log
import com.example.firebase.initializeFirebaseApp

/**
 * Runs before Activities, Services, and Android assistant overlay entry points.
 * Firebase-backed features are enabled only when this build includes valid
 * Google Services configuration; guest and Cloudflare gateway mode remain usable.
 */
class AuroraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashRecorder()

        val ready = runCatching { initializeFirebaseApp(this) }
            .onFailure { Log.w(TAG, "Firebase initialization failed; continuing in guest/gateway mode.", it) }
            .getOrDefault(false)
        if (ready) {
            Log.i(TAG, "Default FirebaseApp initialized.")
        } else {
            Log.w(TAG, "Firebase project config unavailable; starting in guest/gateway mode.")
        }
    }

    /**
     * Record a minimal local crash marker before delegating to Android's normal handler.
     * We intentionally store the exception class only, not user content or stack details.
     */
    private fun installCrashRecorder() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                getSharedPreferences(CRASH_PREFS, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_CRASH, throwable.javaClass.simpleName.ifBlank { "Unknown error" })
                    .commit()
            }.onFailure {
                Log.e(TAG, "Could not persist local crash marker.", it)
            }
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, throwable)
            } else {
                // Preserve the JVM/Android thread-group fallback if no default handler existed.
                thread.threadGroup?.uncaughtException(thread, throwable)
            }
        }
    }

    private companion object {
        const val TAG = "AuroraApplication"
        const val CRASH_PREFS = "aurora_crash_report"
        const val KEY_LAST_CRASH = "last_crash_message"
    }
}
