package com.example.assistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream
import java.io.ByteArrayOutputStream
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

/**
 * User-consented Live View. Android's MediaProjection permission is required for every
 * session. Screen frames and eligible app-playback audio are sampled at a low rate, stored
 * briefly in app cache, and never uploaded until the user asks a question. The persistent
 * notification always exposes Stop.
 */
class ScreenCaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "screen_result_code"
        const val EXTRA_RESULT_DATA = "screen_result_data"
        const val EXTRA_CONTINUOUS = "screen_continuous"
        const val ACTION_FRAME_AVAILABLE = "com.example.aurora.SCREEN_FRAME_AVAILABLE"
        const val ACTION_CAPTURE_COMPLETE = "com.example.aurora.SCREEN_CAPTURE_COMPLETE"
        const val ACTION_AUDIO_AVAILABLE = "com.example.aurora.SCREEN_AUDIO_AVAILABLE"
        const val EXTRA_AUDIO_FILE_PATH = "screen_audio_file_path"
        const val ACTION_STOP = "com.example.aurora.STOP_SCREEN_SHARE"
        const val EXTRA_FILE_PATH = "screen_file_path"
        const val EXTRA_ERROR = "screen_error"
        const val EXTRA_SESSION_STOPPED = "screen_session_stopped"
        private const val CHANNEL_ID = "aurora_screen_capture"
        private const val NOTIFICATION_ID = 7341
        private const val FRAME_INTERVAL_MS = 2_000L
        private const val MAX_FRAME_DIMENSION = 1_280
        private const val AUDIO_SAMPLE_RATE = 16_000
        private const val AUDIO_CHUNK_BYTES = AUDIO_SAMPLE_RATE * 2 * 4
        private const val MAX_AUDIO_CHUNKS = 2
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var workerHandler: Handler? = null
    private val sessionEnded = AtomicBoolean(false)
    private val frameInFlight = AtomicBoolean(false)
    private var continuous = false
    private var lastFrameAt = 0L
    private val recentFrameFiles = ArrayDeque<File>()
    private val recentAudioFiles = ArrayDeque<File>()
    private var audioRecord: AudioRecord? = null
    private var audioThread: Thread? = null
    private val audioCaptureActive = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finishSession(null)
            return START_NOT_STICKY
        }
        if (intent == null) {
            finishSession("Screen sharing request was missing.")
            return START_NOT_STICKY
        }

        continuous = intent.getBooleanExtra(EXTRA_CONTINUOUS, false)
        createNotificationChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode == 0 || resultData == null) {
            finishSession("Android did not provide screen-sharing approval.")
            return START_NOT_STICKY
        }

        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
            startFrameStream()
            if (continuous) startPlaybackAudioCapture()
        } catch (error: Exception) {
            finishSession(error.message ?: "Could not start the approved screen-sharing session.")
        }
        return START_NOT_STICKY
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_view)
        .setContentTitle(if (continuous) "AURORA Live View is active" else "AURORA screen analysis")
        .setContentText(
            if (continuous) "Screen and eligible app audio may be shared. Tap Stop to end Live View."
            else "Capturing one approved screen frame…"
        )
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .addAction(
            android.R.drawable.ic_media_pause,
            "Stop sharing",
            PendingIntent.getService(
                this,
                7342,
                Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    private fun startFrameStream() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        val display = (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val density = metrics.densityDpi.coerceAtLeast(1)

        worker = HandlerThread("AuroraLiveScreenFrames").also { it.start() }
        workerHandler = Handler(worker!!.looper)
        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        imageReader!!.setOnImageAvailableListener({ reader ->
            if (sessionEnded.get()) return@setOnImageAvailableListener
            val image = runCatching { reader.acquireLatestImage() }.getOrNull()
                ?: return@setOnImageAvailableListener
            val now = SystemClock.elapsedRealtime()
            if (!frameInFlight.compareAndSet(false, true)) {
                image.close()
                return@setOnImageAvailableListener
            }
            try {
                if (continuous && now - lastFrameAt < FRAME_INTERVAL_MS) return@setOnImageAvailableListener
                val plane = image.planes.firstOrNull()
                    ?: throw IllegalStateException("Screen frame was empty.")
                val pixelStride = plane.pixelStride
                val rowPadding = (plane.rowStride - pixelStride * width).coerceAtLeast(0)
                val paddedWidth = width + rowPadding / pixelStride
                val padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                val cropped = if (paddedWidth == width) padded else Bitmap.createBitmap(padded, 0, 0, width, height)
                if (cropped !== padded) padded.recycle()

                val scale = minOf(1f, MAX_FRAME_DIMENSION.toFloat() / maxOf(cropped.width, cropped.height))
                val frame = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        cropped,
                        (cropped.width * scale).toInt().coerceAtLeast(1),
                        (cropped.height * scale).toInt().coerceAtLeast(1),
                        true
                    ).also { if (it !== cropped) cropped.recycle() }
                } else cropped

                val file = File(cacheDir, "aurora-live-${SystemClock.elapsedRealtime()}.jpg")
                try {
                    FileOutputStream(file).use { output ->
                        if (!frame.compress(Bitmap.CompressFormat.JPEG, 82, output)) {
                            throw IllegalStateException("Could not save the live screen frame.")
                        }
                    }
                } finally {
                    frame.recycle()
                }
                lastFrameAt = now
                recentFrameFiles.addLast(file)
                while (recentFrameFiles.size > 3) {
                    runCatching { recentFrameFiles.removeFirst().delete() }
                }
                sendBroadcast(
                    Intent(ACTION_FRAME_AVAILABLE)
                        .setPackage(packageName)
                        .putExtra(EXTRA_FILE_PATH, file.absolutePath)
                )
                if (!continuous) finishSession(null)
            } catch (error: Exception) {
                if (!continuous) finishSession(error.message ?: "Could not process the captured screen frame.")
            } finally {
                image.close()
                frameInFlight.set(false)
            }
        }, workerHandler)

        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                if (!sessionEnded.get()) finishSession("Android stopped screen sharing.")
            }
        }, workerHandler)

        virtualDisplay = projection?.createVirtualDisplay(
            "AuroraLiveScreenView",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            workerHandler
        ) ?: throw IllegalStateException("Android could not create the screen-sharing session.")

        workerHandler?.postDelayed({
            if (!sessionEnded.get() && lastFrameAt == 0L) {
                finishSession("No screen frame arrived. Please try starting Live View again.")
            }
        }, 10_000L)
    }

    /**
     * Captures only eligible app playback (never the microphone). Android 10+ requires
     * MediaProjection approval and RECORD_AUDIO permission; source apps can opt out.
     * Audio stays in private cache and is only sent for analysis after a user question.
     */
    private fun startPlaybackAudioCapture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val activeProjection = projection ?: return
        try {
            val config = AudioPlaybackCaptureConfiguration.Builder(activeProjection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(AUDIO_SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()
            val minBuffer = AudioRecord.getMinBufferSize(
                AUDIO_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(minBuffer, 8_192)
            val recorder = AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .setAudioPlaybackCaptureConfig(config)
                .build()
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return
            }
            audioRecord = recorder
            recorder.startRecording()
            audioCaptureActive.set(true)
            audioThread = Thread({
                val buffer = ByteArray(4_096)
                val chunk = ByteArrayOutputStream(AUDIO_CHUNK_BYTES)
                while (audioCaptureActive.get() && !sessionEnded.get()) {
                    val remaining = AUDIO_CHUNK_BYTES - chunk.size()
                    val count = runCatching {
                        recorder.read(buffer, 0, minOf(buffer.size, remaining), AudioRecord.READ_BLOCKING)
                    }.getOrDefault(AudioRecord.ERROR_INVALID_OPERATION)
                    if (count > 0) {
                        chunk.write(buffer, 0, count)
                        if (chunk.size() >= AUDIO_CHUNK_BYTES) {
                            publishAudioChunk(chunk.toByteArray())
                            chunk.reset()
                        }
                    } else {
                        try { Thread.sleep(30) } catch (_: InterruptedException) { break }
                        if (count == AudioRecord.ERROR_DEAD_OBJECT) break
                    }
                }
                // Keep the final short chunk only when it contains enough signal to be useful.
                if (chunk.size() >= AUDIO_SAMPLE_RATE * 2) publishAudioChunk(chunk.toByteArray())
            }, "AuroraPlaybackAudio").apply {
                isDaemon = true
                start()
            }
        } catch (_: SecurityException) {
            runCatching { audioRecord?.release() }
            audioRecord = null
            // Screen visuals remain available if Android audio capture permission is absent.
        } catch (_: Exception) {
            runCatching { audioRecord?.release() }
            audioRecord = null
            // Some devices or source apps do not support playback capture.
        }
    }

    private fun publishAudioChunk(pcm: ByteArray) {
        if (sessionEnded.get() || pcm.isEmpty()) return
        val file = File(cacheDir, "aurora-live-audio-${SystemClock.elapsedRealtime()}.wav")
        try {
            FileOutputStream(file).use { output ->
                output.write(createWavHeader(pcm.size))
                output.write(pcm)
            }
            recentAudioFiles.addLast(file)
            while (recentAudioFiles.size > MAX_AUDIO_CHUNKS) {
                runCatching { recentAudioFiles.removeFirst().delete() }
            }
            sendBroadcast(
                Intent(ACTION_AUDIO_AVAILABLE)
                    .setPackage(packageName)
                    .putExtra(EXTRA_AUDIO_FILE_PATH, file.absolutePath)
            )
        } catch (_: Exception) {
            file.delete()
        }
    }

    private fun createWavHeader(dataLength: Int): ByteArray {
        val header = ByteArray(44)
        fun ascii(offset: Int, value: String) {
            value.forEachIndexed { index, char -> header[offset + index] = char.code.toByte() }
        }
        fun int16(offset: Int, value: Int) {
            header[offset] = value.toByte()
            header[offset + 1] = (value shr 8).toByte()
        }
        fun int32(offset: Int, value: Int) {
            repeat(4) { index -> header[offset + index] = (value shr (8 * index)).toByte() }
        }
        ascii(0, "RIFF"); int32(4, 36 + dataLength); ascii(8, "WAVE")
        ascii(12, "fmt "); int32(16, 16); int16(20, 1); int16(22, 1)
        int32(24, AUDIO_SAMPLE_RATE); int32(28, AUDIO_SAMPLE_RATE * 2)
        int16(32, 2); int16(34, 16); ascii(36, "data"); int32(40, dataLength)
        return header
    }

    private fun finishSession(error: String?) {
        if (!sessionEnded.compareAndSet(false, true)) return
        val completion = Intent(ACTION_CAPTURE_COMPLETE)
            .setPackage(packageName)
            .putExtra(EXTRA_SESSION_STOPPED, true)
        if (!error.isNullOrBlank()) completion.putExtra(EXTRA_ERROR, error)
        sendBroadcast(completion)
        releaseCapture()
    }

    private fun releaseCapture() {
        audioCaptureActive.set(false)
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        audioThread?.interrupt()
        audioThread = null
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
        while (recentFrameFiles.isNotEmpty()) {
            runCatching { recentFrameFiles.removeFirst().delete() }
        }
        while (recentAudioFiles.isNotEmpty()) {
            runCatching { recentAudioFiles.removeFirst().delete() }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AURORA Live View",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible notification while the user-approved screen-sharing session is active."
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        if (!sessionEnded.get()) {
            sessionEnded.set(true)
            releaseCapture()
        }
        super.onDestroy()
    }
}
