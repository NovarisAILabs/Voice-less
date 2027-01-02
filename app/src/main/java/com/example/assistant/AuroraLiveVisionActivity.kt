package com.example.assistant

import android.Manifest
import androidx.activity.ComponentActivity
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * User-started live camera intelligence. Camera frames are analyzed on-device;
 * only the latest result is shown and nothing is uploaded or stored.
 */
class AuroraLiveVisionActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var statusView: TextView
    private lateinit var modeButton: Button
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val processing = AtomicBoolean(false)
    private val lastUpdate = AtomicLong(0L)
    @Volatile private var mode = MODE_QR
    private var cameraProvider: ProcessCameraProvider? = null
    private val barcodeScanner by lazy { BarcodeScanning.getClient() }
    private val textRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra(EXTRA_MODE)?.takeIf { it == MODE_OCR } ?: MODE_QR
        buildUi()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
        }
    }

    private fun buildUi() {
        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        statusView = TextView(this).apply {
            text = "Point the camera at a code."
            setTextColor(android.graphics.Color.WHITE)
            textSize = 16f
            setPadding(18, 14, 18, 14)
            setBackgroundColor(0xCC101827.toInt())
        }
        modeButton = Button(this).apply { setOnClickListener { toggleMode() } }
        val closeButton = Button(this).apply {
            text = "Close"
            setOnClickListener { finish() }
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(12, 8, 12, 8)
            addView(modeButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(closeButton)
        }
        val root = FrameLayout(this)
        root.addView(previewView)
        root.addView(statusView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        root.addView(controls, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(root)
        updateModeLabel()
    }

    private fun toggleMode() {
        mode = if (mode == MODE_QR) MODE_OCR else MODE_QR
        statusView.text = if (mode == MODE_QR) "Point the camera at a QR code or barcode." else "Point the camera at printed text."
        updateModeLabel()
    }

    private fun updateModeLabel() {
        modeButton.text = if (mode == MODE_QR) "Switch to text scan" else "Switch to QR scan"
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            runCatching {
                val provider = future.get()
                cameraProvider = provider
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(cameraExecutor) { proxy -> analyzeFrame(proxy) }
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }.onFailure { statusView.text = "Camera could not start: ${it.message ?: "unavailable"}" }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyzeFrame(proxy: androidx.camera.core.ImageProxy) {
        val mediaImage = proxy.image
        if (mediaImage == null || !processing.compareAndSet(false, true)) {
            proxy.close()
            return
        }
        val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
        val task = if (mode == MODE_QR) {
            barcodeScanner.process(image).addOnSuccessListener { codes ->
                val values = codes.mapNotNull { it.rawValue }.filter { it.isNotBlank() }.distinct()
                if (values.isNotEmpty()) publishResult("Detected code(s):\n" + values.take(8).joinToString("\n"))
            }
        } else {
            textRecognizer.process(image).addOnSuccessListener { result ->
                val value = result.text.trim()
                if (value.isNotBlank()) publishResult(value.take(1600))
            }
        }
        task.addOnCompleteListener {
            processing.set(false)
            proxy.close()
        }
    }

    private fun publishResult(value: String) {
        val now = System.currentTimeMillis()
        if (now - lastUpdate.getAndSet(now) < 1200L) return
        runOnUiThread { if (!isFinishing) statusView.text = value }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CAMERA && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else if (requestCode == REQUEST_CAMERA) {
            statusView.text = "Camera permission was not granted. You can still use image upload."
        }
    }

    override fun onDestroy() {
        cameraProvider?.unbindAll()
        cameraExecutor.shutdown()
        runCatching { barcodeScanner.close() }
        runCatching { textRecognizer.close() }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MODE = "aurora.live_vision.mode"
        const val MODE_QR = "qr"
        const val MODE_OCR = "ocr"
        private const val REQUEST_CAMERA = 7104
    }
}
