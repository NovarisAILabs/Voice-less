package com.example

import com.example.data.ai.VeraCore
import com.example.data.ai.VeraStreamController
import org.junit.Assert.*
import org.junit.Test

class VeraCoreTest {
    private val registry = VeraCore.Registry(listOf(
        renderer(VeraCore.Kind.TEXT), renderer(VeraCore.Kind.IMAGE), renderer(VeraCore.Kind.GALLERY),
        renderer(VeraCore.Kind.TABLE), renderer(VeraCore.Kind.MAP), renderer(VeraCore.Kind.CITATION),
        renderer(VeraCore.Kind.PLACE)
    ))

    private fun renderer(kind: VeraCore.Kind) = object : VeraCore.Renderer {
        override val kind = kind
        override fun supports(payload: Map<String, String>) = payload.isNotEmpty()
    }

    @Test fun markdownAdapterPreservesProviderTextInCanonicalEnvelope() {
        val response = VeraCore.fromMarkdown("Hello **AURORA**","provider-x")
        assertEquals("provider-x",response.provider)
        assertEquals(VeraCore.Status.COMPLETE,response.status)
        assertEquals("Hello **AURORA**",response.segments.single().payload["markdown"])
    }

    @Test fun scoringIsBoundedAndRejectsUnnormalizedValues() {
        assertTrue(VeraCore.score(VeraCore.Features(1.0,1.0,1.0,1.0,1.0)) in 0.0..1.0)
        try { VeraCore.score(VeraCore.Features(2.0,0.0,0.0,0.0,0.0)); fail("expected validation") }
        catch (_: IllegalArgumentException) { }
    }

