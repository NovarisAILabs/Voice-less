package com.example.assistant

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.provider.ContactsContract
import android.webkit.JavascriptInterface

class AuroraAndroidBridge(private val context: Context) {
    @JavascriptInterface
    fun setTorch(turnOn: Boolean): Boolean {
        return try {
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList.firstOrNull() ?: return false
            camManager.setTorchMode(cameraId, turnOn)
            true
        } catch (e: Exception) {
            false
        }
    }

    @JavascriptInterface
    fun launchApp(appName: String): Boolean {
        val pm = context.packageManager
        val target = appName.lowercase().trim()
        val apps = pm.getInstalledApplications(0)
        for (app in apps) {
            val label = pm.getApplicationLabel(app).toString().lowercase()
            if (label.contains(target)) {
                val launchIntent = pm.getLaunchIntentForPackage(app.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    return true
                }
            }
        }
        return false
    }

    @JavascriptInterface
    fun findContact(contactName: String): String {
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0) ?: ""
                val number = cursor.getString(1) ?: ""
                if (name.lowercase().contains(contactName.lowercase().trim())) {
                    return number.replace("\\s+".toRegex(), "")
                }
            }
        }
        return ""
    }
}
