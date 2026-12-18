package com.example

import com.example.data.engines.AuroraKokoroVoiceEngine
import com.example.data.engines.KokoroInstallPhase
import com.example.data.engines.KokoroVoiceStatus
import com.example.domain.model.MapPoint
import com.example.ui.components.CesiumMarker
import com.example.ui.components.buildCesiumGlobeHtml
import com.example.ui.components.zoomToCesiumAltitudeMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraCesiumAndVoiceTest {

    @Test
    fun `cesium html configures OSM fallback without ion token and escapes markers`() {
        val html = buildCesiumGlobeHtml(
            markers = listOf(
                CesiumMarker("Lagos <HQ>", 6.4281, 3.4219, "#38bdf8"),
                CesiumMarker("Benin \"Start\"", 6.3350, 5.6037, "#34d399")
            ),
            routeCoords = listOf(5.6037 to 6.3350, 3.4219 to 6.4281),
            cameraTarget = MapPoint("Lagos", 6.4281, 3.4219),
            flyAltitudeMeters = 18_000.0,
            frameRouteBounds = true,
            cesiumIonToken = "",
            compactControls = true,
            autoRotate = false
        )

        assertTrue(html.contains("cesium.com/downloads/cesiumjs/releases/1.127"))
        assertTrue(html.contains("UrlTemplateImageryProvider"))
        assertTrue(html.contains("https://tile.openstreetmap.org/{z}/{x}/{y}.png"))
        assertTrue(html.contains("EllipsoidTerrainProvider"))
        assertTrue(html.contains("const ionToken=\"\";"))
        assertTrue(html.contains("Lagos \\u003cHQ\\u003e"))
        assertTrue(html.contains("Benin \\\"Start\\\""))
        assertTrue(html.contains("window.auroraUpdateScene"))
        assertTrue(html.contains("window.auroraFlyTo"))
        assertTrue(html.contains("window.auroraSetLivePosition"))
        assertTrue(html.contains("max-width:190px;display:flex;flex-wrap:wrap"))
    }

    @Test
    fun `cesium html enables terrain sentinel imagery and 3D buildings when ion token is present`() {
        val html = buildCesiumGlobeHtml(
            markers = emptyList(),
            routeCoords = emptyList(),
            cameraTarget = MapPoint("Tokyo", 35.6762, 139.6503),
            flyAltitudeMeters = 45_000.0,
            frameRouteBounds = false,
            cesiumIonToken = "ion-demo-token-123",
            compactControls = false,
            autoRotate = true
        )

        assertTrue(html.contains("const ionToken=\"ion-demo-token-123\";"))
        assertTrue(html.contains("createWorldTerrainAsync"))
        assertTrue(html.contains("IonImageryProvider.fromAssetId(3954)"))
        assertTrue(html.contains("createWorldImageryAsync"))
        assertTrue(html.contains("createOsmBuildingsAsync"))
        assertTrue(html.contains("flex-direction:column"))
    }

    @Test
    fun `zoomToCesiumAltitudeMeters maps globe and city zoom levels within bounds`() {
        val globeAlt = zoomToCesiumAltitudeMeters(1.5f)
        val cityAlt = zoomToCesiumAltitudeMeters(11.0f)
        val minClamped = zoomToCesiumAltitudeMeters(25.0f)
        val maxClamped = zoomToCesiumAltitudeMeters(0.1f)

        assertTrue(globeAlt in 5_000_000.0..18_500_000.0)
        assertTrue(cityAlt in 2_500.0..25_000.0)
        assertEquals(2_500.0, minClamped, 0.1)
        assertTrue(maxClamped <= 18_500_000.0)
    }

    @Test
    fun `kokoro voice engine maps AURORA personas speeds and storage status invariants`() {
        assertEquals(1, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("Nova"))
        assertEquals(5, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("Orion"))
        assertEquals(4, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("Lyra"))
        assertEquals(9, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("Atlas"))
        assertEquals(1, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("af_bella"))
        assertEquals(9, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("George"))
        assertEquals(7, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("7"))
        assertEquals(1, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("   "))
        assertEquals(0, AuroraKokoroVoiceEngine.resolveVoiceIdForPreference("unknown-voice"))

        assertEquals(0.6f, AuroraKokoroVoiceEngine.clampSpeedMultiplier(0.2f), 0.001f)
        assertEquals(1.25f, AuroraKokoroVoiceEngine.clampSpeedMultiplier(1.25f), 0.001f)
        assertEquals(1.8f, AuroraKokoroVoiceEngine.clampSpeedMultiplier(3.0f), 0.001f)

        assertEquals(330L * 1024L * 1024L, AuroraKokoroVoiceEngine.ESTIMATED_DOWNLOAD_BYTES)
        assertEquals(700L * 1024L * 1024L, AuroraKokoroVoiceEngine.REQUIRED_FREE_BYTES)

        assertFalse(KokoroVoiceStatus(phase = KokoroInstallPhase.NOT_INSTALLED).isBusy)
        assertFalse(KokoroVoiceStatus(phase = KokoroInstallPhase.INSTALLED).isBusy)
        assertFalse(KokoroVoiceStatus(phase = KokoroInstallPhase.ERROR).isBusy)
        assertTrue(KokoroVoiceStatus(phase = KokoroInstallPhase.DOWNLOADING_ARCHIVE).isBusy)
        assertTrue(KokoroVoiceStatus(phase = KokoroInstallPhase.EXTRACTING_MODEL).isBusy)
        assertTrue(KokoroVoiceStatus(phase = KokoroInstallPhase.DOWNLOADING_LEXICON).isBusy)
    }
}
