package com.example.data.engines

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.os.ParcelFileDescriptor
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.example.assistant.DeviceActionController
import com.example.data.ai.AiRepository
import com.example.data.realtime.RealTimeCardDataRepository
import com.example.data.search.RealSearchAndMapRepository
import com.example.data.weather.WeatherRepository
import com.example.domain.model.DeviceTelemetryState
import com.example.domain.model.SlideItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

/**
 * Engine-only capability facade. It deliberately contains no UI code.
 * Existing repositories remain the source of truth for weather, search, routing,
 * markets, AI and device actions; this class gives native callers one stable entry point.
 */
enum class AuroraEngineId {
    NEURAL_VOICE, LIVE_CONVERSATION, VISION, DOCUMENT_INTELLIGENCE, SCREEN_INTELLIGENCE,
    IMAGE_GENERATION, AUDIO_OVERVIEW, PRESENTATION, INTENT_ROUTER, DEEP_RESEARCH,
    APP_EXECUTION, CONTACT_EXECUTION, ALARM_TIMER, REMINDERS, WEATHER, NAVIGATION,
    MARKET_DATA, CALCULATOR, TRANSLATION, LEARNING, QR_BARCODE, DEVICE_CONTROL
}

enum class EngineState { READY, PARTIAL, REQUIRES_PERMISSION, REQUIRES_PROVIDER, NOT_IMPLEMENTED }

data class EngineCapability(
    val id: AuroraEngineId,
    val label: String,
    val state: EngineState,
    val detail: String
)

data class EngineResult(
    val success: Boolean,
    val text: String,
    val payload: Any? = null
)

data class IntentRoute(val engine: AuroraEngineId, val confidence: Float, val reason: String)

data class FlashcardReviewState(
    val cardId: String,
    val repetitions: Int,
    val intervalDays: Int,
    val easeFactor: Double,
    val dueAtMillis: Long
)

data class FlashcardReviewSummary(
    val totalCards: Int,
    val dueCards: Int,
    val nextDueAtMillis: Long?
)

/**
 * No hidden permissions are requested and no screen is changed by this service.
 * Sensitive actions use Android's explicit user-facing intents or existing controller.
 */
