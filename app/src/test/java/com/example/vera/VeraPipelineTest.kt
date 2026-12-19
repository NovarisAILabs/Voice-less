package com.example.vera

import com.example.data.widgets.buildSandboxedWidgetDocument
import com.example.data.widgets.extractAuroraWidget
import com.example.data.widgets.extractHydratedGalleryItems
import com.example.domain.model.GenerativeBlock
import com.example.domain.model.GlobeFlyTarget
import com.example.domain.model.SourceItem
import com.example.vera.contracts.ClaimRecord
import com.example.vera.contracts.ClaimSupportStatus
import com.example.vera.contracts.ContentKind
import com.example.vera.contracts.SourceRecord
import com.example.vera.contracts.SourceVerification
import com.example.vera.contracts.UserIntent
import com.example.vera.contracts.VERAAction
import com.example.vera.contracts.VERAActionType
import com.example.vera.engine.AuroraVeraInput
import com.example.vera.engine.AuroraVeraOrchestrator
import com.example.vera.engine.LayoutContext
import com.example.vera.engine.OpportunityFeatures
import com.example.vera.engine.VERAQualityMetrics
import com.example.vera.engine.VeraActionPolicy
import com.example.vera.engine.VeraConflictResolver
import com.example.vera.engine.VeraEvidenceEngine
import com.example.vera.engine.VisualCandidate
import com.example.vera.engine.calculateQualityScore
import com.example.vera.engine.scoreOpportunity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VeraPipelineTest {

    @Test
    fun `scoreOpportunity enforces minimum threshold and data availability`() {
        val high = scoreOpportunity(
            OpportunityFeatures(
                intentRelevance = 0.9,
                contentComplexity = 0.8,
                dataAvailability = 0.95,
                interactionValue = 0.85,
                evidenceAvailability = 0.9,
                redundancyPenalty = 0.0,
                renderingCost = 0.1
            )
        )
        assertTrue(high.eligible)
        assertTrue(high.score >= 0.58)

        val lowData = scoreOpportunity(
            OpportunityFeatures(
                intentRelevance = 1.0,
                contentComplexity = 1.0,
                dataAvailability = 0.3,
                interactionValue = 1.0,
                evidenceAvailability = 1.0,
                redundancyPenalty = 0.0,
                renderingCost = 0.0
            )
        )
        assertFalse(lowData.eligible)
        assertTrue(lowData.reasons.any { it.contains("Insufficient grounded data") })
    }

    @Test
    fun `VeraConflictResolver deduplicates matching type entities and fingerprint`() {
        val f = OpportunityFeatures(0.9, 0.8, 0.9, 0.8, 0.9, 0.0, 0.1)
        val low = OpportunityFeatures(0.6, 0.6, 0.6, 0.6, 0.6, 0.2, 0.2)
        val resolved = VeraConflictResolver.resolveConflicts(
            listOf(
                VisualCandidate("s1", "collage", low, listOf("oba_palace"), "fp1"),
                VisualCandidate("s2", "collage", f, listOf("oba_palace"), "fp1"),
                VisualCandidate("s3", "map", f, listOf("oba_palace"), "fp2")
            )
        )
        assertEquals(2, resolved.size)
        assertEquals("s2", resolved[0].segmentId)
        assertEquals("s3", resolved[1].segmentId)
    }

    @Test
    fun `VeraEvidenceEngine blocks unsafe schemes and private hosts while allowing https`() {
        assertTrue(VeraEvidenceEngine.isAllowedSourceUrl("https://en.wikipedia.org/wiki/Benin_City"))
        assertTrue(VeraEvidenceEngine.isAllowedSourceUrl("https://commons.wikimedia.org/wiki/File:Example.jpg"))

        assertFalse(VeraEvidenceEngine.isAllowedSourceUrl("javascript:alert(1)"))
        assertFalse(VeraEvidenceEngine.isAllowedSourceUrl("file:///etc/passwd"))
        assertFalse(VeraEvidenceEngine.isAllowedSourceUrl("http://localhost:8080/api"))
        assertFalse(VeraEvidenceEngine.isAllowedSourceUrl("http://127.0.0.1/admin"))
        assertFalse(VeraEvidenceEngine.isAllowedSourceUrl("http://192.168.1.10/router"))
        assertFalse(VeraEvidenceEngine.isAllowedSourceUrl(""))
    }

    @Test
    fun `VeraEvidenceEngine deduplicates sources and validates claim support`() {
        val normalized = VeraEvidenceEngine.normalizeAndDeduplicateSources(
            listOf(
                SourceItem("wikipedia.org", "Oba Palace", "Historic royal compound", "https://en.wikipedia.org/wiki/Oba_Palace"),
                SourceItem("wikipedia.org", "Duplicate", "Duplicate URL", "https://en.wikipedia.org/wiki/Oba_Palace"),
                SourceItem("local", "Bad", "Private IP", "http://127.0.0.1/secret")
            )
        )
        assertEquals(2, normalized.size)
        assertEquals(SourceVerification.VERIFIED, normalized[0].verification)
        assertEquals(SourceVerification.UNAVAILABLE, normalized[1].verification)

        val claims = VeraEvidenceEngine.validateClaimSources(
            claims = listOf(
                ClaimRecord("c1", "Verified fact", listOf(normalized[0].id), ClaimSupportStatus.SUPPORTED),
                ClaimRecord("c2", "Unverified claim", listOf(normalized[1].id, "missing"), ClaimSupportStatus.SUPPORTED)
            ),
            sources = normalized
        )
        assertEquals(ClaimSupportStatus.SUPPORTED, claims[0].status)
        assertEquals(ClaimSupportStatus.UNSUPPORTED, claims[1].status)
        assertTrue(claims[1].sourceIds.isEmpty())
    }

    @Test
    fun `VeraActionPolicy authorizes safe actions and rejects unsafe open_url`() {
        assertTrue(
            VeraActionPolicy.authorize(
                VERAAction("a1", VERAActionType.OPEN_GALLERY, "Open Gallery")
            )
        )
        assertTrue(
            VeraActionPolicy.authorize(
                VERAAction("a2", VERAActionType.OPEN_URL, "Wiki", payload = mapOf("url" to "https://en.wikipedia.org/wiki/Benin"))
            )
        )
        assertFalse(
            VeraActionPolicy.authorize(
                VERAAction("a3", VERAActionType.OPEN_URL, "XSS", payload = mapOf("url" to "javascript:alert(1)"))
            )
        )
        assertFalse(
            VeraActionPolicy.authorize(
                VERAAction("a4", VERAActionType.SUBMIT, "Disallowed submit")
            )
        )
    }

    @Test
    fun `calculateQualityScore weights metrics within 0 and 1`() {
        val perfect = calculateQualityScore(
            VERAQualityMetrics(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0)
        )
        assertEquals(1.0, perfect, 0.0001)
    }

    @Test
    fun `AuroraVeraOrchestrator builds place and widget segments with recommended layout`() {
        val orchestrator = AuroraVeraOrchestrator()
        val response = orchestrator.process(
            input = AuroraVeraInput(
                responseId = "resp_1",
                userRequest = "Tell me about Oba Palace in Benin City",
                markdown = "The Royal Palace of the Oba of Benin sits in the heart of Benin City.",
                block = GenerativeBlock.AutonomousWidget(
                    id = "w1",
                    title = "Oba Palace",
                    html = "<div class='chatgpt-photo-grid'></div>",
                    photoCount = 6
                ),
                sources = listOf(
                    SourceItem("wikipedia.org", "Oba of Benin", "Royal court history", "https://en.wikipedia.org/wiki/Oba_of_Benin")
                ),
                flyTarget = GlobeFlyTarget("Oba Palace", 6.3350, 5.6037, 13.0)
            ),
            layoutContext = LayoutContext(viewportWidthDp = 412, viewportHeightDp = 892)
        )

        assertEquals(UserIntent.DISCOVER, response.metadata.intent)
        assertTrue(response.segments.any { it.kind == ContentKind.PLACE })
        assertTrue(response.segments.any { it.kind == ContentKind.AUTONOMOUS_WIDGET })
        assertEquals(1, response.sources.size)
        assertTrue(response.metadata.qualityScore > 0.85)
    }

    @Test
    fun `widget hydrator document configures inline collage dark minimap and bridge`() {
        val raw = """
            Intro sentence.
            <aurora-widget title="Oba Palace">
              <div class="chatgpt-photo-grid">
                <img src="https://upload.wikimedia.org/example1.jpg" class="chatgpt-hero-img" alt="Palace" />
              </div>
              <div class="aurora-minimap-card">
                <div id="aurora-map-container" data-place="Oba Palace Benin City" data-lat="6.335" data-lng="5.6037"></div>
              </div>
            </aurora-widget>
        """.trimIndent()
        val extracted = extractAuroraWidget(raw)
        assertFalse(extracted.isWidgetStreaming)
        assertEquals("Intro sentence.", extracted.displayMarkdown)

        val fragmentWithGallery = extracted.widgetHtml!! +
            """<!--AURORA_GALLERY:[{"url":"https://upload.wikimedia.org/example1.jpg","caption":"Palace Gate","source":"Wikimedia Commons"}]-->"""
        val gallery = extractHydratedGalleryItems(fragmentWithGallery)
        assertEquals(1, gallery.size)
        assertEquals("Palace Gate", gallery[0].caption)

        val doc = buildSandboxedWidgetDocument(fragmentWithGallery, isDark = true)
        assertTrue(doc.contains("basemaps.cartocdn.com/dark_all"))
        assertTrue(doc.contains("nominatim.openstreetmap.org/search"))
        assertTrue(doc.contains("window.AuroraWidgetBridge.openGallery"))
        assertTrue(doc.contains("window.AuroraWidgetBridge.expandMap"))
        assertFalse(doc.contains("Interactive Visual Card"))
    }
}
