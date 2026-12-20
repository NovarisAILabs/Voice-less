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
        val ready = initializeFirebaseApp(this)
        if (ready) {
            Log.i(TAG, "Default FirebaseApp initialized.")
        } else {
            Log.w(TAG, "Firebase project config unavailable; starting in guest/gateway mode.")
        }
    }

    private companion object {
        const val TAG = "AuroraApplication"
    }
}