class AuroraEngineSuite(
    context: Context,
    private val ai: AiRepository,
    private val weather: WeatherRepository,
    private val search: RealSearchAndMapRepository,
    private val realtime: RealTimeCardDataRepository,
    private val device: DeviceActionController
) {
    private val appContext = context.applicationContext

    val capabilities: List<EngineCapability> = listOf(
        EngineCapability(AuroraEngineId.NEURAL_VOICE, "Neural voice", EngineState.PARTIAL, "Current Android SpeechRecognizer and TextToSpeech path; neural ONNX voice model is not bundled."),
        EngineCapability(AuroraEngineId.LIVE_CONVERSATION, "Live conversation", EngineState.PARTIAL, "Streaming AI and speech components exist; true full-duplex VAD/barge-in is not yet wired."),
        EngineCapability(AuroraEngineId.VISION, "Vision", EngineState.PARTIAL, "Local image understanding supports text OCR and QR/barcode decoding on supplied bitmaps; live CameraX capture and multimodal provider analysis are not wired."),
        EngineCapability(AuroraEngineId.DOCUMENT_INTELLIGENCE, "Document intelligence", EngineState.PARTIAL, "TXT, CSV, DOCX and XLSX cell extraction plus PDF page OCR; XLSX formulas are reported with cached values when present."),
        EngineCapability(AuroraEngineId.SCREEN_INTELLIGENCE, "Screen intelligence", EngineState.NOT_IMPLEMENTED, "MediaProjection capture and frame analysis are not implemented; Android will also require explicit user approval."),
        EngineCapability(AuroraEngineId.IMAGE_GENERATION, "Image generation", EngineState.REQUIRES_PROVIDER, "Needs a configured image provider and image-byte handling."),
        EngineCapability(AuroraEngineId.AUDIO_OVERVIEW, "Audio overview", EngineState.PARTIAL, "Android TTS can export a spoken audio file; two-speaker dialogue generation and podcast-style mixing are not yet wired."),
        EngineCapability(AuroraEngineId.PRESENTATION, "Presentation", EngineState.PARTIAL, "AI slide outlines can be exported as a paginated PDF; editable PPTX export is not yet wired."),
        EngineCapability(AuroraEngineId.INTENT_ROUTER, "Intent router", EngineState.READY, "Local deterministic intent classification is available."),
        EngineCapability(AuroraEngineId.DEEP_RESEARCH, "Deep research", EngineState.PARTIAL, "Existing web search plus AI synthesis; crawling and source verification are limited."),
        EngineCapability(AuroraEngineId.APP_EXECUTION, "App execution", EngineState.PARTIAL, "Launches a curated set of common apps by name or a supplied Android package ID."),
        EngineCapability(AuroraEngineId.CONTACT_EXECUTION, "Contact execution", EngineState.PARTIAL, "Opens Android system contact picker; user selects the contact."),
        EngineCapability(AuroraEngineId.ALARM_TIMER, "Alarm and timer", EngineState.READY, "Uses Android Clock intents; the Clock app owns the scheduled alarm/timer."),
        EngineCapability(AuroraEngineId.REMINDERS, "Reminders", EngineState.PARTIAL, "Local scheduled notifications are persisted and restored after reboot; Android 13+ notification permission must be granted for visible alerts."),
        EngineCapability(AuroraEngineId.WEATHER, "Weather", EngineState.READY, "Live Open-Meteo weather and city geocoding."),
        EngineCapability(AuroraEngineId.NAVIGATION, "Navigation", EngineState.PARTIAL, "OSRM route planning exists; turn-by-turn background navigation and live GPS are not wired."),
        EngineCapability(AuroraEngineId.MARKET_DATA, "Market data", EngineState.PARTIAL, "Existing crypto/equity/FX quote retrieval depends on public endpoints and their availability."),
        EngineCapability(AuroraEngineId.CALCULATOR, "Calculator", EngineState.READY, "Offline arithmetic parser; no eval or arbitrary code execution."),
        EngineCapability(AuroraEngineId.TRANSLATION, "Translation", EngineState.PARTIAL, "Can route translation prompts through the configured AI repository."),
        EngineCapability(AuroraEngineId.LEARNING, "Learning", EngineState.PARTIAL, "Flashcard generation exists with persistent local SM-2 spaced-repetition scheduling; deck UI integration is not wired."),
        EngineCapability(AuroraEngineId.QR_BARCODE, "QR and barcode", EngineState.PARTIAL, "ML Kit decodes QR codes and barcodes from supplied bitmaps; live camera scanning is not wired."),
        EngineCapability(AuroraEngineId.DEVICE_CONTROL, "Device control", EngineState.PARTIAL, "Existing Android controller supports permitted device actions and settings panels.")
    )

    fun routeIntent(text: String): IntentRoute {
        val q = text.lowercase(Locale.ROOT)
        fun match(id: AuroraEngineId, terms: List<String>, reason: String) =
            if (terms.any(q::contains)) IntentRoute(id, 0.92f, reason) else null
        return listOfNotNull(
            match(AuroraEngineId.WEATHER, listOf("weather", "temperature", "forecast"), "Weather query"),
            match(AuroraEngineId.NAVIGATION, listOf("directions", "navigate", "route to", "how do i get"), "Route query"),
            match(AuroraEngineId.MARKET_DATA, listOf("stock", "share price", "bitcoin", "crypto", "exchange rate"), "Market query"),
            match(AuroraEngineId.CALCULATOR, listOf("calculate", "compute", "what is ", "plus", "minus", "multiplied"), "Calculation query"),
            match(AuroraEngineId.TRANSLATION, listOf("translate", "in french", "in yoruba", "in hausa", "in igbo"), "Translation query"),
            match(AuroraEngineId.DEEP_RESEARCH, listOf("research", "sources", "latest on", "compare studies"), "Research query"),
            match(AuroraEngineId.LEARNING, listOf("flashcard", "quiz me", "test me", "study"), "Learning query"),
            match(AuroraEngineId.APP_EXECUTION, listOf("open app", "launch app", "open youtube", "open whatsapp"), "App launch request"),
            match(AuroraEngineId.ALARM_TIMER, listOf("set alarm", "set timer", "wake me"), "Clock action")
        ).maxByOrNull { it.confidence } ?: IntentRoute(AuroraEngineId.LIVE_CONVERSATION, 0.55f, "Default conversational route")
    }

    suspend fun weather(city: String): EngineResult {
        val data = weather.fetchCityWeather(city)
        return EngineResult(data.isLive, if (data.isLive) "Live weather retrieved." else "Weather provider unavailable; showing fallback data.", data)
    }

    suspend fun search(query: String) = EngineResult(
        true, "Search completed", search.searchWeb(query, 8)
    )

    suspend fun route(origin: String, destination: String): EngineResult {
        val result = search.fetchLiveRoute(origin, destination)
        return if (result != null) EngineResult(true, "Route calculated", result)
        else EngineResult(false, "A route could not be found for those locations.")
    }

    suspend fun market(symbol: String): EngineResult {
        val quote = realtime.fetchLiveMarketQuote(symbol)
        return EngineResult(quote.isLive, if (quote.isLive) "Live market quote retrieved." else "Market feed unavailable.", quote)
    }

    fun calculate(expression: String): EngineResult = runCatching {
        val value = SafeArithmetic.evaluate(expression)
        EngineResult(true, value.toPlainString(), value)
    }.getOrElse { EngineResult(false, it.message ?: "Invalid arithmetic expression.") }

    fun launchApp(appName: String): EngineResult {
        val knownPackages = mapOf(
            "youtube" to "com.google.android.youtube", "chrome" to "com.android.chrome",
            "maps" to "com.google.android.apps.maps", "google maps" to "com.google.android.apps.maps",
            "gmail" to "com.google.android.gm", "spotify" to "com.spotify.music",
            "whatsapp" to "com.whatsapp", "calculator" to "com.google.android.calculator",
            "clock" to "com.google.android.deskclock", "calendar" to "com.google.android.calendar",
            "contacts" to "com.google.android.contacts", "messages" to "com.google.android.apps.messaging",
            "photos" to "com.google.android.apps.photos", "play store" to "com.android.vending"
        )
        val packageName = knownPackages[appName.trim().lowercase(Locale.ROOT)] ?: appName.trim()
        val intent = appContext.packageManager.getLaunchIntentForPackage(packageName)
            ?: return EngineResult(false, "App is not installed or its package name is unavailable.")
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            EngineResult(true, "App launch requested.")
        }.getOrElse { EngineResult(false, "Android could not launch that app: ${it.message}") }
    }

    fun createAlarm(hour: Int, minute: Int, label: String = "AURORA alarm"): EngineResult {
        if (hour !in 0..23 || minute !in 0..59) return EngineResult(false, "Use a valid 24-hour time.")
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (intent.resolveActivity(appContext.packageManager) == null) EngineResult(false, "No Clock app can handle alarms.")
            else { appContext.startActivity(intent); EngineResult(true, "Clock opened with the alarm details. Confirm it in Clock.") }
        }.getOrElse { EngineResult(false, "Could not open Clock: ${it.message}") }
    }


    fun pickContact(): EngineResult {
        val intent = Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (intent.resolveActivity(appContext.packageManager) == null) EngineResult(false, "No contacts app is available.")
            else { appContext.startActivity(intent); EngineResult(true, "Contact picker opened. Select a contact to continue.") }
        }.getOrElse { EngineResult(false, "Could not open contacts: " + it.message) }
    }

    fun openNavigation(destination: String): EngineResult {
        if (destination.isBlank()) return EngineResult(false, "A destination is required.")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(destination))).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (intent.resolveActivity(appContext.packageManager) == null) EngineResult(false, "No navigation app is available.")
            else { appContext.startActivity(intent); EngineResult(true, "Navigation opened for " + destination + ".") }
        }.getOrElse { EngineResult(false, "Could not open navigation: " + it.message) }
    }

    fun createTimer(seconds: Int, label: String = "AURORA timer"): EngineResult {
        if (seconds !in 1..86400) return EngineResult(false, "Timer must be between 1 second and 24 hours.")
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (intent.resolveActivity(appContext.packageManager) == null) EngineResult(false, "No Clock app can handle timers.")
            else { appContext.startActivity(intent); EngineResult(true, "Clock opened with timer details. Confirm it in Clock.") }
        }.getOrElse { EngineResult(false, "Could not open Clock: " + it.message) }
    }


    suspend fun extractDocument(uri: Uri, displayName: String): EngineResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val mime = appContext.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
                val name = displayName.lowercase(Locale.ROOT)
                val extracted = appContext.contentResolver.openInputStream(uri)?.use { input ->
                    when {
                        name.endsWith(".docx") || mime.contains("wordprocessingml") -> {
                            val xml = ZipInputStream(input).use { zip ->
                                var documentXml = ""
                                while (true) {
                                    val entry = zip.nextEntry ?: break
                                    if (entry.name == "word/document.xml") {
                                        documentXml = readZipEntryLimited(zip, 15 * 1024 * 1024)
                                        break
                                    }
                                }
                                documentXml
                            }
                            require(xml.isNotBlank()) { "DOCX document.xml was not found." }
                            val factory = DocumentBuilderFactory.newInstance().apply {
                                isNamespaceAware = true
                                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                                setFeature("http://xml.org/sax/features/external-general-entities", false)
                                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                                isXIncludeAware = false
                                isExpandEntityReferences = false
                            }
                            val document = factory.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(xml)))
                            val nodes = document.getElementsByTagNameNS("*", "t")
                            (0 until nodes.length).joinToString(" ") { nodes.item(it).textContent }
                        }
                        name.endsWith(".xlsx") || mime.contains("spreadsheetml") ->
                            extractXlsx(input)
                        name.endsWith(".txt") || name.endsWith(".csv") || mime.startsWith("text/") ->
                            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
                        else -> throw IllegalArgumentException("Supported local formats: TXT, CSV, DOCX and XLSX. Use PDF OCR for PDF files.")
                    }
                } ?: throw IllegalArgumentException("Could not open the selected document.")
                EngineResult(true, "Extracted " + extracted.length + " characters.", extracted.take(200000))
            }.getOrElse { EngineResult(false, it.message ?: "Document extraction failed.") }
        }


    private fun readZipEntryLimitedBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "The selected document contains an oversized archive entry." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    /** Reads a ZIP entry with a hard expansion limit. */
    private fun readZipEntryLimited(input: java.io.InputStream, maxBytes: Int): String {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "The selected document contains an oversized archive entry." }
            output.write(buffer, 0, count)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    /** Reads workbook cells, shared strings, inline strings, formulas and cached formula values. */
    private fun extractXlsx(input: java.io.InputStream): String {
        val entries = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && (
                    entry.name == "xl/sharedStrings.xml" ||
                    entry.name.matches(Regex("xl/worksheets/sheet\\d+\\.xml"))
                )) {
                    val bytes = readZipEntryLimitedBytes(zip, 15 * 1024 * 1024)
                    totalBytes += bytes.size
                    require(totalBytes <= 40 * 1024 * 1024) {
                        "The workbook's extracted XML exceeds the 40 MB safety limit."
                    }
                    entries[entry.name] = bytes
                }
                zip.closeEntry()
            }
        }
        require(entries.keys.any { it.startsWith("xl/worksheets/sheet") }) {
            "No worksheet XML was found in this XLSX file."
        }
        fun parseXml(bytes: ByteArray): org.w3c.dom.Document {
            val factory = DocumentBuilderFactory.newInstance().apply {
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                isXIncludeAware = false
                isExpandEntityReferences = false
            }
            return factory.newDocumentBuilder().parse(
                org.xml.sax.InputSource(java.io.ByteArrayInputStream(bytes))
            )
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { bytes ->
            val nodes = parseXml(bytes).getElementsByTagNameNS("*", "si")
            (0 until nodes.length).map { index ->
                val textNodes = (nodes.item(index) as org.w3c.dom.Element)
                    .getElementsByTagNameNS("*", "t")
                (0 until textNodes.length).joinToString("") { textNodes.item(it).textContent }
            }
        }.orEmpty()
        val output = StringBuilder()
        entries.filterKeys { it.matches(Regex("xl/worksheets/sheet\\d+\\.xml")) }
            .toSortedMap().forEach { (sheetPath, bytes) ->
                val sheetNumber = Regex("sheet(\\d+)").find(sheetPath)?.groupValues?.get(1) ?: "?"
                output.append("[Sheet ").append(sheetNumber).append("]\n")
                val rows = parseXml(bytes).getElementsByTagNameNS("*", "row")
                for (rowIndex in 0 until rows.length) {
                    val cells = (rows.item(rowIndex) as org.w3c.dom.Element)
                        .getElementsByTagNameNS("*", "c")
                    val rowValues = mutableListOf<String>()
                    for (cellIndex in 0 until cells.length) {
                        val cell = cells.item(cellIndex) as org.w3c.dom.Element
                        val type = cell.getAttribute("t")
                        val valueNode = cell.getElementsByTagNameNS("*", "v").item(0)
                        val raw = valueNode?.textContent.orEmpty()
                        val value = when (type) {
                            "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                            "inlineStr" -> {
                                val textNodes = cell.getElementsByTagNameNS("*", "t")
                                (0 until textNodes.length).joinToString("") { textNodes.item(it).textContent }
                            }
                            else -> raw
                        }
                        val formula = cell.getElementsByTagNameNS("*", "f").item(0)?.textContent
                        if (value.isNotBlank() || !formula.isNullOrBlank()) {
                            rowValues += cell.getAttribute("r") + "=" + value +
                                if (!formula.isNullOrBlank()) " [formula: =$formula]" else ""
                        }
                    }
                    if (rowValues.isNotEmpty()) output.append(rowValues.joinToString(" | ")).append('\n')
                }
            }
        return output.toString().take(200000)
    }

    fun scheduleReminder(id: Int, title: String, message: String, atMillis: Long): EngineResult {
        if (title.isBlank()) return EngineResult(false, "A reminder title is required.")
        val scheduled = AuroraReminderReceiver.schedule(appContext, id, title, message, atMillis)
        return if (scheduled) EngineResult(true, "Reminder scheduled.")
        else EngineResult(false, "Reminder could not be scheduled. Check that its time is in the future.")
    }

    fun cancelReminder(id: Int): EngineResult =
        if (AuroraReminderReceiver.cancel(appContext, id)) EngineResult(true, "Reminder cancelled.")
        else EngineResult(false, "No matching pending reminder was found.")


    suspend fun scanBarcodes(bitmap: Bitmap): EngineResult = suspendCancellableCoroutine { continuation ->
        val scanner = BarcodeScanning.getClient()
        val closed = AtomicBoolean(false)
        fun closeScanner() {
            if (closed.compareAndSet(false, true)) scanner.close()
        }
        scanner.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { results ->
                val values = results.mapNotNull { it.rawValue }.filter { it.isNotBlank() }
                if (continuation.isActive) {
                    continuation.resume(
                        if (values.isEmpty()) EngineResult(false, "No QR code or barcode was detected.")
                        else EngineResult(true, "Detected ${values.size} code(s).", values)
                    )
                }
                closeScanner()
            }
            .addOnFailureListener { error ->
                if (continuation.isActive) continuation.resume(EngineResult(false, error.message ?: "Barcode scan failed."))
                closeScanner()
            }
        continuation.invokeOnCancellation { closeScanner() }
    }

    suspend fun extractPdfText(uri: Uri, maxPages: Int = 20): EngineResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val descriptor = appContext.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IllegalArgumentException("Could not open the PDF.")
                descriptor.use { parcel ->
                    PdfRenderer(parcel).use { renderer ->
                        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        try {
                            val output = StringBuilder()
                            val pageLimit = minOf(renderer.pageCount, maxPages.coerceIn(1, 50))
                            for (index in 0 until pageLimit) {
                                renderer.openPage(index).use { page ->
                                    val bitmap = Bitmap.createBitmap(
                                        (page.width * 1.5f).toInt().coerceAtLeast(1),
                                        (page.height * 1.5f).toInt().coerceAtLeast(1),
                                        Bitmap.Config.ARGB_8888
                                    )
                                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    val image = InputImage.fromBitmap(bitmap, 0)
                                    val text = suspendCancellableCoroutine<String> { continuation ->
                                        recognizer.process(image)
                                            .addOnSuccessListener { if (continuation.isActive) continuation.resume(it.text) }
                                            .addOnFailureListener { if (continuation.isActive) continuation.resume("") }
                                    }
                                    output.append("\n\n[Page ").append(index + 1).append("]\n").append(text)
                                    bitmap.recycle()
                                }
                            }
                            EngineResult(true, "OCR processed $pageLimit of ${renderer.pageCount} PDF page(s).", output.toString().take(200000))
                        } finally {
                            recognizer.close()
                        }
                    }
                }
            }.getOrElse { EngineResult(false, it.message ?: "PDF OCR failed.") }
        }


    /** Local image understanding: OCR text plus any QR/barcode payloads in the bitmap. */
    suspend fun analyzeImage(bitmap: Bitmap): EngineResult {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val recognizedText = suspendCancellableCoroutine<String> { continuation ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { result ->
                        if (continuation.isActive) continuation.resume(result.text)
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) continuation.resume("")
                    }
            }
            val barcodeResult = scanBarcodes(bitmap)
            val codes = (barcodeResult.payload as? List<*>)?.filterIsInstance<String>().orEmpty()
            val parts = buildList {
                if (recognizedText.isNotBlank()) add("Recognized text:\n$recognizedText")
                if (codes.isNotEmpty()) add("QR/barcode values:\n" + codes.joinToString("\n"))
            }
            if (parts.isEmpty()) EngineResult(false, "No readable text or QR/barcode was found in this image.")
            else EngineResult(true, "Image analysis completed.", parts.joinToString("\n\n"))
        } catch (error: Exception) {
            EngineResult(false, error.message ?: "Image analysis failed.")
        } finally {
            recognizer.close()
        }
    }

    /** Creates a paginated PDF from generated slide content without changing the app UI. */
    fun exportPresentationPdf(title: String, slides: List<SlideItem>): EngineResult {
        if (title.isBlank() || slides.isEmpty()) {
            return EngineResult(false, "A presentation title and at least one slide are required.")
        }
        val document = PdfDocument()
        return try {
            val pageWidth = 612
            val pageHeight = 792
            val margin = 48f
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 27f
                isFakeBoldText = true
            }
            val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 21f
                isFakeBoldText = true
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
            var pageNumber = 0
            var page: PdfDocument.Page? = null
            var canvas: Canvas? = null
            var y = 0f
            fun newPage() {
                page?.let { document.finishPage(it) }
                pageNumber++
                page = document.startPage(
                    PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                )
                canvas = page!!.canvas
                y = margin
                if (pageNumber == 1) {
                    canvas!!.drawText(title.take(70), margin, y + 26f, titlePaint)
                    y += 58f
                }
            }
            fun drawWrapped(value: String, paint: Paint, indent: Float = 0f) {
                val maxWidth = pageWidth - margin * 2f - indent
                var line = StringBuilder()
                value.split(Regex("\\s+")).forEach { word ->
                    val candidate = if (line.isEmpty()) word else line.toString() + " " + word
                    if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
                        if (y > pageHeight - margin) newPage()
                        canvas!!.drawText(line.toString(), margin + indent, y, paint)
                        y += paint.textSize * 1.55f
                        line = StringBuilder(word)
                    } else {
                        if (line.isNotEmpty()) line.append(' ')
                        line.append(word)
                    }
                }
                if (line.isNotEmpty()) {
                    if (y > pageHeight - margin) newPage()
                    canvas!!.drawText(line.toString(), margin + indent, y, paint)
                    y += paint.textSize * 1.55f
                }
            }
            newPage()
            slides.forEachIndexed { index, slide ->
                if (y > pageHeight - 150f) newPage()
                drawWrapped("${slide.num.ifBlank { (index + 1).toString() }}. ${slide.title}", headingPaint)
                if (slide.subtitle.isNotBlank()) drawWrapped(slide.subtitle, mutedPaint)
                slide.bullets.forEach { bullet -> drawWrapped("• $bullet", bodyPaint, 12f) }
                y += 22f
            }
            page?.let { document.finishPage(it) }
            val output = File(appContext.cacheDir, "aurora_presentation_${System.currentTimeMillis()}.pdf")
            output.outputStream().use { document.writeTo(it) }
            EngineResult(true, "Presentation PDF exported.", output.absolutePath)
        } catch (error: Exception) {
            EngineResult(false, error.message ?: "Presentation PDF export failed.")
        } finally {
            document.close()
        }
    }

    /** Uses the device's installed TTS voice to synthesize a local audio file. */
    suspend fun generateAudioOverview(text: String): EngineResult {
        if (text.isBlank()) return EngineResult(false, "There is no text to narrate.")
        val output = File(appContext.cacheDir, "aurora_audio_${System.currentTimeMillis()}.wav")
        return suspendCancellableCoroutine { continuation ->
            var engine: TextToSpeech? = null
            var finished = false
            fun finish(result: EngineResult) {
                if (finished) return
                finished = true
                engine?.shutdown()
                if (continuation.isActive) continuation.resume(result)
            }
            continuation.invokeOnCancellation {
                engine?.stop()
                engine?.shutdown()
                output.delete()
            }
            engine = TextToSpeech(appContext) { status ->
                val tts = engine
                if (status != TextToSpeech.SUCCESS || tts == null) {
                    finish(EngineResult(false, "Android text-to-speech is unavailable."))
                    return@TextToSpeech
                }
                val languageStatus = tts.setLanguage(Locale.getDefault())
                if (languageStatus == TextToSpeech.LANG_MISSING_DATA ||
                    languageStatus == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    finish(EngineResult(false, "The selected device voice does not support this language."))
                    return@TextToSpeech
                }
                val utteranceId = UUID.randomUUID().toString()
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        finish(
                            if (output.exists() && output.length() > 0L) {
                                EngineResult(true, "Audio overview exported using the device voice.", output.absolutePath)
                            } else EngineResult(false, "The speech engine produced no audio file.")
                        )
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        finish(EngineResult(false, "Device text-to-speech could not synthesize the audio."))
                    }
                })
                val result = tts.synthesizeToFile(text, Bundle(), output, utteranceId)
                if (result == TextToSpeech.ERROR) {
                    finish(EngineResult(false, "The device rejected the audio synthesis request."))
                }
            }
        }
    }


    /** Register a generated flashcard for local spaced-repetition review. */
    fun registerFlashcard(cardId: String, nowMillis: Long = System.currentTimeMillis()): EngineResult {
        if (cardId.isBlank() || cardId.length > 256) return EngineResult(false, "A flashcard ID between 1 and 256 characters is required.")
        val prefs = appContext.getSharedPreferences("aurora_spaced_repetition", Context.MODE_PRIVATE)
        if (prefs.contains(cardId)) return EngineResult(true, "Flashcard is already scheduled.", readReviewState(cardId))
        val state = FlashcardReviewState(cardId, 0, 0, 2.5, nowMillis)
        prefs.edit().putString(cardId, reviewJson(state).toString()).apply()
        return EngineResult(true, "Flashcard added to the review schedule.", state)
    }

    /** Record a recall grade from 0 (forgot) to 5 (easy) using the SM-2 interval rules. */
    fun recordFlashcardReview(
        cardId: String,
        quality: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): EngineResult {
        if (quality !in 0..5) return EngineResult(false, "Recall quality must be between 0 and 5.")
        val current = readReviewState(cardId)
            ?: return EngineResult(false, "That flashcard is not registered for review.")
        val nextEase = (current.easeFactor + (0.1 - (5 - quality) * (0.08 + (5 - quality) * 0.02)))
            .coerceAtLeast(1.3)
        val nextRepetitions: Int
        val nextInterval: Int
        if (quality < 3) {
            nextRepetitions = 0
            nextInterval = 1
        } else {
            nextRepetitions = current.repetitions + 1
            nextInterval = when (nextRepetitions) {
                1 -> 1
                2 -> 6
                else -> (current.intervalDays * nextEase).toInt().coerceAtLeast(current.intervalDays + 1)
            }
        }
        val updated = FlashcardReviewState(
            cardId = cardId,
            repetitions = nextRepetitions,
            intervalDays = nextInterval,
            easeFactor = nextEase,
            dueAtMillis = nowMillis + nextInterval.toLong() * 24L * 60L * 60L * 1000L
        )
        appContext.getSharedPreferences("aurora_spaced_repetition", Context.MODE_PRIVATE)
            .edit().putString(cardId, reviewJson(updated).toString()).apply()
        return EngineResult(true, "Flashcard review saved.", updated)
    }

    fun dueFlashcards(nowMillis: Long = System.currentTimeMillis()): List<FlashcardReviewState> {
        val prefs = appContext.getSharedPreferences("aurora_spaced_repetition", Context.MODE_PRIVATE)
        return prefs.all.keys.mapNotNull(::readReviewState)
            .filter { it.dueAtMillis <= nowMillis }
            .sortedBy { it.dueAtMillis }
    }

    /** Lists every saved review record, earliest due first. */
    fun allFlashcards(): List<FlashcardReviewState> {
        val prefs = appContext.getSharedPreferences("aurora_spaced_repetition", Context.MODE_PRIVATE)
        return prefs.all.keys.mapNotNull(::readReviewState).sortedBy { it.dueAtMillis }
    }

    /** Removes one card from the local review schedule without changing its source deck. */
    fun removeFlashcard(cardId: String): EngineResult {
        if (cardId.isBlank()) return EngineResult(false, "A flashcard ID is required.")
        val prefs = appContext.getSharedPreferences("aurora_spaced_repetition", Context.MODE_PRIVATE)
        if (!prefs.contains(cardId)) return EngineResult(false, "That flashcard is not registered.")
        prefs.edit().remove(cardId).apply()
        return EngineResult(true, "Flashcard removed from the local review schedule.")
    }

    /** Returns compact scheduling statistics for callers that need to display review progress. */
    fun flashcardReviewSummary(nowMillis: Long = System.currentTimeMillis()): FlashcardReviewSummary {
        val cards = allFlashcards()
        return FlashcardReviewSummary(
            totalCards = cards.size,
            dueCards = cards.count { it.dueAtMillis <= nowMillis },
            nextDueAtMillis = cards.firstOrNull { it.dueAtMillis > nowMillis }?.dueAtMillis
        )
    }

    private fun readReviewState(cardId: String): FlashcardReviewState? {
        val raw = appContext.getSharedPreferences("aurora_spaced_repetition", Context.MODE_PRIVATE)
            .getString(cardId, null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            FlashcardReviewState(
                cardId = json.getString("cardId"),
                repetitions = json.getInt("repetitions"),
                intervalDays = json.getInt("intervalDays"),
                easeFactor = json.getDouble("easeFactor"),
                dueAtMillis = json.getLong("dueAtMillis")
            )
        }.getOrNull()
    }

    private fun reviewJson(state: FlashcardReviewState) = JSONObject()
        .put("cardId", state.cardId)
        .put("repetitions", state.repetitions)
        .put("intervalDays", state.intervalDays)
        .put("easeFactor", state.easeFactor)
        .put("dueAtMillis", state.dueAtMillis)

    fun deviceStatus(): DeviceTelemetryState = device.refreshTelemetry()

    fun capability(id: AuroraEngineId): EngineCapability = capabilities.first { it.id == id }

    /** AI-backed translation keeps provider configuration and safety controls centralized. */
    suspend fun translate(text: String, targetLanguage: String): EngineResult {
        if (text.isBlank() || targetLanguage.isBlank()) return EngineResult(false, "Text and target language are required.")
        val prompt = "Translate the following text into $targetLanguage. Return only the translation and preserve its meaning:\n\n$text"
        return EngineResult(true, "Translation requested from the configured AI engine.", ai.streamResponse(prompt, "auto", emptyList(), "concise"))
    }
}

