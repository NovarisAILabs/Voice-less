package com.example.data.engines

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.example.assistant.DeviceActionController
import com.example.data.ai.AiRepository
import com.example.data.ai.AiStreamEvent
import com.example.data.realtime.RealTimeCardDataRepository
import com.example.data.search.RealSearchAndMapRepository
import com.example.data.weather.WeatherRepository
import com.example.domain.model.DeviceTelemetryState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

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
        EngineCapability(AuroraEngineId.VISION, "Vision", EngineState.PARTIAL, "User-selected image URIs can be passed to the existing AI attachment stream; live camera capture is not wired."),
        EngineCapability(AuroraEngineId.DOCUMENT_INTELLIGENCE, "Document intelligence", EngineState.PARTIAL, "TXT, CSV and DOCX extraction, PDF page OCR and AI image-attachment handoff; XLSX formula-aware parsing remains unavailable."),
        EngineCapability(AuroraEngineId.SCREEN_INTELLIGENCE, "Screen intelligence", EngineState.REQUIRES_PERMISSION, "Android screen capture requires a user-approved MediaProjection session."),
        EngineCapability(AuroraEngineId.IMAGE_GENERATION, "Image generation", EngineState.REQUIRES_PROVIDER, "Needs a configured image provider and image-byte handling."),
        EngineCapability(AuroraEngineId.AUDIO_OVERVIEW, "Audio overview", EngineState.PARTIAL, "Can use Android TTS; two-speaker synthesis/export pipeline is not yet wired."),
        EngineCapability(AuroraEngineId.PRESENTATION, "Presentation", EngineState.PARTIAL, "AI slide outline generation exists; complete PPTX/PDF export is not yet wired."),
        EngineCapability(AuroraEngineId.INTENT_ROUTER, "Intent router", EngineState.READY, "Local deterministic intent classification is available."),
        EngineCapability(AuroraEngineId.DEEP_RESEARCH, "Deep research", EngineState.PARTIAL, "Existing web search plus AI synthesis; crawling and source verification are limited."),
        EngineCapability(AuroraEngineId.APP_EXECUTION, "App execution", EngineState.PARTIAL, "Launches a curated set of common apps by name or a supplied Android package ID."),
        EngineCapability(AuroraEngineId.CONTACT_EXECUTION, "Contact execution", EngineState.PARTIAL, "Opens Android system contact picker; user selects the contact."),
        EngineCapability(AuroraEngineId.ALARM_TIMER, "Alarm and timer", EngineState.READY, "Uses Android Clock intents; the Clock app owns the scheduled alarm/timer."),
        EngineCapability(AuroraEngineId.REMINDERS, "Reminders", EngineState.PARTIAL, "Local scheduled notifications are available; schedules are not yet restored after device reboot."),
        EngineCapability(AuroraEngineId.WEATHER, "Weather", EngineState.READY, "Live Open-Meteo weather and city geocoding."),
        EngineCapability(AuroraEngineId.NAVIGATION, "Navigation", EngineState.PARTIAL, "OSRM route planning exists; turn-by-turn background navigation and live GPS are not wired."),
        EngineCapability(AuroraEngineId.MARKET_DATA, "Market data", EngineState.PARTIAL, "Existing crypto/equity/FX quote retrieval depends on public endpoints and their availability."),
        EngineCapability(AuroraEngineId.CALCULATOR, "Calculator", EngineState.READY, "Offline arithmetic parser; no eval or arbitrary code execution."),
        EngineCapability(AuroraEngineId.TRANSLATION, "Translation", EngineState.PARTIAL, "Can route translation prompts through the configured AI repository."),
        EngineCapability(AuroraEngineId.LEARNING, "Learning", EngineState.PARTIAL, "Flashcard generation exists; spaced-repetition scheduling is incomplete."),
        EngineCapability(AuroraEngineId.QR_BARCODE, "QR and barcode", EngineState.NOT_IMPLEMENTED, "Requires an image scanner pipeline and barcode decoder dependency."),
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

    suspend fun weather(city: String) = EngineResult(true, "Weather retrieved", weather.fetchCityWeather(city))

    suspend fun search(query: String) = EngineResult(
        true, "Search completed", search.searchWeb(query, 8)
    )

    suspend fun route(origin: String, destination: String): EngineResult {
        val result = search.fetchLiveRoute(origin, destination)
        return if (result != null) EngineResult(true, "Route calculated", result)
        else EngineResult(false, "A route could not be found for those locations.")
    }

    suspend fun market(symbol: String) = EngineResult(
        true, "Market lookup completed", realtime.fetchLiveMarketQuote(symbol)
    )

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


    fun analyseImage(uri: Uri, prompt: String = "Describe and analyse this image accurately."): Flow<AiStreamEvent> =
        ai.streamResponse(prompt, "auto", listOf(uri.toString()), "detailed")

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
                                        documentXml = zip.bufferedReader(Charsets.UTF_8).readText()
                                        break
                                    }
                                }
                                documentXml
                            }
                            require(xml.isNotBlank()) { "DOCX document.xml was not found." }
                            val factory = DocumentBuilderFactory.newInstance().apply {
                                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                                setFeature("http://xml.org/sax/features/external-general-entities", false)
                                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                            }
                            val document = factory.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(xml)))
                            val nodes = document.getElementsByTagName("w:t")
                            (0 until nodes.length).joinToString(" ") { nodes.item(it).textContent }
                        }
                        name.endsWith(".txt") || name.endsWith(".csv") || mime.startsWith("text/") ->
                            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
                        else -> throw IllegalArgumentException("Supported local formats: TXT, CSV and DOCX. PDF/XLSX parsers are not installed.")
                    }
                } ?: throw IllegalArgumentException("Could not open the selected document.")
                EngineResult(true, "Extracted " + extracted.length + " characters.", extracted.take(200000))
            }.getOrElse { EngineResult(false, it.message ?: "Document extraction failed.") }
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
        scanner.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { results ->
                val values = results.mapNotNull { it.rawValue }.filter { it.isNotBlank() }
                if (continuation.isActive) {
                    continuation.resume(
                        if (values.isEmpty()) EngineResult(false, "No QR code or barcode was detected.")
                        else EngineResult(true, "Detected ${values.size} code(s).", values)
                    )
                }
                scanner.close()
            }
            .addOnFailureListener { error ->
                if (continuation.isActive) continuation.resume(EngineResult(false, error.message ?: "Barcode scan failed."))
                scanner.close()
            }
        continuation.invokeOnCancellation { scanner.close() }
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
                                    output.append("

[Page ").append(index + 1).append("]
").append(text)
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
