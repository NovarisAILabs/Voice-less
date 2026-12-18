package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "AppCheckInit"
private val appCheckInstalled = AtomicBoolean(false)

/**
 * Safely initializes FirebaseApp (if needed) and installs the build-type-specific
 * App Check provider once per process.
 *
 * @return true if FirebaseApp is initialized and ready for Auth/Firestore/AI calls.
 */
fun configureAppCheck(context: Context, intent: Intent?): Boolean {
    val appCtx = context.applicationContext
    val firebaseReady = try {
        if (FirebaseApp.getApps(appCtx).isEmpty()) {
            FirebaseApp.initializeApp(appCtx) != null
        } else {
            true
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize FirebaseApp", e)
        false
    }

    if (!firebaseReady) {
        return false
    }

    if (appCheckInstalled.compareAndSet(false, true)) {
        try {
            installPlatformAppCheckProvider(appCtx, intent)
        } catch (e: Exception) {
            // Allow retry on next Activity launch if transient failure occurs.
            appCheckInstalled.set(false)
            Log.e(TAG, "Failed to initialize Firebase App Check", e)
        }
    }
    return true
}
