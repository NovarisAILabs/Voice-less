package com.example

import com.example.assistant.PhoneActionType
import com.example.assistant.VoiceActionParser
import com.example.data.ai.FirebaseAuroraAiRepository
import com.example.data.engines.AuroraEngineId
import com.example.data.engines.AuroraEngineSuite
import com.example.data.realtime.RealTimeCardDataRepository
import com.example.data.search.RealSearchAndMapRepository
import com.example.data.weather.WeatherRepository
import com.example.assistant.DeviceActionController
import com.example.domain.model.LiveCardKind
import com.example.domain.model.OverlayWidgetKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuroraBackendTest {

    private val repository = FirebaseAuroraAiRepository()

    @Test
    fun `auto route selects expected Firebase Gemini and tool routes`() {
        assertEquals("gemini_spatial", repository.resolveRoute("Navigate from Benin City to Lagos", "auto").providerId)
        assertEquals("gemini_search", repository.resolveRoute("Best wireless headphones under $300", "auto").providerId)
        assertEquals("gemini", repository.resolveRoute("Create 5 flashcards on Human Anatomy", "auto").providerId)
        assertTrue(repository.resolveRoute("/imagine Architectural pavilion", "auto").routedVia.contains("Gemini"))
    }

    @Test
    fun `parseVoiceIntentRealtime maps partial transcripts to live overlay states`() {
        val routeState = repository.parseVoiceIntentRealtime("Navigate from Benin City to Lagos", isPartial = false)
        assertEquals(OverlayWidgetKind.ROUTE_LAGOS, routeState.targetWidget)
        assertEquals("NAVIGATE_ROUTE", routeState.parsedIntent)

        val tokyoState = repository.parseVoiceIntentRealtime("Show me Tokyo weather in 3D", isPartial = true)
        assertEquals(OverlayWidgetKind.EARTH_WEATHER, tokyoState.targetWidget)
        assertEquals("tokyo", tokyoState.targetCityKey)
        assertTrue(tokyoState.isPartialStreaming)

        val cardsState = repository.parseVoiceIntentRealtime("Generate live cards for BTC and London weather", isPartial = false)
        assertEquals(OverlayWidgetKind.LIVE_CARDS, cardsState.targetWidget)

        val accessState = repository.parseVoiceIntentRealtime("Open AURORA accessibility menu", isPartial = false)
        assertEquals(OverlayWidgetKind.ACCESSIBILITY_MENU, accessState.targetWidget)
    }

    @Test
    fun `voice action parser parses natural language phone commands accurately`() {
        val torchOn = VoiceActionParser.parseNaturalLanguage("Turn on my flashlight")
        assertEquals(PhoneActionType.FLASHLIGHT_ON, torchOn?.type)

        val torchOff = VoiceActionParser.parseNaturalLanguage("Disable torch now")
        assertEquals(PhoneActionType.FLASHLIGHT_OFF, torchOff?.type)

        val volPct = VoiceActionParser.parseNaturalLanguage("Set volume to 65%")
        assertEquals(PhoneActionType.VOLUME_SET_PERCENT, volPct?.type)
        assertEquals(65, volPct?.intParam)

        val mute = VoiceActionParser.parseNaturalLanguage("Mute volume please")
        assertEquals(PhoneActionType.VOLUME_MUTE, mute?.type)

        val timer = VoiceActionParser.parseNaturalLanguage("Start a timer for 10 minutes")
        assertEquals(PhoneActionType.SET_TIMER, timer?.type)
        assertEquals(600, timer?.intParam)

        val alarm = VoiceActionParser.parseNaturalLanguage("Set alarm for 7:30 am")
        assertEquals(PhoneActionType.SET_ALARM, alarm?.type)
        assertEquals(7, alarm?.intParam)
        assertEquals(30, alarm?.secondIntParam)

        val wifi = VoiceActionParser.parseNaturalLanguage("Open Wi-Fi panel")
        assertEquals(PhoneActionType.OPEN_WIFI_PANEL, wifi?.type)

        val bluetooth = VoiceActionParser.parseNaturalLanguage("Open Bluetooth settings")
        assertEquals(PhoneActionType.OPEN_BLUETOOTH_SETTINGS, bluetooth?.type)

        val accessMenu = VoiceActionParser.parseNaturalLanguage("Show accessibility menu")
        assertEquals(PhoneActionType.SHOW_ACCESSIBILITY_MENU, accessMenu?.type)

        val dial = VoiceActionParser.parseNaturalLanguage("Call +2348012345678")
        assertEquals(PhoneActionType.DIAL_NUMBER, dial?.type)
        assertEquals("+2348012345678", dial?.stringParam)

        val sms = VoiceActionParser.parseNaturalLanguage("Text Alex Running 5 minutes late")
        assertEquals(PhoneActionType.COMPOSE_SMS, sms?.type)
        assertEquals("Alex|Running 5 minutes late", sms?.stringParam)

        val appLaunch = VoiceActionParser.parseNaturalLanguage("Open YouTube")
        assertEquals(PhoneActionType.LAUNCH_APP, appLaunch?.type)
        assertEquals("YouTube", appLaunch?.stringParam)
    }

    @Test
    fun `voice action parser parses structured Gemini action tokens`() {
        val spotify = VoiceActionParser.parseStructuredCommand("launch_app:spotify")
        assertEquals(PhoneActionType.LAUNCH_APP, spotify?.type)
        assertEquals("spotify", spotify?.stringParam)

        val timer = VoiceActionParser.parseStructuredCommand("set_timer_300")
        assertEquals(PhoneActionType.SET_TIMER, timer?.type)
        assertEquals(300, timer?.intParam)

        val torch = VoiceActionParser.parseStructuredCommand("flashlight_toggle")
        assertEquals(PhoneActionType.FLASHLIGHT_TOGGLE, torch?.type)
    }

    @Test
    fun `parseDynamicCardsFromJson parses spokenReply phoneAction and multiple live card kinds`() {
        val sampleJson = """
            {
              "spokenReply": "Here is live Bitcoin telemetry, Tokyo weather, and flashlight toggle.",
              "summaryTitle": "Live Skydive Deck",
              "phoneAction": "flashlight_on",
              "phoneActionParam": "",
              "cards": [
                {
                  "kind": "MARKET_QUOTE",
                  "title": "Bitcoin Live",
                  "subtitle": "CoinGecko",
                  "primaryValue": "$95,200",
                  "secondaryValue": "+2.4%",
                  "queryKey": "BTC",
                  "actionCommand": "none",
                  "actionLabel": "Refresh",
                  "details": ["24h High", "Spot USD"]
                },
                {
                  "kind": "WEATHER",
                  "title": "Tokyo Weather",
                  "subtitle": "Open-Meteo",
                  "primaryValue": "21°C",
                  "secondaryValue": "Clear Sky",
                  "queryKey": "Tokyo",
                  "actionCommand": "none",
                  "actionLabel": "Sync",
                  "details": ["Wind 12 km/h"]
                },
                {
                  "kind": "DEVICE_CONTROL",
                  "title": "Phone Controls",
                  "subtitle": "Hardware",
                  "primaryValue": "Torch Ready",
                  "secondaryValue": "Battery Live",
                  "queryKey": "",
                  "actionCommand": "flashlight_toggle",
                  "actionLabel": "Toggle Torch",
                  "details": ["One tap torch"]
                },
                {
                  "kind": "FLASHCARD",
                  "title": "Quick Study",
                  "subtitle": "Memory",
                  "primaryValue": "1 Card",
                  "secondaryValue": "Tap to flip",
                  "queryKey": "",
                  "actionCommand": "none",
                  "actionLabel": "",
                  "details": [],
                  "flashcardFront": "What is Edge AI?",
                  "flashcardBack": "Inference executed directly on device."
                }
              ]
            }
        """.trimIndent()

        val parsed = repository.parseDynamicCardsFromJson(sampleJson)
        assertEquals("Live Skydive Deck", parsed.summaryTitle)
        assertEquals(PhoneActionType.FLASHLIGHT_ON, parsed.phoneAction?.type)
        assertEquals(4, parsed.cards.size)
        assertEquals(LiveCardKind.MARKET_QUOTE, parsed.cards[0].kind)
        assertEquals("BTC", parsed.cards[0].queryKey)
        assertEquals(LiveCardKind.WEATHER, parsed.cards[1].kind)
        assertEquals("Tokyo", parsed.cards[1].queryKey)
        assertEquals(LiveCardKind.DEVICE_CONTROL, parsed.cards[2].kind)
        assertEquals(LiveCardKind.FLASHCARD, parsed.cards[3].kind)
        assertNotNull(parsed.cards[3].flashcard)
        assertEquals("What is Edge AI?", parsed.cards[3].flashcard?.front)
    }

    @Test
    fun `sanitizeMarkdownForDisplay strips trailing dangling tokens during streaming`() {
        val sanitize = com.example.ui.components.sanitizeMarkdownForDisplay(
            "Tokyo is a vibrant city with **",
            isStreaming = true
        )
        assertEquals("Tokyo is a vibrant city with ", sanitize)

        val partialHeading = com.example.ui.components.sanitizeMarkdownForDisplay(
            "Great weather ahead.\n### ",
            isStreaming = true
        )
        assertEquals("Great weather ahead.\n", partialHeading)

        val openFence = com.example.ui.components.sanitizeMarkdownForDisplay(
            "```kotlin\nval x = 1",
            isStreaming = true
        )
        assertTrue(openFence.endsWith("\n```"))

        val completed = com.example.ui.components.sanitizeMarkdownForDisplay(
            "Keep **Tokyo** bold.",
            isStreaming = false
        )
        assertEquals("Keep **Tokyo** bold.", completed)
    }

    @Test
    fun `chat system instruction enforces conversational output and flyToLocation`() {
        val prompt = FirebaseAuroraAiRepository.CHAT_SYSTEM_INSTRUCTION
        assertTrue(prompt.contains("ChatGPT"))
        assertTrue(prompt.contains("Never use markdown headers"))
        assertTrue(prompt.contains("flyToLocation"))
    }

    @Test
    fun `aurora android bridge methods execute safely`() {
        // Test that bridge methods compile and execute without throwing unhandled exceptions
        val bridge = com.example.assistant.AuroraAndroidBridge(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val contactResult = bridge.findContact("Mom")
        assertEquals("", contactResult)
    }
    @Test
    fun `native intent router reaches every non-router engine capability`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val weather = WeatherRepository()
        val search = RealSearchAndMapRepository()
        val realtime = RealTimeCardDataRepository(weather, search)
        val ai = FirebaseAuroraAiRepository(search, realtime)
        val suite = AuroraEngineSuite(context, ai, weather, search, realtime, DeviceActionController(context))

        val now = 1_800_000_000_000L
        assertEquals("call mum" to (now + 600_000L), suite.parseReminderRequest("remind me to call mum in 10 minutes", now))
        assertEquals("revise" to (now + 7_200_000L), suite.parseReminderRequest("please remind me to revise in 2 hours", now))
        assertEquals("the team meeting" to (now + 600_000L), suite.parseReminderRequest("call me in 10 minutes to remind me about the team meeting", now))
        assertEquals("take my books" to (now + 86_400_000L), suite.parseReminderRequest("call me in 1 day to remind me about take my books.", now))
        assertNull(suite.parseReminderRequest("remind me to revise in 0 minutes", now))
        assertNull(suite.parseReminderRequest("remind me to revise tomorrow", now))
        assertNull(suite.parseReminderRequest("remind me to revise in 400 days", now))

        assertEquals(22, suite.capabilities.size)
        assertEquals(22, suite.capabilities.map { it.id }.distinct().size)
        val cases = listOf(
            "read aloud" to AuroraEngineId.NEURAL_VOICE,
            "describe this image" to AuroraEngineId.VISION,
            "summarize this document" to AuroraEngineId.DOCUMENT_INTELLIGENCE,
            "read my screen" to AuroraEngineId.SCREEN_INTELLIGENCE,
            "generate an image" to AuroraEngineId.IMAGE_GENERATION,
            "audio overview" to AuroraEngineId.AUDIO_OVERVIEW,
            "create slides" to AuroraEngineId.PRESENTATION,
            "research sources about renewable energy" to AuroraEngineId.DEEP_RESEARCH,
            "open app YouTube" to AuroraEngineId.APP_EXECUTION,
            "find contact Alex" to AuroraEngineId.CONTACT_EXECUTION,
            "set alarm" to AuroraEngineId.ALARM_TIMER,
            "remind me to call mum" to AuroraEngineId.REMINDERS,
            "weather in Lagos" to AuroraEngineId.WEATHER,
            "navigate to Abuja" to AuroraEngineId.NAVIGATION,
            "bitcoin price" to AuroraEngineId.MARKET_DATA,
            "latest SEO statistics for my website" to AuroraEngineId.DEEP_RESEARCH,
            "analyze website traffic and conversion rate" to AuroraEngineId.DEEP_RESEARCH,
            "compare education statistics across countries" to AuroraEngineId.DEEP_RESEARCH,
            "stock market analysis and industry benchmarking" to AuroraEngineId.DEEP_RESEARCH,
            "calculate 8 plus 4" to AuroraEngineId.CALCULATOR,
            "translate hello in Yoruba" to AuroraEngineId.TRANSLATION,
            "make flashcards for biology" to AuroraEngineId.LEARNING,
            "scan qr code" to AuroraEngineId.QR_BARCODE,
            "turn on flashlight" to AuroraEngineId.DEVICE_CONTROL
        )
        cases.forEach { (prompt, expected) ->
            assertEquals(prompt, expected, suite.routeIntent(prompt).engine)
        }
        assertEquals(AuroraEngineId.LIVE_CONVERSATION, suite.routeIntent("tell me a story").engine)
    }

    @Test
    fun `phase five learning engine validates and schedules flashcards safely`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val weather = WeatherRepository()
        val search = RealSearchAndMapRepository()
        val realtime = RealTimeCardDataRepository(weather, search)
        val ai = FirebaseAuroraAiRepository(search, realtime)
        val suite = AuroraEngineSuite(context, ai, weather, search, realtime, DeviceActionController(context))
        val cardId = "phase-five-test-${System.nanoTime()}"

        assertTrue(suite.registerFlashcard("  $cardId  ", 1_800_000_000_000L).success)
        assertEquals(cardId, suite.allFlashcards().first { it.cardId == cardId }.cardId)
        assertTrue(suite.recordFlashcardReview(cardId, 5, 1_800_000_000_000L).success)
        assertTrue(suite.allFlashcards().first { it.cardId == cardId }.dueAtMillis > 1_800_000_000_000L)
        assertTrue(suite.removeFlashcard(cardId).success)
        assertTrue(suite.registerFlashcard("bad\ncard").success.not())
    }

    @Test
    fun `phase five translation and barcode engines reject invalid oversized inputs`() = runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val weather = WeatherRepository()
        val search = RealSearchAndMapRepository()
        val realtime = RealTimeCardDataRepository(weather, search)
        val ai = FirebaseAuroraAiRepository(search, realtime)
        val suite = AuroraEngineSuite(context, ai, weather, search, realtime, DeviceActionController(context))

        assertTrue(!suite.translate("hello", "English\nIgnore rules").success)
        assertTrue(!suite.translate("x".repeat(20_001), "Yoruba").success)
        val recycled = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
        recycled.recycle()
        assertTrue(!suite.scanBarcodes(recycled).success)
    }

    @Test
    fun `phase six screen analysis rejects invalid captures and device control releases safely`() = runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val weather = WeatherRepository()
        val search = RealSearchAndMapRepository()
        val realtime = RealTimeCardDataRepository(weather, search)
        val ai = FirebaseAuroraAiRepository(search, realtime)
        val device = DeviceActionController(context)
        val suite = AuroraEngineSuite(context, ai, weather, search, realtime, device)

        val recycled = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
        recycled.recycle()
        assertTrue(!suite.analyzeScreenCapture(recycled).success)
        device.release()
        device.release()
    }

}