/** Small recursive-descent arithmetic evaluator with explicit operators and bounded input. */
private object SafeArithmetic {
    fun evaluate(input: String): java.math.BigDecimal {
        require(input.length in 1..256) { "Expression must contain 1–256 characters." }
        val parser = Parser(input)
        val result = parser.expression()
        parser.skipSpaces()
        require(parser.atEnd()) { "Unsupported character or trailing input." }
        return result
    }

    private class Parser(private val source: String) {
        private var index = 0
        fun atEnd() = index >= source.length
        fun skipSpaces() { while (!atEnd() && source[index].isWhitespace()) index++ }

        fun expression(): java.math.BigDecimal {
            var value = term()
            while (true) {
                skipSpaces()
                value = when {
                    consume('+') -> value.add(term())
                    consume('-') -> value.subtract(term())
                    else -> return value
                }
            }
        }

        private fun term(): java.math.BigDecimal {
            var value = factor()
            while (true) {
                skipSpaces()
                value = when {
                    consume('*') || consume('×') -> value.multiply(factor())
                    consume('/') || consume('÷') -> {
                        val divisor = factor()
                        require(divisor.compareTo(java.math.BigDecimal.ZERO) != 0) { "Division by zero." }
                        value.divide(divisor, 12, java.math.RoundingMode.HALF_UP).stripTrailingZeros()
                    }
                    else -> return value
                }
            }
        }

        private fun factor(): java.math.BigDecimal {
            skipSpaces()
            if (consume('+')) return factor()
            if (consume('-')) return factor().negate()
            if (consume('(')) {
                val value = expression()
                skipSpaces()
                require(consume(')')) { "Missing closing parenthesis." }
                return value
            }
            val start = index
            var dotSeen = false
            while (!atEnd()) {
                val c = source[index]
                if (c.isDigit()) index++
                else if (c == '.' && !dotSeen) { dotSeen = true; index++ }
                else break
            }
            require(index > start && source.substring(start, index) != ".") { "Expected a number." }
            return source.substring(start, index).toBigDecimal()
        }

        private fun consume(char: Char): Boolean {
            if (!atEnd() && source[index] == char) { index++; return true }
            return false
        }
    }
}
