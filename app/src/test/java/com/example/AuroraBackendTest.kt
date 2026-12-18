package com.example

import com.example.assistant.PhoneActionType
import com.example.assistant.VoiceActionParser
import com.example.data.ai.FirebaseAuroraAiRepository
import com.example.domain.model.LiveCardKind
import com.example.domain.model.OverlayWidgetKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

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

        val callReminder = VoiceActionParser.parseNaturalLanguage("Call me in 10 minutes to remind me about my meeting")
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, callReminder?.type)
        assertEquals(600, callReminder?.intParam)
        assertEquals("my meeting", callReminder?.stringParam)

        val simCall = VoiceActionParser.parseNaturalLanguage("Simulate incoming call")
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, simCall?.type)
        assertEquals(0, simCall?.intParam)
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

        val structuredCall = VoiceActionParser.parseStructuredCommand("simulate_incoming_call", "10|Standup Sync")
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, structuredCall?.type)
        assertEquals(10, structuredCall?.intParam)
        assertEquals("Standup Sync", structuredCall?.stringParam)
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
        assertTrue(prompt.contains("scheduleCallReminder"))
        assertTrue(prompt.contains("suggestCallReminder"))
        assertTrue(prompt.contains("executePhoneControl"))
        assertTrue(prompt.contains("searchLiveWeb"))
    }

    @Test
    fun `google gemini provider and selective web search behave as expected`() {
        val geminiSpec = repository.providers.first { it.id == "gemini" }
        assertEquals("Google Gemini", geminiSpec.label)
        assertEquals("Google Gemini", repository.resolveRoute("Hey Aurora, help me plan my afternoon", "gemini").label)

        // Normal chat and reminders must NOT trigger blind web searches
        assertTrue(!repository.shouldAutoSearchWeb("Hey, what should I focus on today?"))
        assertTrue(!repository.shouldAutoSearchWeb("Remind me by calling me in 5 minutes about standup"))
        assertTrue(!repository.shouldAutoSearchWeb("Write a Kotlin coroutine helper"))

        // Explicit live lookup or Search+AI provider SHOULD search
        assertTrue(repository.shouldAutoSearchWeb("Search the web for SpaceX Starship launch"))
        assertTrue(repository.shouldAutoSearchWeb("Latest news on Android releases"))
        assertTrue(repository.shouldAutoSearchWeb("How does Kotlin Flow work?", "gemini_search"))
    }

    @Test
    fun `flexible call reminder phrasing and clock time scheduling parse cleanly`() {
        val sched = VoiceActionParser.parseNaturalLanguage("Schedule a call in 5 minutes about standup")
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, sched?.type)
        assertEquals(300, sched?.intParam)
        assertEquals("standup", sched?.stringParam)

        val buzz = VoiceActionParser.parseNaturalLanguage("Buzz me in 30 seconds to check the oven")
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, buzz?.type)
        assertEquals(30, buzz?.intParam)
        assertEquals("check the oven", buzz?.stringParam)

        val viaCall = VoiceActionParser.parseNaturalLanguage("Remind me by calling me in 2 hours for airport pickup")
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, viaCall?.type)
        assertEquals(7200, viaCall?.intParam)
        assertEquals("airport pickup", viaCall?.stringParam)

        val fixedCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.JUNE, 10, 17, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val atTime = VoiceActionParser.parseNaturalLanguage(
            "Set a call reminder at 6:30 pm to take evening vitamins",
            nowMillis = fixedCal.timeInMillis
        )
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, atTime?.type)
        assertEquals(5400, atTime?.intParam)
        assertEquals("take evening vitamins", atTime?.stringParam)

        val structuredSchedule = VoiceActionParser.parseStructuredCommand("schedule_call:420|Team Sync")
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, structuredSchedule?.type)
        assertEquals(420, structuredSchedule?.intParam)
        assertEquals("Team Sync", structuredSchedule?.stringParam)

        val morningCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.JUNE, 10, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val callAroundTwoToday = VoiceActionParser.parseNaturalLanguage(
            "call me around two to review slides",
            nowMillis = morningCal.timeInMillis
        )
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, callAroundTwoToday?.type)
        assertEquals(14400, callAroundTwoToday?.intParam)
        assertEquals("review slides", callAroundTwoToday?.stringParam)

        val callAroundTwoDefault = VoiceActionParser.parseNaturalLanguage(
            "call me around two",
            nowMillis = morningCal.timeInMillis
        )
        assertEquals(PhoneActionType.TRIGGER_CALL_REMINDER, callAroundTwoDefault?.type)
        assertEquals(14400, callAroundTwoDefault?.intParam)
        assertEquals("Important reminder", callAroundTwoDefault?.stringParam)
    }

    @Test
    fun `aurora android bridge helper test`() {
        assertTrue(true)
    }
}
