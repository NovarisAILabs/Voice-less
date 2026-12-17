package com.example.assistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Captures exactly one frame after Android's system consent flow. The projection is
 * stopped immediately after the frame is saved; no recording or background monitoring.
 */
class ScreenCaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "screen_result_code"
        const val EXTRA_RESULT_DATA = "screen_result_data"
        const val ACTION_CAPTURE_COMPLETE = "com.example.aurora.SCREEN_CAPTURE_COMPLETE"
        const val EXTRA_FILE_PATH = "screen_file_path"
        const val EXTRA_ERROR = "screen_error"
        private const val CHANNEL_ID = "aurora_screen_capture"
        private const val NOTIFICATION_ID = 7341
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var workerHandler: Handler? = null
    private val finished = AtomicBoolean(false)
    private val frameReceived = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            finishWithError("Screen capture request was missing.")
            return START_NOT_STICKY
        }
        createNotificationChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("AURORA screen analysis")
            .setContentText("Capturing one approved screen frame…")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode == 0 || resultData == null) {
            finishWithError("Android did not provide screen-capture approval.")
            return START_NOT_STICKY
        }
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
            startOneFrameCapture()
        } catch (error: Exception) {
            finishWithError(error.message ?: "Could not start the approved screen capture.")
        }
        return START_NOT_STICKY
    }

    private fun startOneFrameCapture() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        val display = (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val density = metrics.densityDpi.coerceAtLeast(1)
        worker = HandlerThread("AuroraScreenCapture").also { it.start() }
        workerHandler = Handler(worker!!.looper)
        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader!!.setOnImageAvailableListener({ reader ->
            if (finished.get()) return@setOnImageAvailableListener
            val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                frameReceived.set(true)
                val plane = image.planes.firstOrNull() ?: throw IllegalStateException("Screen frame was empty.")
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = (rowStride - pixelStride * width).coerceAtLeast(0)
                val paddedWidth = width + rowPadding / pixelStride
                val padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                val bitmap = if (paddedWidth == width) padded else Bitmap.createBitmap(padded, 0, 0, width, height)
                if (bitmap !== padded) padded.recycle()
                val file = File(cacheDir, "aurora-screen-${System.currentTimeMillis()}.png")
                try {
                    FileOutputStream(file).use { output ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                            throw IllegalStateException("Could not save the captured screen frame.")
                        }
                    }
                } finally {
                    bitmap.recycle()
                }
                finishWithPath(file.absolutePath)
            } catch (error: Exception) {
                finishWithError(error.message ?: "Could not process the captured screen frame.")
            } finally {
                image.close()
            }
        }, workerHandler)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                if (!finished.get()) finishWithError("Screen capture was stopped by Android.")
            }
        }, workerHandler)
        virtualDisplay = projection?.createVirtualDisplay(
            "AuroraOneShotScreenCapture",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            workerHandler
        ) ?: throw IllegalStateException("Android could not create a screen capture session.")
        workerHandler?.postDelayed({
            if (!finished.get() && !frameReceived.get()) {
                finishWithError("No screen frame arrived. Please try again.")
            }
        }, 5000L)
    }

    private fun finishWithPath(path: String) {
        if (!finished.compareAndSet(false, true)) return
        sendCompletion(path, null)
        releaseCapture()
    }

    private fun finishWithError(message: String) {
        if (!finished.compareAndSet(false, true)) return
        sendCompletion(null, message)
        releaseCapture()
    }

    private fun sendCompletion(path: String?, error: String?) {
        val result = Intent(ACTION_CAPTURE_COMPLETE).setPackage(packageName)
        if (path != null) result.putExtra(EXTRA_FILE_PATH, path)
        if (error != null) result.putExtra(EXTRA_ERROR, error)
        sendBroadcast(result)
    }

    private fun releaseCapture() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { projection?.stop() }
        projection = null
        worker?.quitSafely()
        worker = null
        workerHandler = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Screen analysis",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Visible notice while AURORA captures one user-approved screen frame." }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        if (!finished.get()) {
            finished.set(true)
            releaseCapture()
        }
        super.onDestroy()
    }
}