    @Test fun rejectsUnsafeAndMalformedSourceUrls() {
        assertTrue(VeraCore.isSafeHttpUrl("https://example.com/source"))
        assertFalse(VeraCore.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(VeraCore.isSafeHttpUrl("file:///etc/passwd"))
        assertFalse(VeraCore.isSafeHttpUrl("https://localhost/private"))
        assertFalse(VeraCore.isSafeHttpUrl("http://192.168.1.10/admin"))
        assertFalse(VeraCore.isSafeHttpUrl("http://169.254.169.254/latest/meta-data"))
        assertFalse(VeraCore.isSafeHttpUrl("http://[::1]/private"))
        assertFalse(VeraCore.isSafeHttpUrl("http://[fd00::1]/private"))
        assertFalse(VeraCore.isSafeHttpUrl("https://user:pass@example.com"))
    }

    @Test fun sourceValidationRemovesBrokenReferencesAndDeduplicatesIds() {
        val response = VeraCore.Response("r", VeraCore.Status.COMPLETE, segments = listOf(
            VeraCore.Segment("s",0,VeraCore.Kind.CITATION, mapOf("title" to "x"),
                listOf("good","missing","good","duplicate"))
        ), sources = listOf(
            VeraCore.Source("good","Good","https://example.com"),
            VeraCore.Source("bad","Bad","javascript:alert(1)"),
            VeraCore.Source("duplicate","Unsafe first","javascript:alert(1)"),
            VeraCore.Source("duplicate","Safe second","https://example.org")
        ))
        val safe = VeraCore.validateSources(response)
        assertEquals(listOf("good"), safe.segments.single().sourceIds)
        assertEquals(listOf("good"), safe.sources.map { it.id })
    }

    @Test fun claimValidationRemovesUnknownAndUnsafeSources() {
        val sources = listOf(VeraCore.Source("ok","Good","https://example.com"),
            VeraCore.Source("bad","Unsafe","javascript:alert(1)"))
        val claims = listOf(VeraCore.Claim("c","A claim",listOf("ok","bad","missing")))
        val result = VeraCore.validateClaims(claims,sources).single()
        assertEquals(listOf("ok"),result.sourceIds)
        assertEquals("unverified",result.status)
        val unsupported = VeraCore.validateClaims(listOf(VeraCore.Claim("x","No source",listOf("missing"))),sources).single()
        assertEquals("unsupported",unsupported.status)
    }

    @Test fun actionValidationRequiresPermissionAndSafePayload() {
        val actions = listOf(
            VeraCore.Action("a",VeraCore.ActionType.OPEN_URL,"Open",true,mapOf("url" to "javascript:alert(1)")),
            VeraCore.Action("b",VeraCore.ActionType.SUBMIT,"Submit",true,mapOf("formId" to "f")),
            VeraCore.Action("c",VeraCore.ActionType.COPY,"Copy",true,mapOf("text" to "hello"))
        )
        val result = VeraCore.validateActions(actions,setOf("submit"))
        assertFalse(result[0].enabled)
        assertTrue(result[1].enabled)
        assertTrue(result[1].requiresConfirmation)
        assertFalse(result[2].enabled)
    }

    @Test fun plannerKeepsSimpleAnswersTextFirst() {
        val response = VeraCore.Response("r", VeraCore.Status.COMPLETE, segments = listOf(
            VeraCore.Segment("t",0,VeraCore.Kind.TEXT,mapOf("markdown" to "Hello"))
        ))
        val plan = VeraCore.plan(response,"hello",VeraCore.Viewport(390,800,VeraCore.Device.MOBILE),registry)
        assertEquals(VeraCore.Layout.TEXT, plan.layout)
        assertTrue(plan.fallbackToText)
    }

    @Test fun plannerChoosesMapOnlyForValidatedMapSegment() {
        val response = VeraCore.Response("r", VeraCore.Status.COMPLETE, segments = listOf(
            VeraCore.Segment("m",0,VeraCore.Kind.MAP,mapOf("lat" to "6.3","lng" to "5.6"),importance=.9)
        ))
        val plan = VeraCore.plan(response,"directions to Benin City",VeraCore.Viewport(390,800,VeraCore.Device.MOBILE),registry)
        assertEquals(VeraCore.Layout.MAP_WITH_DETAILS, plan.layout)
    }

    @Test fun plannerRejectsMapWithoutValidCoordinates() {
        val response = VeraCore.Response("r", VeraCore.Status.COMPLETE, segments = listOf(
            VeraCore.Segment("m",0,VeraCore.Kind.MAP,mapOf("place" to "Benin City"),importance=.9)
        ))
        val plan = VeraCore.plan(response,"directions to Benin City",VeraCore.Viewport(390,800,VeraCore.Device.MOBILE),registry)
        assertEquals(VeraCore.Layout.TEXT, plan.layout)
        assertTrue(plan.selected.isEmpty())
    }

    @Test fun streamReconcilerPreservesIdentityAndSortsOrder() {
        val stream = VeraStreamController()
        stream.add(VeraCore.Segment("b",2,VeraCore.Kind.TEXT,mapOf("markdown" to "B")))
        stream.add(VeraCore.Segment("a",1,VeraCore.Kind.TEXT,mapOf("markdown" to "A")))
        assertTrue(stream.update("a",VeraCore.Segment("a",99,VeraCore.Kind.TEXT,mapOf("more" to "data"))))
        assertEquals(listOf("a","b"),stream.snapshot().map { it.id })
        assertEquals(1,stream.snapshot().first().order)
        assertFalse(stream.update("missing",VeraCore.Segment("missing",0,VeraCore.Kind.TEXT)))
    }

    @Test fun streamPatchCannotChangeStableSegmentKindOrIdentity() {
        val stream = VeraStreamController()
        stream.add(VeraCore.Segment("chart-1", 0, VeraCore.Kind.CHART, mapOf("title" to "Sales")))
        assertFalse(stream.update("chart-1", VeraCore.Segment(
            "chart-1", 0, VeraCore.Kind.TEXT, mapOf("markdown" to "replacement")
        )))
        assertFalse(stream.update("chart-1", VeraCore.Segment(
            "different-id", 0, VeraCore.Kind.CHART, mapOf("title" to "replacement")
        )))
        val segment = stream.snapshot().single()
        assertEquals(VeraCore.Kind.CHART, segment.kind)
        assertEquals("Sales", segment.payload["title"])
        assertNull(segment.payload["markdown"])
    }
}
